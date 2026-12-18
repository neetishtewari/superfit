import SwiftUI
import WidgetKit

/// Superfit's home-screen and lock-screen widget: today's calories left, like Android's widget,
/// with mic and camera buttons (medium size) that open Superfit ready to log a meal.
@main
struct SuperfitWidgetBundle: WidgetBundle {
    var body: some Widget {
        CaloriesWidget()
    }
}

struct CaloriesWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "SuperfitCalories", provider: CaloriesProvider()) { entry in
            CaloriesWidgetView(entry: entry)
        }
        .configurationDisplayName("Calories left")
        .description("Today's calories left, with quick buttons to log a meal by voice or camera.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular, .accessoryInline])
    }
}

struct CaloriesEntry: TimelineEntry {
    let date: Date
    let text: WidgetText
    /// Today against a good day, or a moment to share; nil until the app has written today's.
    let line: MoveLine?
    /// The key for the mic and camera links; nil until Superfit has been opened once.
    let linkKey: String?
}

/// "1,240 kcal left" / "of 2,100", the same words as Android's widget. A day other than today
/// means nothing eaten yet today.
struct WidgetText {
    let headline: String
    let subline: String?

    static let placeholder = WidgetText(headline: "1,240 kcal left", subline: "of 2,100")

    static func from(store: UserDefaults?, on day: Date) -> WidgetText {
        guard let store, let date = store.string(forKey: WidgetKeys.date) else {
            return WidgetText(headline: "Open Superfit to start", subline: nil)
        }
        let target = store.integer(forKey: WidgetKeys.target)
        guard target > 0 else { return WidgetText(headline: "Open Superfit to start", subline: nil) }
        let eaten = date == dayString(day) ? store.integer(forKey: WidgetKeys.eaten) : 0
        let left = target - eaten
        let headline = left >= 0 ? "\(number(left)) kcal left" : "\(number(-left)) kcal over"
        return WidgetText(headline: headline, subline: "of \(number(target))")
    }

    private static func number(_ value: Int) -> String {
        let format = NumberFormatter()
        format.numberStyle = .decimal
        format.locale = Locale(identifier: "en_US")
        return format.string(from: NSNumber(value: value)) ?? "\(value)"
    }

    /// The phone's date as yyyy-MM-dd, the way the app saves it.
    private static func dayString(_ day: Date) -> String {
        let format = DateFormatter()
        format.calendar = Calendar(identifier: .gregorian)
        format.locale = Locale(identifier: "en_US_POSIX")
        format.timeZone = .current
        format.dateFormat = "yyyy-MM-dd"
        return format.string(from: day)
    }
}

/// One row of the second line, as the app worked it out (shared Kotlin WidgetLines).
struct MoveLine {
    let from: Date
    let icon: String
    let tap: String
    let nudge: Bool
    let text: String

    static let placeholder = MoveLine(from: .distantPast, icon: "DONE", tap: "ACTIVITY", nudge: false, text: "In balance · 420 kcal burned")

    /// SF Symbols matching Android's Material icons.
    var symbol: String {
        switch icon {
        case "DONE": return "checkmark.circle.fill"
        case "WORKOUT": return "dumbbell.fill"
        case "TIME": return "clock"
        default: return "figure.walk"
        }
    }

    /// Today's rows, or none when they're from another day.
    static func today(store: UserDefaults?, on day: Date) -> [MoveLine] {
        let rows = (store?.string(forKey: WidgetKeys.lines) ?? "").split(separator: "\n").compactMap { row -> MoveLine? in
            let parts = row.split(separator: "|", maxSplits: 4, omittingEmptySubsequences: false).map(String.init)
            guard parts.count == 5, let millis = Double(parts[0]) else { return nil }
            return MoveLine(from: Date(timeIntervalSince1970: millis / 1000), icon: parts[1], tap: parts[2], nudge: parts[3] == "1", text: parts[4])
        }
        guard let first = rows.first, Calendar.current.isDate(first.from, inSameDayAs: day) else { return [] }
        return rows
    }
}

struct CaloriesProvider: TimelineProvider {
    func placeholder(in context: Context) -> CaloriesEntry {
        CaloriesEntry(date: .now, text: .placeholder, line: .placeholder, linkKey: nil)
    }

    func getSnapshot(in context: Context, completion: @escaping (CaloriesEntry) -> Void) {
        completion(context.isPreview ? placeholder(in: context) : entry(at: .now))
    }

    /// Now, then again at midnight (a new day starts at 0 eaten). The app asks for a new timeline
    /// whenever the numbers change.
    /// Now, each time the second line changes today (the app wrote the whole day's lines), then
    /// midnight. The app asks for a new timeline whenever the numbers change.
    func getTimeline(in context: Context, completion: @escaping (Timeline<CaloriesEntry>) -> Void) {
        let now = Date.now
        let midnight = Calendar.current.startOfDay(for: now.addingTimeInterval(24 * 60 * 60))
        let store = UserDefaults(suiteName: WidgetKeys.group)
        let lines = MoveLine.today(store: store, on: now)
        let changes = lines.map(\.from).filter { $0 > now && $0 < midnight }
        let entries = ([now] + changes + [midnight]).map { entry(at: $0, lines: lines) }
        completion(Timeline(entries: entries, policy: .after(midnight)))
    }

