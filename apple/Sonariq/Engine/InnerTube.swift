import Foundation

// MARK: - JSON navigation helpers

/// Null-safe JSON accessors that never throw; the responses are deeply nested
/// and their layout drifts, so every hop is optional.
enum J {
    static func dict(_ v: Any?) -> [String: Any]? { v as? [String: Any] }
    static func arr(_ v: Any?) -> [Any]? { v as? [Any] }
    static func str(_ v: Any?) -> String? { v as? String }
    static func int(_ v: Any?) -> Int? {
        if let i = v as? Int { return i }
        if let d = v as? Double { return Int(d) }
        if let s = v as? String { return Int(s) }
        return nil
    }
    static func dbl(_ v: Any?) -> Double? {
        if let d = v as? Double { return d }
        if let i = v as? Int { return Double(i) }
        if let s = v as? String { return Double(s) }
        return nil
    }

    /// `node.text.runs[].text` joined — the standard YouTube text shape.
    static func runsText(_ node: Any?) -> String {
        guard let runs = arr(dict(node)?["runs"]) else { return "" }
        return runs.compactMap { str(dict($0)?["text"]) }.joined()
    }

    /// Last (largest) thumbnail URL under `thumbnail.musicThumbnailRenderer`.
    static func lastThumb(_ node: Any?) -> String? {
        guard let thumbs = thumbList(node) else { return nil }
        return thumbs.compactMap { str(dict($0)?["url"]) }.last
    }

    /// Last thumbnail's width/height, when present.
    static func lastThumbSize(_ node: Any?) -> (w: Double, h: Double)? {
        guard let last = dict(thumbList(node)?.last),
              let w = dbl(last["width"]), let h = dbl(last["height"]), h > 0 else { return nil }
        return (w, h)
    }

    private static func thumbList(_ node: Any?) -> [Any]? {
        // Callers pass the thumbnail node itself
        // ({musicThumbnailRenderer: {thumbnail: {thumbnails: [...]}}}), but
        // accept the parent shape ({thumbnail: {...}}) and the bare
        // playlist-panel shape ({thumbnails: [...]}) too. Assuming the
        // parent shape here once made every artwork lookup miss by one
        // "thumbnail" level and blanked artwork app-wide.
        guard let d = dict(node) else { return nil }
        if let renderer = dict(d["musicThumbnailRenderer"]),
           let inner = dict(renderer["thumbnail"]) {
            return arr(inner["thumbnails"])
        }
        if let thumb = dict(d["thumbnail"]) {
            return thumbList(thumb)
        }
        return arr(d["thumbnails"])
    }

    /// Artwork URL for a node, upgraded to a display-worthy size, with a
    /// videoId-derived fallback for song/video items whose renderer carried
    /// no thumbnails.
    static func artworkURL(_ node: Any?, videoId: String? = nil) -> URL? {
        if let raw = lastThumb(node), let url = upgradedArtworkURL(raw) {
            return url
        }
        if let videoId, !videoId.isEmpty {
            return URL(string: "https://i.ytimg.com/vi/\(videoId)/hqdefault.jpg")
        }
        return nil
    }

    /// Thumbnail URLs arrive tiny (=w60-h60 and friends); ask the image
    /// service for a size that survives the now-playing screen.
    private static func upgradedArtworkURL(_ raw: String) -> URL? {
        var s = raw
        if s.hasPrefix("//") { s = "https:" + s }
        if s.contains("googleusercontent.com") || s.contains("ggpht.com") {
            // Trailing size spec: =w120-h120-l90-rj, =s88, -w120-h120, ...
            if let r = s.range(of: "=[a-z][0-9].*$", options: .regularExpression) {
                s = String(s[..<r.lowerBound]) + "=w544-h544-l90-rj"
            } else if let r = s.range(of: "-w[0-9]+-h[0-9]+.*$", options: .regularExpression) {
                s = String(s[..<r.lowerBound]) + "-w544-h544-l90-rj"
            }
        }
        return URL(string: s)
    }

