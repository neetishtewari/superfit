import Foundation
import HealthKit
import Shared

/// Reads Apple Health for shared Kotlin code: day totals and sleep stretches over a time range.
/// Read only: Superfit never asks to write anything to Apple Health. Answers come back on the
/// main thread, once each.
final class HealthKitBridge: NSObject, IosHealth {
    private let store = HKHealthStore()

    private let readTypes: Set<HKObjectType> = [
        HKQuantityType(.stepCount),
        HKQuantityType(.activeEnergyBurned),
        HKQuantityType(.distanceWalkingRunning),
        // Apple's exercise minutes (the green ring), so brisk walks count as move time.
        HKQuantityType(.appleExerciseTime),
        HKCategoryType(.sleepAnalysis),
        // Workouts from the watch and other apps, with their distance and heart rate.
        HKObjectType.workoutType(),
        HKQuantityType(.distanceCycling),
        HKQuantityType(.distanceSwimming),
        HKQuantityType(.heartRate),
        // Weigh-ins and body measurements from smart scales.
        HKQuantityType(.bodyMass),
        HKQuantityType(.bodyFatPercentage),
        HKQuantityType(.leanBodyMass),
        // Height, to fill in "About you" at sign-up.
        HKQuantityType(.height),
    ]

    // A workout's distance is kept under the kind that fits it; the first one it has is used.
    private let distanceTypes: [HKQuantityType] = [
        HKQuantityType(.distanceWalkingRunning),
        HKQuantityType(.distanceCycling),
        HKQuantityType(.distanceSwimming),
    ]

    func isAvailable() -> Bool {
        HKHealthStore.isHealthDataAvailable()
    }

    func requestAccess(done: @escaping (String?) -> Void) {
        store.requestAuthorization(toShare: [], read: readTypes) { _, error in
            DispatchQueue.main.async { done(error?.localizedDescription) }
        }
    }

    func sum(kind: String, startMs: Int64, endMs: Int64, done: @escaping (KotlinDouble?, String?) -> Void) {
        guard let quantity = Self.quantity(kind) else {
            done(nil, "Unknown health value \(kind)")
            return
        }
        let (type, unit) = quantity
        // Apple Health adds the iPhone and the watch together without counting a step twice.
        let query = HKStatisticsQuery(
            quantityType: type,
            quantitySamplePredicate: Self.range(startMs, endMs),
            options: .cumulativeSum
        ) { _, statistics, error in
            DispatchQueue.main.async {
                if let error, (error as? HKError)?.code != .errorNoData {
                    done(nil, error.localizedDescription)
                } else {
                    done(statistics?.sumQuantity().map { KotlinDouble(value: $0.doubleValue(for: unit)) }, nil)
                }
            }
        }
        store.execute(query)
    }

    /// Day (or hour) totals for the stats pages in one query, as bucket start, total, start, total…
    func sums(kind: String, startMs: Int64, endMs: Int64, hourly: Bool, done: @escaping ([KotlinDouble]?, String?) -> Void) {
        guard let quantity = Self.quantity(kind) else {
            done(nil, "Unknown health value \(kind)")
            return
        }
        let (type, unit) = quantity
        let start = Date(timeIntervalSince1970: Double(startMs) / 1000)
        let end = Date(timeIntervalSince1970: Double(endMs) / 1000)
        var interval = DateComponents()
        if hourly { interval.hour = 1 } else { interval.day = 1 }
        let query = HKStatisticsCollectionQuery(
            quantityType: type,
            quantitySamplePredicate: Self.range(startMs, endMs),
            options: .cumulativeSum,
            anchorDate: start,
            intervalComponents: interval
        )
        query.initialResultsHandler = { _, collection, error in
            var out: [KotlinDouble] = []
            collection?.enumerateStatistics(from: start, to: end) { statistics, _ in
                if let total = statistics.sumQuantity()?.doubleValue(for: unit), total > 0 {
                    out.append(KotlinDouble(value: statistics.startDate.timeIntervalSince1970 * 1000))
                    out.append(KotlinDouble(value: total))
                }
            }
            DispatchQueue.main.async {
                if let error, (error as? HKError)?.code != .errorNoData {
                    done(nil, error.localizedDescription)
                } else {
                    done(out, nil)
                }
            }
        }
        store.execute(query)
    }

