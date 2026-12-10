import SwiftUI

/// Animated background themes for Home and the player. The choice is
/// persisted with AppStorage under "liveTheme" and picked in Settings.
/// Rendering is a single Canvas driven by a TimelineView, with a modest
/// particle budget; Reduce Motion freezes the scene on a static frame.
enum LiveTheme: String, CaseIterable, Identifiable {
    case off, smoke, snow, sakura, aurora, rain, neon, starry

    var id: String { rawValue }

    var label: String {
        switch self {
        case .off: return "Off"
        case .smoke: return "Smoke"
        case .snow: return "Snow"
        case .sakura: return "Sakura"
        case .aurora: return "Aurora"
        case .rain: return "Rain"
        case .neon: return "Neon"
        case .starry: return "Starry"
        }
    }

    static var current: LiveTheme {
        LiveTheme(rawValue: UserDefaults.standard.string(forKey: "liveTheme") ?? "") ?? .off
    }
}

/// Animated theme layer. Transparent when Off, so it composites over
/// the blurred-artwork backdrop instead of replacing it.
struct LiveThemeBackground: View {
    @AppStorage("liveTheme") private var storedTheme = LiveTheme.off.rawValue
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var theme: LiveTheme { LiveTheme(rawValue: storedTheme) ?? .off }

    var body: some View {
        ZStack {
            if theme != .off {
                TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: reduceMotion)) { timeline in
                    Canvas { context, size in
                        let t = reduceMotion ? 0 : timeline.date.timeIntervalSinceReferenceDate
                        LiveThemeScene.draw(theme: theme, in: &context, size: size, time: t)
                    }
                }
            }
        }
        .ignoresSafeArea()
    }
}

/// Deterministic particle scene: positions come from a seeded hash of the
/// particle index, so frames are stable and cheap to compute.
enum LiveThemeScene {
    /// Seeded pseudo-random in 0..<1 for a particle index and salt.
    private static func rand(_ i: Int, _ salt: Double) -> Double {
        let x = sin(Double(i) * 127.1 + salt * 311.7) * 43758.5453
        return x - floor(x)
    }

    private static func wrap(_ v: Double, _ m: Double) -> Double {
        let r = v.truncatingRemainder(dividingBy: m)
        return r < 0 ? r + m : r
    }

    static func draw(theme: LiveTheme, in ctx: inout GraphicsContext, size: CGSize, time t: Double) {
        let w = Double(size.width), h = Double(size.height)
        guard w > 0, h > 0 else { return }
        switch theme {
        case .off: break
        case .smoke: smoke(&ctx, w: w, h: h, t: t)
        case .snow: snow(&ctx, w: w, h: h, t: t)
        case .sakura: sakura(&ctx, w: w, h: h, t: t)
        case .aurora: aurora(&ctx, w: w, h: h, t: t)
        case .rain: rain(&ctx, w: w, h: h, t: t)
        case .neon: neon(&ctx, w: w, h: h, t: t)
        case .starry: starry(&ctx, w: w, h: h, t: t)
        }
    }

