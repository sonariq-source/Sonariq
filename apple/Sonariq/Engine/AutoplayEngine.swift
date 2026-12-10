import Foundation

/// Picks what plays next when the queue runs out, mirroring the companion
/// app's rules: related tracks first, a popularity pool merged in with a
/// bounded lift, compatibility scoring, and a per-session memory so nothing
/// repeats within a session.
@MainActor
final class AutoplayEngine {
    static let shared = AutoplayEngine()
    private init() {}

    /// Identity keys of everything played (or queued by autoplay) this session.
    private(set) var sessionPlayedIds: Set<String> = []
    /// Play counts per normalised artist, for fatigue damping.
    private var sessionArtistCounts: [String: Int] = [:]

    // MARK: Session memory

    static func key(for song: Song) -> String {
        song.videoId ?? "local-\(song.id)"
    }

    func notePlayed(_ song: Song) {
        sessionPlayedIds.insert(Self.key(for: song))
        let artist = Self.normalise(song.artist)
        if !artist.isEmpty {
            sessionArtistCounts[artist, default: 0] += 1
        }
    }

    func resetSession() {
        sessionPlayedIds.removeAll()
        sessionArtistCounts.removeAll()
    }

    // MARK: Suggestions

    func suggestions(after seed: Song, in queue: [Song]) async -> [Song] {
        // Candidate sources. Failures in one source never sink the others:
        // related/charts swallow their own errors, search is try?.
        var relatedTracks: [RemoteTrack] = []
        var chartTracks: [RemoteTrack] = []
        let country = Locale.current.region?.identifier
        if let videoId = seed.videoId {
            async let related = InnerTube.shared.related(videoId: videoId)
            async let charts = InnerTube.shared.charts(country: country)
            relatedTracks = await related
            chartTracks = await charts
        } else {
            async let charts = InnerTube.shared.charts(country: country)
            if let results = try? await InnerTube.shared.search(query: seed.artist, filter: .songs) {
                relatedTracks = results.tracks
            }
            chartTracks = await charts
        }

        let seedKey = Self.key(for: seed)
        let queueKeys = Set(queue.map(Self.key(for:)))
        let seedArtist = Self.normalise(seed.artist)
        let seedTokens = Self.tokens(of: seed.artist + " " + seed.title)
        let seedArtistTokens = Self.tokens(of: seed.artist)

        struct Candidate {
            let track: RemoteTrack
            var base: Double
            var inRelated: Bool
        }
        var byVideoId: [String: Candidate] = [:]
        var order: [String] = []

        for (rank, track) in relatedTracks.enumerated() {
            guard !track.videoId.isEmpty, byVideoId[track.videoId] == nil else { continue }
            byVideoId[track.videoId] = Candidate(track: track, base: 1.0 / Double(rank + 1), inRelated: true)
            order.append(track.videoId)
        }
        let chartCount = chartTracks.count
        for (index, track) in chartTracks.enumerated() {
            guard !track.videoId.isEmpty else { continue }
            let lift = 0.45 + 0.20 * (1.0 - Double(index) / Double(max(1, chartCount)))
            if var existing = byVideoId[track.videoId] {
                existing.base = min(1.2, existing.base + lift)
                byVideoId[track.videoId] = existing
            } else {
                byVideoId[track.videoId] = Candidate(track: track, base: lift, inRelated: false)
                order.append(track.videoId)
            }
        }

        var seenPairs = Set<String>()
        var scored: [(track: RemoteTrack, score: Double)] = []
        for videoId in order {
            guard let candidate = byVideoId[videoId] else { continue }
            let track = candidate.track

            // Hard rejects.
            if track.videoId == seed.videoId || videoId == seedKey { continue }
            if queueKeys.contains(videoId) || sessionPlayedIds.contains(videoId) { continue }
            if track.duration > 0, track.duration < 30 || track.duration > 600 { continue }
            let pair = Self.normalise(track.title) + "|" + Self.normalise(track.artist)
            if !seenPairs.insert(pair).inserted { continue }
            if Self.versionConflict(seedTitle: seed.title, candidateTitle: track.title) { continue }

            let artist = Self.normalise(track.artist)
            let sameArtist = !artist.isEmpty && artist == seedArtist

            // Fit gate: popularity alone never rescues a chart-only track
            // with no connection to the seed.
            if !candidate.inRelated, !sameArtist {
                let titleFit = Self.tokens(of: track.title)
                    .filter { $0.count >= 4 }
                    .contains { seedTokens.contains($0) }
                let artistFit = !Self.tokens(of: track.artist)
                    .intersection(seedArtistTokens).isEmpty
                if !titleFit, !artistFit { continue }
            }

            var score = candidate.base
            if sameArtist { score += 0.35 }
            let plays = sessionArtistCounts[artist] ?? 0
            if plays > 2 { score -= 0.05 * Double(plays - 2) }
            scored.append((track, score))
        }

        scored.sort { $0.score > $1.score }
        return scored.prefix(15).map { Song(remote: $0.track) }
    }

