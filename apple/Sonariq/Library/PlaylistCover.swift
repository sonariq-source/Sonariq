import SwiftUI
import PhotosUI
import UIKit

/// Custom covers for device playlists, stored locally keyed by the
/// playlist's persistent ID. The playlist itself lives in the system
/// music library and is never modified — this is Sonariq's own cover
/// shown wherever that playlist appears in the app.
@MainActor
final class PlaylistCoverStore: ObservableObject {
    static let shared = PlaylistCoverStore()

    /// Bumped on every save/remove so cover views refresh.
    @Published private(set) var version = 0
    private var cache: [UInt64: UIImage] = [:]

    private var directory: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory,
                                            in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        let dir = base.appendingPathComponent("PlaylistCovers", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    private func fileURL(for playlistId: UInt64) -> URL {
        directory.appendingPathComponent("\(playlistId).jpg")
    }

    func image(for playlistId: UInt64) -> UIImage? {
        if let cached = cache[playlistId] { return cached }
        guard let data = try? Data(contentsOf: fileURL(for: playlistId)),
              let image = UIImage(data: data) else { return nil }
        cache[playlistId] = image
        return image
    }

    func hasCustomCover(for playlistId: UInt64) -> Bool {
        image(for: playlistId) != nil
    }

    func save(_ image: UIImage, for playlistId: UInt64) {
        guard let data = image.jpegData(compressionQuality: 0.9) else { return }
        try? data.write(to: fileURL(for: playlistId), options: .atomic)
        cache[playlistId] = image
        version += 1
    }

    func remove(for playlistId: UInt64) {
        try? FileManager.default.removeItem(at: fileURL(for: playlistId))
        cache[playlistId] = nil
        version += 1
    }
}

/// A playlist's cover: the custom cropped image when one is set, the
/// playlist's own artwork otherwise.
struct PlaylistCoverView: View {
    let playlist: Playlist
    var size: CGFloat
    @ObservedObject private var store = PlaylistCoverStore.shared

    var body: some View {
        Group {
            if let custom = store.image(for: playlist.id) {
                Image(uiImage: custom)
                    .resizable()
                    .scaledToFill()
            } else {
                AlbumArtwork(artwork: playlist.artwork, size: size)
            }
        }
        .frame(width: size, height: size)
        .clipped()
        .cornerRadius(12)
        .id(store.version)
    }
}

/// Pick a photo and crop it square (pan + pinch zoom) as a playlist's
/// custom cover.
struct PlaylistCoverCropperView: View {
    let playlist: Playlist
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var store = PlaylistCoverStore.shared

    @State private var pickerItem: PhotosPickerItem?
    @State private var pickedImage: UIImage?
    @State private var scale: CGFloat = 1
    @State private var offset: CGSize = .zero
    @GestureState private var gestureScale: CGFloat = 1
    @GestureState private var gestureOffset: CGSize = .zero

    private let frameSide: CGFloat = 320

