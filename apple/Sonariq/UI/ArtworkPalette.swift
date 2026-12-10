import SwiftUI
import UIKit

/// Colours pulled from a song's cover art, used to tint the vinyl player's
/// ambient background — the one place colour enters the chrome, and it
/// comes from the artwork. Falls back to monochrome grey when a track
/// has no artwork or its colours can't be read.
struct ArtworkPalette {
    var base: Color
    var accent: Color
    var glow: Color

    static let fallback = ArtworkPalette(
        base: Color(white: 0.08),
        accent: Color(white: 0.35),
        glow: Color(white: 0.55)
    )

    /// Extracts a palette from an image: the average colour becomes the
    /// (darkened) base, the most saturated sampled colour the accent, and
    /// the brightest saturated colour the glow.
    static func extract(from image: UIImage) -> ArtworkPalette {
        guard let cg = image.cgImage else { return .fallback }
        let side = 24
        let width = side, height = side
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        let space = CGColorSpaceCreateDeviceRGB()
        guard let ctx = CGContext(
            data: &pixels, width: width, height: height,
            bitsPerComponent: 8, bytesPerRow: width * 4, space: space,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return .fallback }
        ctx.draw(cg, in: CGRect(x: 0, y: 0, width: width, height: height))

        var rSum = 0.0, gSum = 0.0, bSum = 0.0, count = 0.0
        var bestSat = -1.0, accentRGB = (0.35, 0.35, 0.35)
        var bestGlow = -1.0, glowRGB = (0.55, 0.55, 0.55)
        for i in stride(from: 0, to: pixels.count, by: 4) {
            let r = Double(pixels[i]) / 255, g = Double(pixels[i + 1]) / 255
            let b = Double(pixels[i + 2]) / 255
            rSum += r; gSum += g; bSum += b; count += 1
            let mx = max(r, g, b), mn = min(r, g, b)
            let sat = mx > 0 ? (mx - mn) / mx : 0
            if sat > bestSat, mx > 0.15 {
                bestSat = sat; accentRGB = (r, g, b)
            }
            let glowScore = sat * mx
            if glowScore > bestGlow, mx > 0.3 {
                bestGlow = glowScore; glowRGB = (r, g, b)
            }
        }
        guard count > 0 else { return .fallback }
        let avg = (rSum / count, gSum / count, bSum / count)
        // Darken the average toward the app's midnight base so white text
        // and the glass controls stay readable over it.
        let base = Color(
            red: avg.0 * 0.35 + 0.03,
            green: avg.1 * 0.35 + 0.03,
            blue: avg.2 * 0.35 + 0.05
        )
        return ArtworkPalette(
            base: base,
            accent: Color(red: accentRGB.0, green: accentRGB.1, blue: accentRGB.2),
            glow: Color(red: glowRGB.0, green: glowRGB.1, blue: glowRGB.2)
        )
    }
}

/// Loads the current song's artwork (device library or remote URL) and
/// publishes its palette. Cached per song so scrolling back and forth
/// doesn't re-extract.
@MainActor
final class ArtworkPaletteModel: ObservableObject {
    @Published private(set) var palette: ArtworkPalette = .fallback
    /// Id of the song the current palette belongs to; views animate on
    /// this when the palette changes.
    @Published private(set) var songId: UInt64 = 0

    private var cache: [UInt64: ArtworkPalette] = [:]
    private var loadTask: Task<Void, Never>?
    private var loadedSongId: UInt64?

    func load(for song: Song) {
        if loadedSongId == song.id { return }
        loadedSongId = song.id
        songId = song.id
        if let cached = cache[song.id] {
            palette = cached
            return
        }
        loadTask?.cancel()
        if let art = song.artwork,
           let img = art.image(at: CGSize(width: 300, height: 300)) {
            let extracted = ArtworkPalette.extract(from: img)
            cache[song.id] = extracted
            palette = extracted
            return
        }
        guard let url = song.remoteArtworkURL else {
            palette = .fallback
            return
        }
        let songId = song.id
        loadTask = Task {
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let img = UIImage(data: data), !Task.isCancelled else { return }
            let extracted = ArtworkPalette.extract(from: img)
            guard loadedSongId == songId else { return }
            cache[songId] = extracted
            palette = extracted
        }
    }
}

/// The vinyl player's ambient backdrop: a gradient built from the cover
/// palette, with two large blurred colour blobs (the "smoke" tint) that
/// drift slowly across it. Reduce Motion freezes the drift.
struct VinylAmbientBackground: View {
    @ObservedObject var model: ArtworkPaletteModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let palette = model.palette
        ZStack {
            LinearGradient(
                colors: [palette.base, Theme.background, palette.base],
                startPoint: .topLeading, endPoint: .bottomTrailing
            )
            TimelineView(.animation(minimumInterval: 1.0 / 20.0, paused: reduceMotion)) { timeline in
                let t = reduceMotion ? 0 : timeline.date.timeIntervalSinceReferenceDate
                ZStack {
                    blob(color: palette.accent, x: 0.28 + 0.10 * sin(t * 0.05), y: 0.22 + 0.08 * cos(t * 0.04))
                    blob(color: palette.glow, x: 0.78 + 0.10 * cos(t * 0.037), y: 0.62 + 0.09 * sin(t * 0.045))
                }
            }
            // Soft darkening so foreground text stays legible.
            Color.black.opacity(0.22)
        }
        .ignoresSafeArea()
        .animation(.easeInOut(duration: 0.8), value: model.songId)
    }

    private func blob(color: Color, x: Double, y: Double) -> some View {
        GeometryReader { geo in
            Circle()
                .fill(color.opacity(0.40))
                .frame(width: geo.size.width * 0.9, height: geo.size.width * 0.9)
                .blur(radius: 70)
                .position(x: geo.size.width * x, y: geo.size.height * y)
        }
    }
}
