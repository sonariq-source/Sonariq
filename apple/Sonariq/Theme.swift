import SwiftUI

/// Sonariq monochrome design tokens: black-and-white chrome only.
/// Colour in the interface comes from artwork itself and its blurred
/// glow behind the glass — never from the chrome.
enum Theme {
    static let background = Color(red: 0.02, green: 0.02, blue: 0.02)
    static let surface = Color(red: 0.09, green: 0.09, blue: 0.10)
    static let surface2 = Color(red: 0.16, green: 0.16, blue: 0.17)
    /// Primary chrome accent: white. Filled accent surfaces pair it with
    /// black foreground content.
    static let accent = Color.white
    /// Secondary chrome accent: light grey, for labels and highlights
    /// that should sit below the primary white.
    static let accentSoft = Color(white: 0.82)
    static let text = Color.white
    static let textDim = Color.white.opacity(0.62)
    static let textFaint = Color.white.opacity(0.38)

    static func formatTime(_ seconds: Double) -> String {
        guard seconds.isFinite, seconds >= 0 else { return "0:00" }
        let total = Int(seconds)
        return String(format: "%d:%02d", total / 60, total % 60)
    }
}