    private static func quantity(_ kind: String) -> (HKQuantityType, HKUnit)? {
        switch kind {
        case "steps": return (HKQuantityType(.stepCount), .count())
        case "activeKcal": return (HKQuantityType(.activeEnergyBurned), .kilocalorie())
        case "distanceM": return (HKQuantityType(.distanceWalkingRunning), .meter())
        case "exerciseMin": return (HKQuantityType(.appleExerciseTime), .minute())
        default: return nil
        }
    }

    func sleepSpans(startMs: Int64, endMs: Int64, done: @escaping ([KotlinLong]?, String?) -> Void) {
        let query = HKSampleQuery(
            sampleType: HKCategoryType(.sleepAnalysis),
            predicate: Self.range(startMs, endMs),
            limit: HKObjectQueryNoLimit,
            sortDescriptors: nil
        ) { _, samples, error in
            DispatchQueue.main.async {
                if let error, (error as? HKError)?.code != .errorNoData {
                    done(nil, error.localizedDescription)
                    return
                }
                let all = (samples as? [HKCategorySample]) ?? []
                let asleepValues = Set(HKCategoryValueSleepAnalysis.allAsleepValues.map(\.rawValue))
                let asleep = all.filter { asleepValues.contains($0.value) }
                // Without a watch or sleep app the iPhone only knows time in bed.
                let inBed = all.filter { $0.value == HKCategoryValueSleepAnalysis.inBed.rawValue }
                let chosen = asleep.isEmpty ? inBed : asleep
                done(chosen.flatMap { [Self.ms($0.startDate), Self.ms($0.endDate)] }, nil)
            }
        }
        store.execute(query)
    }

    func workouts(startMs: Int64, endMs: Int64, done: @escaping ([IosWorkout]?, String?) -> Void) {
        let query = HKSampleQuery(
            sampleType: HKObjectType.workoutType(),
            predicate: Self.range(startMs, endMs),
            limit: 2000,
            sortDescriptors: [NSSortDescriptor(key: HKSampleSortIdentifierStartDate, ascending: false)]
        ) { [distanceTypes] _, samples, error in
            DispatchQueue.main.async {
                if let error, (error as? HKError)?.code != .errorNoData {
                    done(nil, error.localizedDescription)
                    return
                }
                let workouts = (samples as? [HKWorkout]) ?? []
                done(workouts.map { Self.describe($0, distanceTypes: distanceTypes) }, nil)
            }
        }
        store.execute(query)
    }

    func bodySamples(kind: String, sinceMs: Int64, done: @escaping ([IosBodySample]?, String?) -> Void) {
        let (type, unit, scale): (HKQuantityType, HKUnit, Double)
        switch kind {
        case "weightKg": (type, unit, scale) = (HKQuantityType(.bodyMass), .gramUnit(with: .kilo), 1)
        case "bodyFatPct": (type, unit, scale) = (HKQuantityType(.bodyFatPercentage), .percent(), 100)
        case "leanKg": (type, unit, scale) = (HKQuantityType(.leanBodyMass), .gramUnit(with: .kilo), 1)
        case "heightCm": (type, unit, scale) = (HKQuantityType(.height), .meterUnit(with: .centi), 1)
        default:
            done(nil, "Unknown body value \(kind)")
            return
        }
        let query = HKSampleQuery(
            sampleType: type,
            predicate: HKQuery.predicateForSamples(
                withStart: Date(timeIntervalSince1970: Double(sinceMs) / 1000), end: nil, options: .strictStartDate
            ),
            limit: 2000,
            sortDescriptors: [NSSortDescriptor(key: HKSampleSortIdentifierStartDate, ascending: true)]
        ) { _, samples, error in
            DispatchQueue.main.async {
                if let error, (error as? HKError)?.code != .errorNoData {
                    done(nil, error.localizedDescription)
                    return
                }
                let list = ((samples as? [HKQuantitySample]) ?? []).map { sample in
                    IosBodySample(
                        id: sample.uuid.uuidString,
                        timeMs: Int64(sample.startDate.timeIntervalSince1970 * 1000),
                        value: sample.quantity.doubleValue(for: unit) * scale,
                        sourceName: sample.sourceRevision.source.name
                    )
                }
                done(list, nil)
            }
        }
        store.execute(query)
    }