    /// Depth-first collection of every renderer object named `name`.
    static func collectRenderers(_ root: Any, named name: String) -> [[String: Any]] {
        var out: [[String: Any]] = []
        func walk(_ v: Any) {
            if let d = v as? [String: Any] {
                if d[name] != nil, let r = d[name] as? [String: Any] { out.append(r) }
                for child in d.values { walk(child) }
            } else if let a = v as? [Any] {
                for child in a { walk(child) }
            }
        }
        walk(root)
        return out
    }

    /// True when any string key or value in the subtree mentions `needle`.
    static func subtreeMentions(_ root: Any, _ needle: String) -> Bool {
        if let d = root as? [String: Any] {
            for (k, v) in d {
                if k.contains(needle) { return true }
                if subtreeMentions(v, needle) { return true }
            }
        } else if let a = root as? [Any] {
            for v in a { if subtreeMentions(v, needle) { return true } }
        } else if let s = root as? String, s.contains(needle) {
            return true
        }
        return false
    }
}

// MARK: - Models

/// A streamable song found through search or browse.
struct RemoteTrack: Identifiable, Hashable {
    let videoId: String
    let title: String
    let artist: String
    let album: String
    let duration: TimeInterval
    let artworkURL: URL?
    let isExplicit: Bool
    var id: String { videoId }
}

/// An album, artist or playlist row.
struct BrowseItem: Identifiable, Hashable {
    enum Kind: Hashable { case album, artist, playlist, other }
    let browseId: String
    let title: String
    let subtitle: String
    let kind: Kind
    let artworkURL: URL?
    var id: String { browseId }
}

enum SearchFilter: String, CaseIterable, Identifiable {
    case all, songs, videos, albums, artists, playlists
    var id: String { rawValue }
    var label: String { rawValue.capitalized }

    /// Fixed base64 filter params (omit for All).
    var params: String? {
        switch self {
        case .all: return nil
        case .songs: return "EgWKAQIIAWoKEAkQChAFEAMQBA=="
        case .videos: return "EgWKAQIQAWoKEAkQChAFEAMQBA=="
        case .albums: return "EgWKAQIYAWoKEAkQChAFEAMQBA=="
        case .artists: return "EgWKAQIgAWoKEAkQChAFEAMQBA=="
        case .playlists: return "EgWKAQIoAWoKEAkQChAFEAMQBA=="
        }
    }
}

struct SearchResults {
    let topTrack: RemoteTrack?
    let tracks: [RemoteTrack]
    let items: [BrowseItem]
}

struct BrowseResult {
    let title: String
    let subtitle: String
    let artworkURL: URL?
    let tracks: [RemoteTrack]
}


/// One playable or browsable card/row in a live Home shelf.
struct HomeItem: Identifiable, Hashable {
    let id: String
    let title: String
    let subtitle: String
    let artworkURL: URL?
    let track: RemoteTrack?
    let browseItem: BrowseItem?
}

/// A live Home shelf exactly as the service returned it. Titles are not
/// invented locally: quick picks, releases, charts and mood shelves keep
/// the service's own wording and order.
struct HomeSection: Identifiable, Hashable {
    let id: String
    let title: String
    let subtitle: String
    let items: [HomeItem]

    var tracks: [RemoteTrack] { items.compactMap(\.track) }
}

// MARK: - InnerTube client

/// YouTube Music's internal API, as the app's engine speaks it: WEB_REMIX for
/// browse/search, native IOS for the player (stream URLs). Guest mode — no
/// login, no secrets; the visitorData token is minted, not stored.
final class InnerTube {
    static let shared = InnerTube()