    private func entry(at date: Date) -> CaloriesEntry {
        let store = UserDefaults(suiteName: WidgetKeys.group)
        return entry(at: date, lines: MoveLine.today(store: store, on: date))
    }

    private func entry(at date: Date, lines: [MoveLine]) -> CaloriesEntry {
        let store = UserDefaults(suiteName: WidgetKeys.group)
        let sameDay = lines.first.map { Calendar.current.isDate($0.from, inSameDayAs: date) } ?? false
        return CaloriesEntry(
            date: date,
            text: WidgetText.from(store: store, on: date),
            line: sameDay ? lines.last { $0.from <= date } : nil,
            linkKey: store?.string(forKey: WidgetKeys.linkKey)
        )
    }
}

private let cardColor = Color(red: 0x1C / 255, green: 0x1C / 255, blue: 0x2B / 255)
private let brandGreen = Color(red: 0x0E / 255, green: 0x9F / 255, blue: 0x75 / 255)
private let secondaryText = Color(red: 0xB4 / 255, green: 0xB4 / 255, blue: 0xC8 / 255)
private let lineGreen = Color(red: 0x5F / 255, green: 0xD3 / 255, blue: 0xA9 / 255)

struct CaloriesWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: CaloriesEntry

    var body: some View {
        switch family {
        case .accessoryInline:
            Text(entry.text.headline)
                .containerBackground(.clear, for: .widget)
        case .accessoryRectangular:
            VStack(alignment: .leading) {
                Text("Superfit").font(.caption2).foregroundStyle(.secondary)
                Text(entry.text.headline).font(.headline).widgetAccentable()
                if let line = entry.line {
                    Text(line.text).font(.caption).lineLimit(1)
                } else if let subline = entry.text.subline {
                    Text(subline).font(.caption)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .containerBackground(.clear, for: .widget)
        case .systemMedium:
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 4) {
                    numbers
                    if let line = entry.line {
                        Link(destination: lineLink(line)) { lineView(line, lines: 2) }
                    }
                }
                Spacer(minLength: 0)
                LogButton(symbol: "mic.fill", label: "Log by voice", url: link("voice"))
                LogButton(symbol: "camera.fill", label: "Log with camera", url: link("camera"))
                LogButton(symbol: "dumbbell.fill", label: "Log a workout", url: link("workout"))
            }
            .padding(.horizontal, 4)
            .containerBackground(cardColor, for: .widget)
            .widgetURL(link(nil))
        default:
            VStack(alignment: .leading, spacing: 6) {
                numbers
                Spacer(minLength: 0)
                if let line = entry.line {
                    lineView(line, lines: 3)
                } else {
                    Label("Tap to log", systemImage: "plus.circle.fill")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(brandGreen)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .containerBackground(cardColor, for: .widget)
            // The small size is one big button: where its second line points.
            .widgetURL(entry.line.map(lineLink) ?? link(nil))
        }
    }

    @ViewBuilder private var numbers: some View {
        VStack(alignment: .leading, spacing: 2) {
            if let subline = entry.text.subline {
                // With a second line there's no room for "Today" and "of 2,100".
                if entry.line == nil { Text("Today").font(.caption).foregroundStyle(secondaryText) }
                // "1,240" large, "kcal left" under it, so it fits the small size too.
                let parts = entry.text.headline.split(separator: " ", maxSplits: 1).map(String.init)
                Text(parts.first ?? "").font(.title.weight(.bold)).foregroundStyle(.white)
                    .minimumScaleFactor(0.6).lineLimit(1)
                Text(parts.count > 1 ? parts[1] : "").font(.caption).foregroundStyle(secondaryText)
                if entry.line == nil { Text(subline).font(.caption2).foregroundStyle(secondaryText) }
            } else {
                Text(entry.text.headline).font(.headline).foregroundStyle(.white).lineLimit(3)
            }
        }
    }

    private func lineView(_ line: MoveLine, lines: Int) -> some View {
        HStack(alignment: .top, spacing: 4) {
            Image(systemName: line.symbol).font(.caption2).foregroundStyle(line.icon == "TIME" ? secondaryText : lineGreen)
            Text(line.text)
                .font(.caption2)
                .foregroundStyle(line.nudge ? lineGreen : .white)
                .lineLimit(lines)
        }
    }

    /// Today's Activity side, or the workout logger when the line suggests a workout.
    private func lineLink(_ line: MoveLine) -> URL {
        link(line.tap == "WORKOUT_LOG" ? "workout" : "activity")
    }

    /// superfit://voice?k=… for the mic, superfit://camera?k=… for the camera, superfit://open for
    /// the rest of the widget (just opens the app).
    private func link(_ action: String?) -> URL {
        guard let action, let key = entry.linkKey else { return URL(string: "\(WidgetKeys.scheme)://open")! }
        var parts = URLComponents()
        parts.scheme = WidgetKeys.scheme
        parts.host = action
        parts.queryItems = [URLQueryItem(name: "k", value: key)]
        return parts.url ?? URL(string: "\(WidgetKeys.scheme)://open")!
    }
}

private struct LogButton: View {
    let symbol: String
    let label: String
    let url: URL

    var body: some View {
        Link(destination: url) {
            Image(systemName: symbol)
                .font(.system(size: 20, weight: .semibold))
                .foregroundStyle(.white)
                .frame(width: 48, height: 48)
                .background(Circle().fill(brandGreen))
        }
        .accessibilityLabel(label)
    }
}
