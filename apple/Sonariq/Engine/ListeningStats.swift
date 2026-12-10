import Foundation
import Combine

/// One track's accumulated listening record.
struct TrackPlayRecord: Codable {
    var key: String
    var title: String
    var artist: String
    var plays: Int
    var secondsListened: Double
    var lastPlayedAt: Date
}

/// Everything ListeningStats persists: per-track records, per-day totals,
/// and grand totals. Collected only from real playback events — a play is
/// counted when a track genuinely starts, seconds accrue from playback
/// ticks, never from estimates.
struct ListeningStatsData: Codable {
    var tracks: [String: TrackPlayRecord] = [:]
    /// "yyyy-MM-dd" (local) -> seconds listened that day.
    var dailySeconds: [String: Double] = [:]
    var totalSeconds: Double = 0
    var totalPlays: Int = 0
}

@MainActor
final class ListeningStats: ObservableObject {
    static let shared = ListeningStats()

    @Published private(set) var data = ListeningStatsData()

    /// Identity key of the track currently accruing seconds, if any.
    private var currentKey: String?
    private var lastSave = Date.distantPast
    private var saveScheduled = false

    private init() {
        load()
    }

    // MARK: Playback events

    /// A track genuinely started: that is one play. Calling again for the
    /// next track (or a replay) counts another.
    func beginTrack(_ song: Song) {
        let key = song.videoId ?? "local-\(song.id)"
        currentKey = key
        let now = Date()
        var record = data.tracks[key] ?? TrackPlayRecord(
            key: key, title: song.title, artist: song.artist,
            plays: 0, secondsListened: 0, lastPlayedAt: now)
        record.title = song.title
        record.artist = song.artist
        record.plays += 1
        record.lastPlayedAt = now
        data.tracks[key] = record
        data.totalPlays += 1
        scheduleSave()
    }

    /// Accrue real listened time to the current track, today, and the total.
    /// Deltas are small playback ticks; anything over 60s is a bogus jump
    /// (a pause, a seek, a clock change) and is ignored.
    func addListened(seconds: Double) {
        guard let key = currentKey, seconds > 0, seconds <= 60 else { return }
        guard var record = data.tracks[key] else { return }
        record.secondsListened += seconds
        data.tracks[key] = record
        data.dailySeconds[Self.dayKey(for: Date()), default: 0] += seconds
        data.totalSeconds += seconds
        scheduleSave()
    }

    /// Playback stopped or moved on: flush to disk and clear the current
    /// track so stray ticks afterwards accrue to nothing.
    func endTrack() {
        currentKey = nil
        saveNow()
    }

    // MARK: Queries

    func topTracks(limit: Int) -> [TrackPlayRecord] {
        data.tracks.values
            .sorted {
                if $0.plays != $1.plays { return $0.plays > $1.plays }
                return $0.secondsListened > $1.secondsListened
            }
            .prefix(limit)
            .map { $0 }
    }

    func topArtists(limit: Int) -> [(artist: String, plays: Int, seconds: Double)] {
        var byArtist: [String: (plays: Int, seconds: Double)] = [:]
        for record in data.tracks.values {
            var entry = byArtist[record.artist] ?? (plays: 0, seconds: 0)
            entry.plays += record.plays
            entry.seconds += record.secondsListened
            byArtist[record.artist] = entry
        }
        return byArtist
            .map { (artist: $0.key, plays: $0.value.plays, seconds: $0.value.seconds) }
            .sorted {
                if $0.plays != $1.plays { return $0.plays > $1.plays }
                return $0.seconds > $1.seconds
            }
            .prefix(limit)
            .map { $0 }
    }

    func secondsToday() -> Double {
        data.dailySeconds[Self.dayKey(for: Date())] ?? 0
    }

    // MARK: Persistence

    private static var fileURL: URL {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return dir.appendingPathComponent("sonariq-stats.json")
    }

    private func load() {
        guard let raw = try? Data(contentsOf: Self.fileURL) else { return }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        if let decoded = try? decoder.decode(ListeningStatsData.self, from: raw) {
            data = decoded
        }
    }

    /// Debounced save: at most one write every 5 seconds; endTrack saves
    /// immediately via saveNow.
    private func scheduleSave() {
        guard !saveScheduled else { return }
        saveScheduled = true
        let delay = max(0, 5 - Date().timeIntervalSince(lastSave))
        Task { [weak self] in
            if delay > 0 {
                try? await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000))
            }
            guard let self else { return }
            self.saveScheduled = false
            self.saveNow()
        }
    }

    private func saveNow() {
        lastSave = Date()
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        guard let raw = try? encoder.encode(data) else { return }
        let url = Self.fileURL
        try? FileManager.default.createDirectory(
            at: url.deletingLastPathComponent(),
            withIntermediateDirectories: true)
        try? raw.write(to: url, options: .atomic)
    }

    private static func dayKey(for date: Date) -> String {
        let formatter = DateFormatter()
        formatter.calendar = Calendar.current
        formatter.timeZone = TimeZone.current
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.string(from: date)
    }
}
