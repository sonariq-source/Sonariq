import SwiftUI
import UIKit

/// Sonariq's glass treatment.
///
/// On iOS 26+ this is the system's own Liquid Glass (`glassEffect`),
/// which refracts what is behind it. On iOS 16–25 — the fallback most
/// devices actually run — it is a layered approximation built to read
/// as the same material: an ultra-thin blur material, a diagonal
/// refraction sheen, a specular highlight along the top edge, a fine
/// inner stroke that fades down the sides, and a soft drop shadow so
/// the surface floats above the blurred artwork behind it.
extension View {
    /// Sheet corner radius where the OS supports it (16.4+);
    /// older systems keep the default sheet radius.
    @ViewBuilder
    func sheetCornerRadius(_ radius: CGFloat) -> some View {
        if #available(iOS 16.4, *) {
            self.presentationCornerRadius(radius)
        } else {
            self
        }
    }

    /// Rounded-rectangle glass surface (cards, bars, sheets).
    @ViewBuilder
    func sonariqGlass(cornerRadius: CGFloat = 16) -> some View {
        if #available(iOS 26, *) {
            self
                .glassEffect(.regular, in: RoundedRectangle(cornerRadius: cornerRadius))
                .shadow(color: .black.opacity(0.35), radius: 18, y: 8)
        } else {
            self.background { GlassSurface(shape: RoundedRectangle(cornerRadius: cornerRadius)) }
        }
    }

    /// Glass pill for control clusters and the mini player.
    @ViewBuilder
    func sonariqGlassPill() -> some View {
        if #available(iOS 26, *) {
            self
                .glassEffect(.regular, in: Capsule())
                .shadow(color: .black.opacity(0.35), radius: 18, y: 8)
        } else {
            self.background { GlassSurface(shape: Capsule()) }
        }
    }

    /// Interactive glass for tappable clusters: the system material
    /// responds to touch on iOS 26; the fallback is the same surface.
    @ViewBuilder
    func sonariqGlassInteractive(cornerRadius: CGFloat = 16) -> some View {
        if #available(iOS 26, *) {
            self
                .glassEffect(.regular.interactive(), in: RoundedRectangle(cornerRadius: cornerRadius))
                .shadow(color: .black.opacity(0.35), radius: 18, y: 8)
        } else {
            self.background { GlassSurface(shape: RoundedRectangle(cornerRadius: cornerRadius)) }
        }
    }
}

/// The pre-iOS-26 glass surface: blur material plus the optical cues
/// (sheen, specular edge, inner stroke, shadow) that sell refraction.
private struct GlassSurface<S: InsettableShape>: View {
    let shape: S

    var body: some View {
        shape
            .fill(.ultraThinMaterial)
            .overlay {
                // Refraction sheen: light entering from the top-left,
                // pooling faintly along the bottom edge.
                shape.fill(
                    LinearGradient(
                        stops: [
                            .init(color: .white.opacity(0.20), location: 0),
                            .init(color: .white.opacity(0.05), location: 0.35),
                            .init(color: .clear, location: 0.6),
                            .init(color: .white.opacity(0.07), location: 1),
                        ],
                        startPoint: .topLeading, endPoint: .bottomTrailing
                    )
                )
            }
            .overlay {
                // Inner stroke, brightest at the specular top edge and
                // fading down — the rim of a real glass slab.
                shape.strokeBorder(
                    LinearGradient(
                        colors: [.white.opacity(0.55), .white.opacity(0.14), .white.opacity(0.28)],
                        startPoint: .top, endPoint: .bottom
                    ),
                    lineWidth: 1
                )
            }
            .shadow(color: .black.opacity(0.45), radius: 20, y: 10)
            .shadow(color: .black.opacity(0.25), radius: 4, y: 2)
    }
}

/// Full-bleed backdrop for the main screens: the current track's artwork
/// heavily blurred into a colour field (colour comes from the artwork,
/// the chrome stays monochrome), over black, with the optional live
/// theme layered on top. With nothing playing it is a quiet monochrome
/// gradient with a soft top glow.
struct ArtworkBackdrop: View {
    @EnvironmentObject private var player: PlayerService
    @State private var artworkImage: UIImage?
    @State private var artworkSongId: UInt64?

    var body: some View {
        ZStack {
            Theme.background
            if let artworkImage {
                Image(uiImage: artworkImage)
                    .resizable()
                    .scaledToFill()
                    .blur(radius: 70)
                    .saturation(1.25)
                    .opacity(0.75)
                    .clipped()
                // Legibility scrim: darker at the bottom where the dock
                // and mini player float.
                LinearGradient(
                    colors: [.black.opacity(0.35), .black.opacity(0.55), .black.opacity(0.82)],
                    startPoint: .top, endPoint: .bottom
                )
            } else {
                LinearGradient(
                    colors: [Color(white: 0.13), Theme.background, Color(white: 0.05)],
                    startPoint: .top, endPoint: .bottom
                )
                RadialGradient(
                    colors: [.white.opacity(0.10), .clear],
                    center: .top, startRadius: 0, endRadius: 420
                )
            }
            LiveThemeBackground()
        }
        .ignoresSafeArea()
        .animation(.easeInOut(duration: 0.8), value: artworkSongId)
        .onAppear { loadArtwork(for: player.currentSong) }
        .onChange(of: player.currentSong?.id) { _ in
            loadArtwork(for: player.currentSong)
        }
    }

    private func loadArtwork(for song: Song?) {
        guard let song else {
            artworkImage = nil
            artworkSongId = nil
            return
        }
        if artworkSongId == song.id, artworkImage != nil { return }
        artworkSongId = song.id
        if let art = song.artwork,
           let img = art.image(at: CGSize(width: 240, height: 240)) {
            artworkImage = img
            return
        }
        guard let url = song.remoteArtworkURL else {
            artworkImage = nil
            return
        }
        let songId = song.id
        Task {
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let img = UIImage(data: data) else { return }
            await MainActor.run {
                guard artworkSongId == songId else { return }
                artworkImage = img
            }
        }
    }
}
