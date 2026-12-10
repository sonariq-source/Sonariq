import SwiftUI

/// Album / artist / playlist page: header plus the full track list, all
/// playable through the engine.
struct BrowseDetailView: View {
    @EnvironmentObject var player: PlayerService
    let item: BrowseItem

    @State private var result: BrowseResult?
    @State private var loading = true
    @State private var error: String?
    @StateObject private var downloader = CollectionDownloader()

    var body: some View {
        ZStack {
            ArtworkBackdrop()
            if loading {
                ProgressView().tint(Theme.accent)
            } else if let error {
                Text(error)
                    .foregroundColor(Theme.textDim)
                    .multilineTextAlignment(.center)
                    .padding()
            } else if let result {
                List {
                    Section {
                        HStack(spacing: 16) {
                            RemoteThumb(url: result.artworkURL ?? item.artworkURL,
                                        size: 120, cornerRadius: 12)
                            VStack(alignment: .leading, spacing: 6) {
                                Text(result.title.isEmpty ? item.title : result.title)
                                    .foregroundColor(Theme.text)
                                    .font(.title3).bold()
                                    .lineLimit(3)
                                if !result.subtitle.isEmpty {
                                    Text(result.subtitle)
                                        .foregroundColor(Theme.textDim)
                                        .font(.subheadline)
                                        .lineLimit(3)
                                }
                                Text("\(result.tracks.count) songs")
                                    .foregroundColor(Theme.accentSoft)
                                    .font(.caption).bold()
                            }
                            Spacer()
                        }
                        .padding(.vertical, 8)

                        if !result.tracks.isEmpty {
                            Button {
                                player.playRemoteTracks(result.tracks, startingAt: 0)
                            } label: {
                                Label("Play all", systemImage: "play.fill")
                                    .bold()
                                    .foregroundColor(.black)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(Theme.accent)
                                    .cornerRadius(12)
                            }
                            .buttonStyle(.plain)

                            downloadAllButton(tracks: result.tracks)
                        }
                    }
                    .listRowBackground(Color.white.opacity(0.06))

                    if !result.tracks.isEmpty {
                        Section {
                            ForEach(Array(result.tracks.enumerated()), id: \.element.id) { idx, track in
                                Button {
                                    player.playRemoteTracks(result.tracks, startingAt: idx)
                                } label: {
                                    HStack(spacing: 12) {
                                        Text("\(idx + 1)")
                                            .foregroundColor(Theme.textDim)
                                            .font(.subheadline)
                                            .frame(width: 24)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(track.title)
                                                .foregroundColor(Theme.text)
                                                .lineLimit(1)
                                            Text(track.artist)
                                                .foregroundColor(Theme.textDim)
                                                .font(.subheadline)
                                                .lineLimit(1)
                                        }
                                        Spacer()
                                        if track.duration > 0 {
                                            Text(Theme.formatTime(track.duration))
                                                .foregroundColor(Theme.textDim)
                                                .font(.caption)
                                        }
                                    }
                                    .padding(.vertical, 2)
                                }
                            }
                        } header: {
                            Text("Tracks").foregroundColor(Theme.textDim)
                        }
                        .listRowBackground(Color.white.opacity(0.06))
                    }
                }
                .listStyle(.insetGrouped)
                .scrollContentBackground(.hidden)
            }
        }
        .navigationTitle(item.title)
        .navigationBarTitleDisplayMode(.inline)
        .task { await load() }
    }

    /// Stateful download-all button: offers the download, shows progress
    /// while it runs, and settles into the saved state once every track is
    /// in the cache.
    @ViewBuilder
    private func downloadAllButton(tracks: [RemoteTrack]) -> some View {
        switch downloader.state {
        case .saved:
            Label("Saved for offline", systemImage: "checkmark.circle.fill")
                .bold()
                .foregroundColor(Theme.accentSoft)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(Theme.surface2)
                .cornerRadius(12)
        case .downloading(let done, let total):
            HStack(spacing: 10) {
                ProgressView().tint(Theme.accent)
                Text("Downloading \(done) of \(total)")
                    .bold()
                    .foregroundColor(Theme.text)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 10)
            .background(Theme.surface2)
            .cornerRadius(12)
        case .partial(let failed):
            Button {
                downloader.downloadAll(tracks: tracks)
            } label: {
                Label("Retry \(failed) failed", systemImage: "arrow.clockwise")
                    .bold()
                    .foregroundColor(Theme.accent)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(Theme.surface2)
                    .cornerRadius(12)
            }
            .buttonStyle(.plain)
        case .idle:
            Button {
                downloader.downloadAll(tracks: tracks)
            } label: {
                Label("Download all", systemImage: "arrow.down.circle")
                    .bold()
                    .foregroundColor(Theme.text)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(Theme.surface2)
                    .cornerRadius(12)
            }
            .buttonStyle(.plain)
        }
    }

    private func load() async {
        do {
            result = try await InnerTube.shared.browse(browseId: item.browseId)
            loading = false
            if let result { downloader.refresh(tracks: result.tracks) }
        } catch {
            self.error = (error as? LocalizedError)?.errorDescription
                ?? "Couldn't open this page."
            loading = false
        }
    }
}