    private static let musicHost = "https://music.youtube.com/youtubei/v1"
    /// Shared with the stream resolver's WEB_REMIX ladder identity so the
    /// two never drift apart.
    static let webRemixVersion = "1.20260707.12.00"
    static let webRemixUA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    private let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 15
        c.timeoutIntervalForResource = 30
        return URLSession(configuration: c)
    }()

    private var visitorData: String?
    private var visitorTask: Task<String?, Never>?

    private init() {}

    // MARK: Visitor data

    /// Minted from sw.js_data; load-bearing — without it the player answers
    /// LOGIN_REQUIRED or hands out URLs that 403 on real reads.
    func ensureVisitorData() async -> String? {
        if let v = visitorData { return v }
        if let t = visitorTask { return await t.value }
        let task = Task<String?, Never> { [weak self] in
            guard let self else { return nil }
            do {
                var req = URLRequest(url: URL(string: "https://www.youtube.com/sw.js_data")!)
                req.setValue(Self.webRemixUA, forHTTPHeaderField: "User-Agent")
                let (data, _) = try await self.session.data(for: req)
                guard data.count > 5 else { return nil }
                let json = String(data: data.dropFirst(5), encoding: .utf8) ?? ""
                let pattern = "Cg[A-Za-z0-9_%-]{40,}"
                if let r = json.range(of: pattern, options: .regularExpression) {
                    let v = String(json[r])
                    self.visitorData = v
                    return v
                }
            } catch { /* guest still works for search */ }
            return nil
        }
        visitorTask = task
        let v = await task.value
        visitorTask = nil
        return v
    }

    /// Drops the cached token and mints a fresh one. Used when the player
    /// answers LOGIN_REQUIRED: the session is burned, and retrying with
    /// the same token only repeats the refusal.
    func refreshVisitorData() async -> String? {
        visitorData = nil
        visitorTask = nil
        return await ensureVisitorData()
    }

    // MARK: Transport

    private func musicRequest(endpoint: String, body: [String: Any], country: String? = nil) async throws -> [String: Any] {
        let url = URL(string: "\(Self.musicHost)/\(endpoint)?prettyPrint=false&hl=en")!
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(Self.webRemixUA, forHTTPHeaderField: "User-Agent")
        req.setValue("https://music.youtube.com", forHTTPHeaderField: "Origin")
        req.setValue("https://music.youtube.com", forHTTPHeaderField: "X-Origin")
        req.setValue("https://music.youtube.com/", forHTTPHeaderField: "Referer")
        req.setValue("67", forHTTPHeaderField: "X-YouTube-Client-Name")
        req.setValue(Self.webRemixVersion, forHTTPHeaderField: "X-YouTube-Client-Version")
        if let v = await ensureVisitorData() {
            req.setValue(v, forHTTPHeaderField: "X-Goog-Visitor-Id")
        }
        var full = body
        var context = (full["context"] as? [String: Any]) ?? [:]
        var client = (context["client"] as? [String: Any]) ?? [:]
        client["clientName"] = "WEB_REMIX"
        client["clientVersion"] = Self.webRemixVersion
        client["hl"] = "en"
        client["gl"] = country ?? "US"
        if let v = visitorData { client["visitorData"] = v }
        context["client"] = client
        context["user"] = ["lockedSafetyMode": false]
        context["request"] = ["useSsl": true]
        full["context"] = context
        req.httpBody = try JSONSerialization.data(withJSONObject: full)
        let (data, _) = try await session.data(for: req)
        guard let json = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw InnerTubeError.badResponse
        }
        // Harvest visitorData whenever the API offers it.
        if let v = J.str(J.dict(json["responseContext"])?["visitorData"]) {
            visitorData = v
        }
        return json
    }

    // MARK: Search

    func search(query: String, filter: SearchFilter) async throws -> SearchResults {
        var body: [String: Any] = ["query": query]
        if let p = filter.params { body["params"] = p }
        let json = try await musicRequest(endpoint: "search", body: body)
        return Self.parseSearch(json, includeVideos: filter == .videos)
    }


    /// Live Home feed: the service's own shelves (quick picks, new
    /// releases, charts/trending, moods/genres and whatever else this
    /// session is offered), parsed without inventing sections or content.
    func homeFeed() async throws -> [HomeSection] {
        let json = try await musicRequest(endpoint: "browse", body: ["browseId": "FEmusic_home"])
        let sections = Self.parseHomeFeed(json)
        guard !sections.isEmpty else { throw InnerTubeError.badResponse }
        return sections
    }

    /// Album / artist / playlist page: header plus its track list.
    func browse(browseId: String, country: String? = nil) async throws -> BrowseResult {
        let json = try await musicRequest(endpoint: "browse", body: ["browseId": browseId], country: country)
        var title = "", subtitle = "", artwork: URL?
        if let header = J.dict(json["header"]) {
            if let h = J.dict(header["musicDetailHeaderRenderer"]) {
                title = J.runsText(h["title"])
                subtitle = J.runsText(h["subtitle"])
                artwork = J.artworkURL(h["thumbnail"])
            } else if let h = J.dict(header["musicImmersiveHeaderRenderer"]) {
                title = J.runsText(h["title"])
                artwork = J.artworkURL(h["thumbnail"])
            }
        }
        let renderers = J.collectRenderers(json, named: "musicResponsiveListItemRenderer")
        var seen = Set<String>()
        let tracks: [RemoteTrack] = renderers.compactMap { Self.parseTrack($0)?.track }
            .filter { seen.insert($0.videoId).inserted }
        return BrowseResult(title: title, subtitle: subtitle, artworkURL: artwork, tracks: tracks)
    }

    /// The charts page for a country (nil = default region), as a flat track
    /// list in chart order. Any failure yields an empty list.
    func charts(country: String?) async -> [RemoteTrack] {
        do {
            return try await browse(browseId: "FEmusic_charts", country: country).tracks
        } catch {
            return []
        }
    }

    /// The up-next / related list for a track, from the "next" endpoint's
    /// playlist panel. Any failure yields an empty list. Results are deduped
    /// by videoId; the seed itself may appear and is left for callers to drop.
    func related(videoId: String) async -> [RemoteTrack] {
        do {
            let json = try await musicRequest(endpoint: "next", body: [
                "videoId": videoId,
                "playlistId": "RDAMVM\(videoId)",
                "racyCheckOk": true,
                "contentCheckOk": true,
            ])
            let renderers = J.collectRenderers(json, named: "playlistPanelVideoRenderer")
            var seen = Set<String>()
            var tracks: [RemoteTrack] = []
            for r in renderers {
                guard let vid = J.str(J.dict(J.dict(r["navigationEndpoint"])?["watchEndpoint"])?["videoId"]),
                      !vid.isEmpty, seen.insert(vid).inserted else { continue }
                let title = J.runsText(r["title"])
                guard !title.isEmpty else { continue }
                let byline = J.runsText(r["longBylineText"])
                let artist = byline.split(separator: "•").first
                    .map { $0.trimmingCharacters(in: .whitespaces) } ?? ""
                let duration = J.str(J.dict(r["lengthText"])?["simpleText"])
                    .flatMap { Self.parseDuration($0) } ?? 0
                let art = J.artworkURL(r["thumbnail"], videoId: vid)
                tracks.append(RemoteTrack(videoId: vid, title: title, artist: artist,
                                          album: "", duration: duration, artworkURL: art,
                                          isExplicit: false))
            }
            return tracks
        } catch {
            return []
        }
    }


    // MARK: Home feed parsing

    private static func parseHomeFeed(_ json: [String: Any]) -> [HomeSection] {
        var sections: [HomeSection] = []
        var seenSectionIds = Set<String>()

        func addSection(title: String, subtitle: String, contents: [Any]) {
            var seenItems = Set<String>()
            let items = contents.compactMap(parseHomeItem)
                .filter { seenItems.insert($0.id).inserted }
            guard !items.isEmpty else { return }
            let cleanTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
            let resolvedTitle = cleanTitle.isEmpty ? "Discover" : cleanTitle
            let id = "\(resolvedTitle.lowercased())|\(items.first?.id ?? "")"
            guard seenSectionIds.insert(id).inserted else { return }
            sections.append(HomeSection(
                id: id,
                title: resolvedTitle,
                subtitle: subtitle.trimmingCharacters(in: .whitespacesAndNewlines),
                items: Array(items.prefix(24))))
        }

        func shelfTitleAndSubtitle(_ shelf: [String: Any]) -> (String, String) {
            var title = textValue(shelf["title"])
            var subtitle = textValue(shelf["subtitle"])
            if subtitle.isEmpty { subtitle = textValue(shelf["strapline"]) }
            if let header = J.dict(shelf["header"]) {
                for rendererName in [
                    "musicCarouselShelfBasicHeaderRenderer",
                    "musicImmersiveHeaderRenderer",
                    "musicDetailHeaderRenderer",
                    "itemSectionHeaderRenderer",
                    "musicHeaderRenderer",
                ] {
                    guard let h = J.dict(header[rendererName]) else { continue }
                    if title.isEmpty { title = textValue(h["title"]) }
                    if subtitle.isEmpty { subtitle = textValue(h["strapline"]) }
                    if subtitle.isEmpty { subtitle = textValue(h["subtitle"]) }
                    break
                }
                if title.isEmpty { title = textValue(header["title"]) }
            }
            return (title, subtitle)
        }

        func walk(_ node: Any) {
            if let dict = node as? [String: Any] {
                for rendererName in [
                    "musicCarouselShelfRenderer",
                    "musicImmersiveCarouselShelfRenderer",
                    "musicShelfRenderer",
                    "musicCardShelfRenderer",
                    "itemSectionRenderer",
                ] {
                    if let shelf = J.dict(dict[rendererName]) {
                        let contents = J.arr(shelf["contents"]) ?? []
                        let wrapsShelf = contents.contains { child in
                            guard let childDict = J.dict(child) else { return false }
                            return childDict.keys.contains { $0.hasSuffix("ShelfRenderer") }
                        }
                        if wrapsShelf {
                            walk(contents)
                        } else {
                            let (title, subtitle) = shelfTitleAndSubtitle(shelf)
                            addSection(title: title, subtitle: subtitle, contents: contents)
                        }
                        return
                    }
                }
                // JSON dictionaries do not retain source order. Walk the
                // structural keys that carry page order first, then the
                // remaining keys deterministically.
                let priority = [
                    "contents", "tabs", "tabRenderer", "content",
                    "sectionListRenderer", "singleColumnBrowseResultsRenderer",
                    "twoColumnBrowseResultsRenderer", "secondaryContents",
                    "musicResponsiveListItemRenderer", "musicTwoRowItemRenderer",
                ]
                for key in priority {
                    if let child = dict[key] { walk(child) }
                }
                for key in dict.keys.sorted() where !priority.contains(key) {
                    if let child = dict[key] { walk(child) }
                }
            } else if let array = node as? [Any] {
                for child in array { walk(child) }
            }
        }

        walk(json)
        return sections
    }

    private static func textValue(_ node: Any?) -> String {
        if let s = J.str(node) { return s }
        let runs = J.runsText(node)
        if !runs.isEmpty { return runs }
        return J.str(J.dict(node)?["simpleText"]) ?? ""
    }

    private static func endpointInfo(_ endpoint: [String: Any]?)
        -> (videoId: String?, browseId: String?, pageType: String) {
        guard let endpoint else { return (nil, nil, "") }
        let videoId = J.str(J.dict(endpoint["watchEndpoint"])?["videoId"])
        let browse = J.dict(endpoint["browseEndpoint"])
        let browseId = J.str(browse?["browseId"])
        let configs = J.dict(browse?["browseEndpointContextSupportedConfigs"])
        let musicConfig = J.dict(configs?["browseEndpointContextMusicConfig"])
        let pageType = (J.str(musicConfig?["pageType"]) ?? "").uppercased()
        return (videoId, browseId, pageType)
    }

    private static func titleEndpoint(_ titleNode: Any?) -> [String: Any]? {
        guard let runs = J.arr(J.dict(titleNode)?["runs"]) else { return nil }
        for run in runs {
            if let endpoint = J.dict(J.dict(run)?["navigationEndpoint"]) {
                return endpoint
            }
        }
        return nil
    }

    private static func browseKind(pageType: String, subtitle: String) -> BrowseItem.Kind {
        let sub = subtitle.lowercased()
        if pageType.contains("ALBUM") || sub.hasPrefix("album") || sub.hasPrefix("single") || sub.hasPrefix("ep") {
            return .album
        }
        if pageType.contains("ARTIST") || sub.hasPrefix("artist") { return .artist }
        if pageType.contains("PLAYLIST") || sub.hasPrefix("playlist") { return .playlist }
        return .other
    }

    private static func parseHomeItem(_ node: Any) -> HomeItem? {
        guard let wrapper = J.dict(node) else { return nil }

        if let r = J.dict(wrapper["musicResponsiveListItemRenderer"]) {
            if let item = parseBrowseRow(r) {
                return HomeItem(id: "browse:\(item.browseId)", title: item.title,
                                subtitle: item.subtitle, artworkURL: item.artworkURL,
                                track: nil, browseItem: item)
            }
            if let parsed = parseTrack(r) {
                let track = parsed.track
                return HomeItem(id: "track:\(track.videoId)", title: track.title,
                                subtitle: track.artist, artworkURL: track.artworkURL,
                                track: track, browseItem: nil)
            }
            return nil
        }

        if let r = J.dict(wrapper["musicNavigationButtonRenderer"]) {
            let title = textValue(r["buttonText"])
            let info = endpointInfo(J.dict(r["clickCommand"]) ?? J.dict(r["navigationEndpoint"]))
            guard !title.isEmpty, let browseId = info.browseId else { return nil }
            let item = BrowseItem(browseId: browseId, title: title, subtitle: "",
                                  kind: .other, artworkURL: nil)
            return HomeItem(id: "browse:\(browseId)", title: title, subtitle: "",
                            artworkURL: nil, track: nil, browseItem: item)
        }

        let r = J.dict(wrapper["musicTwoRowItemRenderer"])
            ?? J.dict(wrapper["musicMultiRowListItemRenderer"])
            ?? J.dict(wrapper["musicCardShelfRenderer"])
        guard let r else { return nil }

        let title = textValue(r["title"])
        guard !title.isEmpty else { return nil }
        let subtitle = textValue(r["subtitle"])
        let endpoint = J.dict(r["navigationEndpoint"]) ?? titleEndpoint(r["title"])
        let info = endpointInfo(endpoint)
        let playlistVideoId = J.str(J.dict(r["playlistItemData"])?["videoId"])
        let artworkNode = r["thumbnailRenderer"] ?? r["thumbnail"]

        if let browseId = info.browseId, !browseId.isEmpty {
            let item = BrowseItem(
                browseId: browseId, title: title, subtitle: subtitle,
                kind: browseKind(pageType: info.pageType, subtitle: subtitle),
                artworkURL: J.artworkURL(artworkNode))
            return HomeItem(id: "browse:\(browseId)", title: title, subtitle: subtitle,
                            artworkURL: item.artworkURL, track: nil, browseItem: item)
        }

        guard let videoId = info.videoId ?? playlistVideoId, !videoId.isEmpty else { return nil }
        let (artist, duration) = parseSubtitle(subtitle)
        let track = RemoteTrack(
            videoId: videoId, title: title, artist: artist, album: "",
            duration: duration,
            artworkURL: J.artworkURL(artworkNode, videoId: videoId),
            isExplicit: J.subtreeMentions(r, "MUSIC_EXPLICIT_BADGE"))
        return HomeItem(id: "track:\(videoId)", title: title,
                        subtitle: artist.isEmpty ? subtitle : artist,
                        artworkURL: track.artworkURL, track: track, browseItem: nil)
    }

    // MARK: Search parsing

    private static func parseSearch(_ json: [String: Any], includeVideos: Bool) -> SearchResults {
        // Promoted top result lives on the card shelf, not in a row.
        var topTrack: RemoteTrack?
        for card in J.collectRenderers(json, named: "musicCardShelfRenderer") {
            if let vid = J.str(J.dict(J.dict(card["onTap"])?["watchEndpoint"])?["videoId"]) {
                let title = J.runsText(card["title"])
                let sub = J.runsText(card["subtitle"])
                let (artist, duration) = parseSubtitle(sub)
                let art = J.artworkURL(card["thumbnail"], videoId: vid)
                if !title.isEmpty, !vid.isEmpty {
                    topTrack = RemoteTrack(videoId: vid, title: title, artist: artist,
                                           album: "", duration: duration, artworkURL: art,
                                           isExplicit: false)
                }
                break
            }
        }
        let renderers = J.collectRenderers(json, named: "musicResponsiveListItemRenderer")
        var seenTracks = Set<String>()
        var seenBrowse = Set<String>()
        var tracks: [RemoteTrack] = []
        var items: [BrowseItem] = []
        for r in renderers {
            // Browse rows first: album rows carry a decoy play videoId.
            if let item = parseBrowseRow(r) {
                if seenBrowse.insert(item.browseId).inserted { items.append(item) }
                continue
            }
            if let parsed = parseTrack(r),
               parsed.isVideoIdValid,
               parsed.isVideo == includeVideos,
               seenTracks.insert(parsed.track.videoId).inserted {
                tracks.append(parsed.track)
            }
        }
        return SearchResults(topTrack: topTrack, tracks: tracks, items: items)
    }

    private struct ParsedTrack {
        let track: RemoteTrack
        var isVideo: Bool
        var isVideoIdValid: Bool { !track.videoId.isEmpty }
    }

    private static func parseTrack(_ r: [String: Any]) -> ParsedTrack? {
        let overlayVideoId: String? = {
            guard let overlay = J.dict(r["overlay"]),
                  let tiro = J.dict(overlay["musicItemThumbnailOverlayRenderer"]),
                  let content = J.dict(tiro["content"]),
                  let playBtn = J.dict(content["musicPlayButtonRenderer"]),
                  let playEp = J.dict(playBtn["playNavigationEndpoint"]),
                  let watch = J.dict(playEp["watchEndpoint"]) else { return nil }
            return J.str(watch["videoId"])
        }()
        let videoId = J.str(J.dict(r["playlistItemData"])?["videoId"]) ?? overlayVideoId ?? ""
        guard !videoId.isEmpty else { return nil }
        let columns = J.arr(r["flexColumns"])?.compactMap(J.dict) ?? []
        func columnText(_ i: Int) -> [String: Any]? {
            guard columns.indices.contains(i) else { return nil }
            return J.dict(columns[i]["musicResponsiveListItemFlexColumnRenderer"])?["text"] as? [String: Any]
        }
        let title = J.runsText(columnText(0))
        guard !title.isEmpty else { return nil }
        let subNode = columnText(1)
        let subtitle = J.runsText(subNode)
        let (artist, duration) = parseSubtitle(subtitle)
        // Duration can also sit in a fixed column (album-page rows).
        var dur = duration
        if dur == 0 {
            for fc in (J.arr(r["fixedColumns"])?.compactMap(J.dict) ?? []) {
                let t = J.runsText(J.dict(fc["musicResponsiveListItemFixedColumnRenderer"])?["text"])
                if let d = parseDuration(t) { dur = d; break }
            }
        }
        var isVideo = subtitle.split(separator: "•").first?
            .trimmingCharacters(in: .whitespaces).lowercased() == "video"
        if let size = J.lastThumbSize(r["thumbnail"]), size.h > 0 {
            let ratio = size.w / size.h
            if ratio < 0.85 || ratio > 1.15 { isVideo = true }
        }
        let art = J.artworkURL(r["thumbnail"], videoId: videoId)
        let explicit = J.subtreeMentions(r, "MUSIC_EXPLICIT_BADGE")
        let track = RemoteTrack(videoId: videoId, title: title, artist: artist, album: "",
                                duration: dur, artworkURL: art, isExplicit: explicit)
        return ParsedTrack(track: track, isVideo: isVideo)
    }

    /// A row is a browse row when it navigates to a browseId.
    private static func parseBrowseRow(_ r: [String: Any]) -> BrowseItem? {
        let nav = J.dict(r["navigationEndpoint"])
        let browse = J.dict(nav?["browseEndpoint"])
        guard let browseId = J.str(browse?["browseId"]) else { return nil }
        let columns = J.arr(r["flexColumns"])?.compactMap(J.dict) ?? []
        func columnText(_ i: Int) -> String {
            guard columns.indices.contains(i) else { return "" }
            let n = J.dict(columns[i]["musicResponsiveListItemFlexColumnRenderer"])?["text"]
            return J.runsText(n)
        }
        let title = columnText(0)
        guard !title.isEmpty else { return nil }
        let subtitle = columnText(1)
        if title.lowercased().contains("video") && subtitle.isEmpty { return nil }
        let pageType: String = {
            guard let browse,
                  let configs = J.dict(browse["browseEndpointContextSupportedConfigs"]),
                  let musicConfig = J.dict(configs["browseEndpointContextMusicConfig"]) else { return "" }
            return (J.str(musicConfig["pageType"]) ?? "").uppercased()
        }()
        let kind: BrowseItem.Kind
        if pageType.contains("ALBUM") { kind = .album }
        else if pageType.contains("ARTIST") { kind = .artist }
        else if pageType.contains("PLAYLIST") { kind = .playlist }
        else { kind = .other }
        let art = J.artworkURL(r["thumbnail"])
        return BrowseItem(browseId: browseId, title: title, subtitle: subtitle,
                          kind: kind, artworkURL: art)
    }

    // MARK: Subtitle parsing

    private static let typeWords: Set<String> =
        ["song", "video", "album", "single", "ep", "artist", "playlist", "podcast", "episode"]

    /// Splits a "Artist • Album • 3:45" subtitle into (artist, durationSeconds).
    static func parseSubtitle(_ subtitle: String) -> (artist: String, duration: TimeInterval) {
        let segments = subtitle.split(separator: "•").map { $0.trimmingCharacters(in: .whitespaces) }
        var artist = ""
        var duration: TimeInterval = 0
        let tally = try? NSRegularExpression(
            pattern: "[\\d.,]+\\s*[KMB]?\\s+(plays|views|likes|songs|tracks|subscribers|hours?|minutes?|seconds?)\\b.*",
            options: .caseInsensitive)
        for seg in segments {
            if parseDuration(seg).map({ duration = $0 }) != nil { continue }
            let low = seg.lowercased()
            if typeWords.contains(low) { continue }
            if let t = tally,
               t.firstMatch(in: seg, range: NSRange(seg.startIndex..., in: seg)) != nil { continue }
            if artist.isEmpty { artist = seg }
        }
        return (artist, duration)
    }

    static func parseDuration(_ s: String) -> TimeInterval? {
        let parts = s.trimmingCharacters(in: .whitespaces).split(separator: ":").compactMap { Int($0) }
        guard (2...3).contains(parts.count) else { return nil }
        if parts.count == 2 { return TimeInterval(parts[0] * 60 + parts[1]) }
        return TimeInterval(parts[0] * 3600 + parts[1] * 60 + parts[2])
    }
}

enum InnerTubeError: Error, LocalizedError {
    case badResponse
    case network(Error)

    var errorDescription: String? {
        switch self {
        case .badResponse: return "The music service answered in a way we couldn't read."
        case .network(let e): return e.localizedDescription
        }
    }
}
