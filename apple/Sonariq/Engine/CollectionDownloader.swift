import Foundation

/// One-tap download-all for a remote album / playlist / artist page.
///
/// The cache is per-track by design, so this is a sequential driver over
/// the existing per-track cache: each track goes through the same
/// `TrackCache.localFile` path playback uses, which means a downloaded
/// collection is exactly the set of files the player would have cached,
/// and tracks already on disk are skipped without a network fetch.
@MainActor
final class CollectionDownloader: ObservableObject {
    enum State: Equatable {
        case idle            // some tracks are not on disk yet
        case downloading(done: Int, total: Int)
        case saved           // every track is on disk
        case partial(failed: Int)
    }

    @Published private(set) var state: State = .idle

    private var task: Task<Void, Never>?

    /// Recomputes the saved state from what is actually on disk.
    func refresh(tracks: [RemoteTrack]) {
        guard task == nil else { return }
        Task {
            let songs = tracks.map(Song.init(remote:))
            var allCached = !songs.isEmpty
            for song in songs {
                let cached = await TrackCache.shared.isCached(song)
                if !cached { allCached = false; break }
            }
            if task == nil { state = allCached ? .saved : .idle }
        }
    }

    func downloadAll(tracks: [RemoteTrack]) {
        guard task == nil, !tracks.isEmpty else { return }
        let songs = tracks.map(Song.init(remote:))
        state = .downloading(done: 0, total: songs.count)
        task = Task {
            var done = 0
            var failed = 0
            for song in songs {
                if await TrackCache.shared.isCached(song) {
                    done += 1
                } else {
                    do {
                        _ = try await TrackCache.shared.localFile(for: song)
                        done += 1
                    } catch {
                        failed += 1
                    }
                }
                state = .downloading(done: done + failed, total: songs.count)
            }
            task = nil
            state = failed == 0 ? .saved : .partial(failed: failed)
        }
    }
}