    // MARK: Text helpers

    /// Lowercased, punctuation collapsed to single spaces.
    static func normalise(_ s: String) -> String {
        let scalars = s.lowercased().unicodeScalars.map {
            CharacterSet.alphanumerics.contains($0) ? Character($0) : " "
        }
        return String(scalars).split(separator: " ").joined(separator: " ")
    }

    private static func tokens(of s: String) -> Set<String> {
        Set(normalise(s).split(separator: " ").map(String.init))
    }

    // MARK: Version sanity

    private static let versionMarkers = ["sped up", "radio edit", "remix", "live", "acoustic", "slowed"]

    /// Text inside (...) or [...] segments, lowercased.
    private static func bracketSegments(_ title: String) -> [String] {
        var segments: [String] = []
        var current: String?
        for ch in title {
            if ch == "(" || ch == "[" {
                current = ""
            } else if ch == ")" || ch == "]" {
                if let c = current { segments.append(c.lowercased()) }
                current = nil
            } else if current != nil {
                current!.append(ch)
            }
        }
        return segments
    }

    /// The title with bracketed segments removed, normalised.
    private static func unbracketed(_ title: String) -> String {
        var out = ""
        var depth = 0
        for ch in title {
            if ch == "(" || ch == "[" { depth += 1 }
            else if ch == ")" || ch == "]" { depth = max(0, depth - 1) }
            else if depth == 0 { out.append(ch) }
        }
        return normalise(out)
    }

    private static func markers(in title: String) -> Set<String> {
        var found = Set<String>()
        for segment in bracketSegments(title) {
            for marker in versionMarkers where segment.contains(marker) {
                found.insert(marker)
            }
        }
        let flat = unbracketed(title)
        for marker in versionMarkers {
            if flat == marker || flat.hasSuffix(" " + marker) { found.insert(marker) }
        }
        return found
    }

    /// Base title: brackets gone, trailing version markers stripped.
    private static func baseTitle(_ title: String) -> String {
        var flat = unbracketed(title)
        var stripped = true
        while stripped {
            stripped = false
            for marker in versionMarkers {
                if flat == marker { flat = ""; stripped = true }
                else if flat.hasSuffix(" " + marker) {
                    flat = String(flat.dropLast(marker.count + 1))
                    stripped = true
                }
            }
        }
        return flat
    }

    /// True when two titles are the same song on paper but declare different
    /// hard versions (one says Remix, the other does not, and so on).
    private static func versionConflict(seedTitle: String, candidateTitle: String) -> Bool {
        let seedBase = baseTitle(seedTitle)
        guard !seedBase.isEmpty, seedBase == baseTitle(candidateTitle) else { return false }
        return markers(in: seedTitle) != markers(in: candidateTitle)
    }
}