    func heartRate(startMs: Int64, endMs: Int64, sourceId: String, done: @escaping ([KotlinLong]?, String?) -> Void) {
        let query = HKSampleQuery(
            sampleType: HKQuantityType(.heartRate),
            predicate: Self.range(startMs, endMs),
            limit: 20000,
            sortDescriptors: [NSSortDescriptor(key: HKSampleSortIdentifierStartDate, ascending: true)]
        ) { _, samples, error in
            DispatchQueue.main.async {
                if let error, (error as? HKError)?.code != .errorNoData {
                    done(nil, error.localizedDescription)
                    return
                }
                let all = (samples as? [HKQuantitySample]) ?? []
                // The workout's own watch or app first; other readings only when it saved none.
                let own = all.filter { $0.sourceRevision.source.bundleIdentifier == sourceId }
                let perMinute = HKUnit.count().unitDivided(by: .minute())
                let chosen = own.isEmpty ? all : own
                done(chosen.flatMap { [Self.ms($0.startDate), KotlinLong(value: Int64($0.quantity.doubleValue(for: perMinute).rounded()))] }, nil)
            }
        }
        store.execute(query)
    }

    private static func describe(_ workout: HKWorkout, distanceTypes: [HKQuantityType]) -> IosWorkout {
        let source = workout.sourceRevision.source
        // Apps that save a finished workout in one go (Strava, many others) give only its totals
        // and its duration, with no samples behind it, so statistics(for:) is empty for them and
        // the end can equal the start. Fall back to the workout's own totals and duration.
        let distance = distanceTypes.lazy
            .compactMap { workout.statistics(for: $0)?.sumQuantity()?.doubleValue(for: .meter()) }
            .first { $0 > 0 } ?? workout.totalDistance?.doubleValue(for: .meter()) ?? 0
        let activeFromSamples = workout.statistics(for: HKQuantityType(.activeEnergyBurned))?.sumQuantity()?.doubleValue(for: .kilocalorie()) ?? 0
        let active = activeFromSamples > 0 ? activeFromSamples : workout.totalEnergyBurned?.doubleValue(for: .kilocalorie()) ?? 0
        let end = max(workout.endDate, workout.startDate.addingTimeInterval(workout.duration))
        let moving = movingSeconds(workout, elapsed: end.timeIntervalSince(workout.startDate))
        let heartRate = workout.statistics(for: HKQuantityType(.heartRate))?.averageQuantity()?
            .doubleValue(for: HKUnit.count().unitDivided(by: .minute())) ?? 0
        let indoorFlag = (workout.metadata?[HKMetadataKeyIndoorWorkout] as? NSNumber)?.boolValue ?? false
        let pool = (workout.metadata?[HKMetadataKeySwimmingLocationType] as? NSNumber)?.intValue
            == HKWorkoutSwimmingLocationType.pool.rawValue
        return IosWorkout(
            id: workout.uuid.uuidString,
            sourceId: source.bundleIdentifier,
            sourceName: source.name,
            appleType: Int64(workout.workoutActivityType.rawValue),
            indoor: indoorFlag || pool,
            startMs: Int64(workout.startDate.timeIntervalSince1970 * 1000),
            endMs: Int64(end.timeIntervalSince1970 * 1000),
            distanceMeters: distance,
            activeKcal: active,
            avgHeartRate: heartRate,
            movingMs: Int64(moving * 1000)
        )
    }

    /// Time spent moving, when the app paused: Strava saves its moving time as the workout's
    /// duration and the clock time as start to end; the Apple Watch saves pause events. 0 when
    /// there were no pauses, so pace is then timed from start to end.
    private static func movingSeconds(_ workout: HKWorkout, elapsed: TimeInterval) -> TimeInterval {
        var paused: TimeInterval = 0
        var pausedAt: Date?
        for event in (workout.workoutEvents ?? []).sorted(by: { $0.dateInterval.start < $1.dateInterval.start }) {
            switch event.type {
            case .pause, .motionPaused:
                if pausedAt == nil { pausedAt = event.dateInterval.start }
            case .resume, .motionResumed:
                if let start = pausedAt {
                    paused += max(0, event.dateInterval.start.timeIntervalSince(start))
                    pausedAt = nil
                }
            default:
                break
            }
        }
        if let start = pausedAt {
            paused += max(0, workout.endDate.timeIntervalSince(start))
        }
        let candidates = [workout.duration, elapsed - paused].filter { $0 > 0 && $0 < elapsed - 1 }
        return candidates.min() ?: 0
    }

    private static func range(_ startMs: Int64, _ endMs: Int64) -> NSPredicate {
        HKQuery.predicateForSamples(
            withStart: Date(timeIntervalSince1970: Double(startMs) / 1000),
            end: Date(timeIntervalSince1970: Double(endMs) / 1000),
            options: .strictStartDate
        )
    }

    private static func ms(_ date: Date) -> KotlinLong {
        KotlinLong(value: Int64(date.timeIntervalSince1970 * 1000))
    }
}