    var body: some View {
        NavigationStack {
            ZStack {
                ArtworkBackdrop()
                VStack(spacing: 20) {
                    if let image = pickedImage {
                        cropArea(image: image)
                        Text("Drag to position, pinch to zoom.")
                            .font(.caption)
                            .foregroundColor(Theme.textDim)
                    } else if let existing = store.image(for: playlist.id) {
                        Image(uiImage: existing)
                            .resizable()
                            .scaledToFill()
                            .frame(width: frameSide, height: frameSide)
                            .clipped()
                            .cornerRadius(16)
                        Text("Current custom cover")
                            .font(.caption)
                            .foregroundColor(Theme.textDim)
                    } else {
                        PlaylistCoverView(playlist: playlist, size: frameSide)
                        Text("No custom cover yet.")
                            .font(.caption)
                            .foregroundColor(Theme.textDim)
                    }

                    PhotosPicker(selection: $pickerItem, matching: .images) {
                        Label(pickedImage == nil ? "Choose photo" : "Choose a different photo",
                              systemImage: "photo.on.rectangle")
                            .font(.headline)
                            .foregroundColor(Theme.text)
                            .padding(.horizontal, 22)
                            .padding(.vertical, 12)
                            .sonariqGlassPill()
                    }

                    if pickedImage != nil {
                        Button {
                            if let cropped = renderCrop() {
                                store.save(cropped, for: playlist.id)
                            }
                            dismiss()
                        } label: {
                            Label("Save cover", systemImage: "checkmark")
                                .font(.headline)
                                .foregroundColor(.black)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 13)
                                .background(Theme.accent, in: Capsule())
                        }
                        .padding(.horizontal)
                    }

                    if store.hasCustomCover(for: playlist.id) {
                        Button(role: .destructive) {
                            store.remove(for: playlist.id)
                            dismiss()
                        } label: {
                            Label("Remove custom cover", systemImage: "trash")
                                .foregroundColor(Theme.accentSoft)
                        }
                    }

                    Spacer()
                }
                .padding(.top, 20)
            }
            .navigationTitle("Playlist cover")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .foregroundColor(Theme.text)
                }
            }
            .onChange(of: pickerItem) { _, item in
                guard let item else { return }
                Task {
                    if let data = try? await item.loadTransferable(type: Data.self),
                       let image = UIImage(data: data) {
                        await MainActor.run {
                            pickedImage = image.normalizedOrientation()
                            scale = 1
                            offset = .zero
                        }
                    }
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    private func cropArea(image: UIImage) -> some View {
        let display = displaySize(for: image, scale: scale * gestureScale)
        let clamped = clampedOffset(
            CGSize(width: offset.width + gestureOffset.width,
                   height: offset.height + gestureOffset.height),
            display: display)
        return Image(uiImage: image)
            .resizable()
            .frame(width: display.width, height: display.height)
            .offset(clamped)
            .frame(width: frameSide, height: frameSide)
            .clipped()
            .cornerRadius(16)
            .overlay(
                RoundedRectangle(cornerRadius: 16)
                    .strokeBorder(Color.white.opacity(0.5), lineWidth: 1)
            )
            .contentShape(Rectangle())
            .gesture(
                DragGesture()
                    .updating($gestureOffset) { value, state, _ in
                        state = value.translation
                    }
                    .onEnded { value in
                        offset = clampedOffset(
                            CGSize(width: offset.width + value.translation.width,
                                   height: offset.height + value.translation.height),
                            display: displaySize(for: image, scale: scale))
                    }
            )
            .simultaneousGesture(
                MagnificationGesture()
                    .updating($gestureScale) { value, state, _ in
                        state = value
                    }
                    .onEnded { value in
                        scale = min(max(scale * value, 1), 5)
                        offset = clampedOffset(offset,
                                               display: displaySize(for: image, scale: scale))
                    }
            )
    }

    /// Size the image is drawn at inside the square frame: aspect-fill
    /// at scale 1, zoomed from there.
    private func displaySize(for image: UIImage, scale: CGFloat) -> CGSize {
        let w = max(image.size.width, 1), h = max(image.size.height, 1)
        let k = max(frameSide / w, frameSide / h) * scale
        return CGSize(width: w * k, height: h * k)
    }

    private func clampedOffset(_ proposed: CGSize, display: CGSize) -> CGSize {
        let maxX = max((display.width - frameSide) / 2, 0)
        let maxY = max((display.height - frameSide) / 2, 0)
        return CGSize(
            width: min(max(proposed.width, -maxX), maxX),
            height: min(max(proposed.height, -maxY), maxY))
    }

    /// Renders exactly what the square frame shows, at 600×600.
    private func renderCrop() -> UIImage? {
        guard let image = pickedImage else { return nil }
        let display = displaySize(for: image, scale: scale)
        let clamped = clampedOffset(offset, display: display)
        let k = display.width / max(image.size.width, 1)
        let cropOrigin = CGPoint(
            x: (display.width / 2 - clamped.width - frameSide / 2) / k,
            y: (display.height / 2 - clamped.height - frameSide / 2) / k)
        let cropSide = frameSide / k
        let outputSide: CGFloat = 600
        let renderer = UIGraphicsImageRenderer(
            size: CGSize(width: outputSide, height: outputSide))
        return renderer.image { _ in
            let drawScale = outputSide / cropSide
            image.draw(in: CGRect(
                x: -cropOrigin.x * drawScale,
                y: -cropOrigin.y * drawScale,
                width: image.size.width * drawScale,
                height: image.size.height * drawScale))
        }
    }
}

private extension UIImage {
    /// Bakes EXIF orientation into the pixels so crop maths is simple.
    func normalizedOrientation() -> UIImage {
        guard imageOrientation != .up else { return self }
        let renderer = UIGraphicsImageRenderer(size: size)
        return renderer.image { _ in
            draw(in: CGRect(origin: .zero, size: size))
        }
    }
}
