import Foundation

/// Names shared by the app and its widget. Both are built with this file.
enum WidgetKeys {
    /// The app group both can read and write: Superfit's app and widget only.
    static let group = "group.com.superfit.aifitness"
    static let scheme = "superfit"
    static let date = "widget_date"
    static let target = "widget_target"
    static let eaten = "widget_eaten"
    /// The second line for the rest of today: rows of "fromMillis|ICON|TAP|nudge|text" (WidgetLines.encode).
    static let lines = "widget_lines"
    static let linkKey = "widget_link_key"
}