    private static func smoke(_ ctx: inout GraphicsContext, w: Double, h: Double, t: Double) {
        for i in 0..<14 {
            let speed = 6 + rand(i, 1) * 10
            let y = wrap(rand(i, 2) * h - t * speed, h + 160) - 80
            let x = rand(i, 3) * w + sin(t * 0.3 + Double(i)) * 24
            let r = 60 + rand(i, 4) * 90
            let rect = CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)
            let shade = 0.55 + rand(i, 5) * 0.2
            ctx.fill(Path(ellipseIn: rect), with: .radialGradient(
                Gradient(colors: [Color(red: shade, green: shade * 0.9, blue: 1.0).opacity(0.10), .clear]),
                center: CGPoint(x: x, y: y), startRadius: 0, endRadius: r))
        }
    }

    private static func snow(_ ctx: inout GraphicsContext, w: Double, h: Double, t: Double) {
        for i in 0..<70 {
            let speed = 18 + rand(i, 1) * 30
            let y = wrap(rand(i, 2) * h + t * speed, h + 12) - 6
            let x = wrap(rand(i, 3) * w + sin(t * 0.8 + Double(i) * 1.7) * 14, w + 12) - 6
            let r = 1.2 + rand(i, 4) * 2.4
            let a = 0.35 + rand(i, 5) * 0.55
            ctx.fill(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)),
                     with: .color(.white.opacity(a)))
        }
    }

    private static func sakura(_ ctx: inout GraphicsContext, w: Double, h: Double, t: Double) {
        for i in 0..<36 {
            let speed = 14 + rand(i, 1) * 20
            let y = wrap(rand(i, 2) * h + t * speed, h + 20) - 10
            let x = wrap(rand(i, 3) * w + sin(t * 0.7 + Double(i)) * 26, w + 20) - 10
            let s = 5 + rand(i, 4) * 6
            var c = ctx
            c.translateBy(x: x, y: y)
            c.rotate(by: .radians(t * (0.5 + rand(i, 5)) + Double(i)))
            let pink = Color(red: 1.0, green: 0.72, blue: 0.82).opacity(0.75)
            c.fill(Path(ellipseIn: CGRect(x: -s / 2, y: -s / 4, width: s, height: s / 2)), with: .color(pink))
        }
    }

    private static func aurora(_ ctx: inout GraphicsContext, w: Double, h: Double, t: Double) {
        let bands: [(Color, Double)] = [
            (Color(red: 0.3, green: 0.95, blue: 0.6), 0.16),
            (Color(red: 0.35, green: 0.6, blue: 1.0), 0.13),
            (Color(red: 0.75, green: 0.45, blue: 1.0), 0.11),
        ]
        for (bi, band) in bands.enumerated() {
            var path = Path()
            let baseY = h * (0.12 + 0.13 * Double(bi))
            path.move(to: CGPoint(x: 0, y: baseY))
            for step in 0...24 {
                let x = w * Double(step) / 24
                let y = baseY + sin(x / w * 4 + t * 0.35 + Double(bi) * 1.9) * 26
                    + sin(x / w * 9 - t * 0.22) * 10
                path.addLine(to: CGPoint(x: x, y: y))
            }
            for step in stride(from: 24, through: 0, by: -1) {
                let x = w * Double(step) / 24
                let y = baseY + 90 + sin(x / w * 4 + t * 0.35 + Double(bi) * 1.9) * 26
                path.addLine(to: CGPoint(x: x, y: y))
            }
            path.closeSubpath()
            ctx.fill(path, with: .color(band.0.opacity(band.1)))
        }
    }

    private static func rain(_ ctx: inout GraphicsContext, w: Double, h: Double, t: Double) {
        ctx.stroke(Path { p in
            for i in 0..<60 {
                let speed = 320 + rand(i, 1) * 260
                let y = wrap(rand(i, 2) * h + t * speed, h + 40) - 20
                let x = wrap(rand(i, 3) * w + y * 0.12, w + 40) - 20
                let len = 10 + rand(i, 4) * 12
                p.move(to: CGPoint(x: x, y: y))
                p.addLine(to: CGPoint(x: x - len * 0.12, y: y + len))
            }
        }, with: .color(Color(red: 0.65, green: 0.8, blue: 1.0).opacity(0.4)), lineWidth: 1.2)
    }

    private static func neon(_ ctx: inout GraphicsContext, w: Double, h: Double, t: Double) {
        let colors: [Color] = [
            Color(red: 1.0, green: 0.3, blue: 0.75),
            Color(red: 0.3, green: 0.9, blue: 1.0),
            Color(red: 0.65, green: 0.4, blue: 1.0),
        ]
        for i in 0..<16 {
            let x = rand(i, 1) * w + sin(t * 0.25 + Double(i) * 2.1) * 18
            let y = rand(i, 2) * h + cos(t * 0.2 + Double(i) * 1.3) * 18
            let r = 14 + rand(i, 3) * 30 * (1 + 0.15 * sin(t * 1.2 + Double(i)))
            let col = colors[i % colors.count]
            let rect = CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)
            ctx.fill(Path(ellipseIn: rect), with: .radialGradient(
                Gradient(colors: [col.opacity(0.35), .clear]),
                center: CGPoint(x: x, y: y), startRadius: 0, endRadius: r))
            ctx.fill(Path(ellipseIn: CGRect(x: x - 2, y: y - 2, width: 4, height: 4)),
                     with: .color(col.opacity(0.8)))
        }
    }

    private static func starry(_ ctx: inout GraphicsContext, w: Double, h: Double, t: Double) {
        for i in 0..<90 {
            let x = rand(i, 1) * w
            let y = rand(i, 2) * h
            let r = 0.7 + rand(i, 3) * 1.6
            let tw = 0.5 + 0.5 * sin(t * (0.6 + rand(i, 4)) + Double(i) * 2.7)
            let a = 0.25 + 0.65 * tw
            ctx.fill(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)),
                     with: .color(.white.opacity(a)))
        }
    }
}
