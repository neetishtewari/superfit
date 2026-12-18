import Foundation
import HealthKit
import Shared

/// Asks Apple Health to wake Superfit when new steps, active calories or a workout are saved, so the
/// home-screen widget's second line stays fresh while the app is closed. No prompt: it only reads
/// what the person already allowed. Apple decides when to wake (workouts right away, steps and
/// calories at most hourly), and never after the app was swiped away.
final class WidgetHealthWatcher {
    static let shared = WidgetHealthWatcher()

    private let store = HKHealthStore()
    private var started = false

    func start() {
        guard HKHealthStore.isHealthDataAvailable(), !started else { return }
        started = true
        let watched: [(HKSampleType, HKUpdateFrequency)] = [
            (HKObjectType.workoutType(), .immediate),
            (HKQuantityType(.activeEnergyBurned), .hourly),
            (HKQuantityType(.stepCount), .hourly)
        ]
        for (type, frequency) in watched {
            let query = HKObserverQuery(sampleType: type, predicate: nil) { _, completion, error in
                guard error == nil else {
                    completion()
                    return
                }
                DispatchQueue.main.async {
                    IosWidgetRefresh.shared.run { completion() }
                }
            }
            store.execute(query)
            store.enableBackgroundDelivery(for: type, frequency: frequency) { _, _ in }
        }
    }
}
