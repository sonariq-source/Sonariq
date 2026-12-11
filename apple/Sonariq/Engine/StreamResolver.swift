import Foundation
import JavaScriptCore
import os.log

/// A resolve that exhausted the ladder: the user-facing error plus a compact
/// per-identity diagnostic string ("IOS:LOGIN · VR:PROBE-403 · WR:CIPHER-JS")
/// so a screenshot of the error state identifies exactly where resolution
/// died on that network.
struct ResolveFailure: Error, LocalizedError {
    let underlying: StreamError
    let diagnostics: String
    var errorDescription: String? { underlying.errorDescription }
}

/// One ladder attempt's failure, carrying its diagnostic code.
private struct AttemptFailure: Error {
    let error: StreamError
    let code: String
    var answered = false
    var hardUnavailable = false
    var unavailableReason: String?
}

/// A verified playable stream: the URL plus the exact headers its bytes must
/// be fetched with (googlevideo compares them against the minting request).
struct ResolvedStream {
    let url: URL
    let headers: [String: String]
    let mimeType: String
    let bitrate: Int
    let loudnessDb: Double?
    /// Cache file extension for the container.
    let fileExtension: String
}

/// Turns a videoId into a URL the player can actually use: player request →
/// best AAC audio format → decipher when ciphered → probe bytes before
/// trusting it.
///
/// No single client identity is trustworthy on its own: the service
/// bot-walls identities by version and by network, answering
/// LOGIN_REQUIRED or handing out URLs that refuse real reads. So resolve
/// walks a ladder of client identities — native first, then the ones known
/// to stay answerable from hostile networks — and the first identity whose
/// URL survives the byte probe wins. A track is only treated as dead when
/// every identity that answered agreed it is unavailable; a bot-wall never
/// poisons the track.
actor StreamResolver {
    static let shared = StreamResolver()

    /// The public web-client key, embedded in the service's own public web
    /// app — not a secret, the same value every public client ships.
    private static let apiKey = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"

    // Identities mirror the Android app's working client catalog verbatim
    // (versions and user agents), since that app streams for the owner daily.
    private static let iosUA = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    private static let iosRecentUA = "com.google.ios.youtube/21.29.1 (iPhone16,2; U; CPU iOS 18_5 like Mac OS X;)"
    private static let androidUA =
        "com.google.android.youtube/21.26.364 (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002; Cronet/132.0.6834.79) gzip"
    private static let androidMusicUA =
        "com.google.android.apps.youtube.music/8.39.42 (Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip"
    private static let androidVrUA =
        "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
    private static let androidVrLegacyUA =
        "com.google.android.apps.youtube.vr.oculus/1.43.32 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/107.0.5284.2)"
    private static let tvEmbeddedUA =
        "Mozilla/5.0 (PlayStation; PlayStation 4/12.02) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"
    private static let tvUA =
        "Mozilla/5.0(SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 " +
        "(KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15"
    private static let webVersion = "2.20260708.00.00"

    private static let log = Logger(subsystem: "com.sonariq.app", category: "StreamResolver")

    /// One player-request identity. `context` is the client block sent
    /// verbatim (visitorData is injected per attempt); `numericId` is the
    /// X-YouTube-Client-Name header value the real client sends.
    private struct ClientIdentity {
        /// Short code used in diagnostics ("IOS", "VR", "WR", ...).
        let tag: String
        let name: String
        let numericId: String
        let version: String
        let userAgent: String
        let host: String
        let context: [String: Any]
        /// Embedded-player identities must name an embed page.
        var embedUrl: String? = nil
        /// Only some identities take a playbackContext; the rest answer
        /// plainer requests more reliably without one.
        var sendsPlaybackContext = false
        /// Web identities carry Origin/Referer on the player request.
        var webOrigin: String? = nil
        /// Web/TV identities receive proof-of-origin tokens; native
        /// identities are tried plain first, as on Android.
        var usesPoToken = false
    }

    /// The ladder, most-preferred first. Every identity here is known to
    /// offer AAC-in-MP4 audio formats; identities that only yield
    /// Opus/WebM are useless to this player and are not listed. Plain-URL
    /// identities come first; the ciphered web identity is the last resort
    /// because it additionally depends on the player-JS decipher path.
    private static let ladder: [ClientIdentity] = [
        ClientIdentity(
            tag: "IOS",
            name: "IOS", numericId: "5", version: "21.29.1",
            userAgent: iosRecentUA, host: "https://www.youtube.com",
            context: [
                "clientName": "IOS",
                "clientVersion": "21.29.1",
                "userAgent": iosRecentUA,
                "osName": "iOS",
                "osVersion": "18.5.22F76",
                "deviceMake": "Apple",
                "deviceModel": "iPhone16,2",
                "platform": "MOBILE",
                "hl": "en",
                "gl": "US",
            ],
            sendsPlaybackContext: true
        ),
        ClientIdentity(
            tag: "AND",
            name: "ANDROID", numericId: "3", version: "21.26.364",
            userAgent: androidUA, host: "https://www.youtube.com",
            context: [
                "clientName": "ANDROID",
                "clientVersion": "21.26.364",
                "userAgent": androidUA,
                "osName": "Android",
                "osVersion": "15",
                "androidSdkVersion": 35,
                "deviceMake": "Google",
                "deviceModel": "Pixel 9 Pro",
                "platform": "MOBILE",
                "hl": "en",
                "gl": "US",
            ]
        ),
        ClientIdentity(
            tag: "TV",
            name: "TVHTML5", numericId: "7", version: "7.20260707.07.00",
            userAgent: tvUA, host: "https://www.youtube.com",
            context: [
                "clientName": "TVHTML5",
                "clientVersion": "7.20260707.07.00",
                "userAgent": tvUA,
                "platform": "TV",
                "hl": "en",
                "gl": "US",
            ],
            sendsPlaybackContext: true,
            webOrigin: "https://www.youtube.com",
            usesPoToken: true
        ),
        ClientIdentity(
            tag: "VR",
            name: "ANDROID_VR", numericId: "28", version: "1.65.10",
            userAgent: androidVrUA, host: "https://www.youtube.com",
            context: [
                "clientName": "ANDROID_VR",
                "clientVersion": "1.65.10",
                "userAgent": androidVrUA,
                "osName": "Android",
                "osVersion": "12L",
                "androidSdkVersion": 32,
                "deviceMake": "Oculus",
                "deviceModel": "Quest 3",
                "platform": "MOBILE",
                "hl": "en",
                "gl": "US",
            ]
        ),
        ClientIdentity(
            tag: "WR",
            name: "WEB_REMIX", numericId: "67", version: InnerTube.webRemixVersion,
            userAgent: InnerTube.webRemixUA, host: "https://music.youtube.com",
            context: [
                "clientName": "WEB_REMIX",
                "clientVersion": InnerTube.webRemixVersion,
                "userAgent": InnerTube.webRemixUA,
                "platform": "DESKTOP",
                "hl": "en",
                "gl": "US",
            ],
            sendsPlaybackContext: true,
            webOrigin: "https://music.youtube.com",
            usesPoToken: true
        ),
        ClientIdentity(
            tag: "WEB",
            name: "WEB", numericId: "1", version: webVersion,
            userAgent: InnerTube.webRemixUA, host: "https://www.youtube.com",
            context: [
                "clientName": "WEB",
                "clientVersion": webVersion,
                "userAgent": InnerTube.webRemixUA,
                "platform": "DESKTOP",
                "hl": "en",
                "gl": "US",
            ],
            sendsPlaybackContext: true,
            webOrigin: "https://www.youtube.com",
            usesPoToken: true
        ),
        ClientIdentity(
            tag: "IOS1",
            name: "IOS", numericId: "5", version: "21.26.4",
            userAgent: iosUA, host: "https://www.youtube.com",
            context: [
                "clientName": "IOS",
                "clientVersion": "21.26.4",
                "userAgent": iosUA,
                "osName": "iOS",
                "osVersion": "18.3.2.22D82",
                "deviceMake": "Apple",
                "deviceModel": "iPhone16,2",
                "platform": "MOBILE",
                "hl": "en",
                "gl": "US",
            ],
            sendsPlaybackContext: true
        ),
        ClientIdentity(
            tag: "AM",
            name: "ANDROID_MUSIC", numericId: "21", version: "8.39.42",
            userAgent: androidMusicUA, host: "https://music.youtube.com",
            context: [
                "clientName": "ANDROID_MUSIC",
                "clientVersion": "8.39.42",
                "userAgent": androidMusicUA,
                "osName": "Android",
                "osVersion": "15",
                "androidSdkVersion": 35,
                "deviceMake": "Google",
                "deviceModel": "Pixel 9 Pro",
                "platform": "MOBILE",
                "hl": "en",
                "gl": "US",
            ]
        ),
        ClientIdentity(
            tag: "TVE",
            name: "TVHTML5_SIMPLY_EMBEDDED_PLAYER", numericId: "85", version: "2.0",
            userAgent: tvEmbeddedUA, host: "https://www.youtube.com",
            context: [
                "clientName": "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                "clientVersion": "2.0",
                "userAgent": tvEmbeddedUA,
                "platform": "TV",
                "hl": "en",
                "gl": "US",
            ],
            embedUrl: "https://www.youtube.com/",
            usesPoToken: true
        ),
        ClientIdentity(
            tag: "VR1",
            name: "ANDROID_VR", numericId: "28", version: "1.43.32",
            userAgent: androidVrLegacyUA, host: "https://www.youtube.com",
            context: [
                "clientName": "ANDROID_VR",
                "clientVersion": "1.43.32",
                "userAgent": androidVrLegacyUA,
                "osName": "Android",
                "osVersion": "12",
                "androidSdkVersion": 31,
                "deviceMake": "Oculus",
                "deviceModel": "Quest 3",
                "platform": "MOBILE",
                "hl": "en",
                "gl": "US",
            ]
        ),
    ]

    private let session: URLSession = {
        let c = URLSessionConfiguration.default
        c.timeoutIntervalForRequest = 7
        c.timeoutIntervalForResource = 14
        return URLSession(configuration: c)
    }()

    /// Bitrate ceiling in kbps; Int.max means no user limit.
    var maxKbps = Int.max

    private var cipherConfig: CipherConfig?
    private var cipherConfigTask: Task<CipherConfig?, Never>?
    /// The current player hash is global, not per-video; cached briefly so a
    /// player rotation is picked up without rediscovery on every track.
    private var cachedPlayerHash: (hash: String, at: Date)?
    private var baseJsCache: [String: String] = [:]
    /// videoIds every identity agreed are unavailable, briefly (2 min TTL).
    /// Bot-wall and network failures never land here.
    private var deadUntil: [String: Date] = [:]

    // MARK: - Resolve

    func resolve(videoId: String) async throws -> ResolvedStream {
        if let until = deadUntil[videoId], until > Date() {
            throw ResolveFailure(
                underlying: .unplayable("This track isn't available right now."),
                diagnostics: "CACHED-DEAD")
        }

        // One overall budget: token minting runs beside the native
        // identities, each identity gets about seven seconds, and a
        // fresh-session retry only happens inside the same budget.
        let deadline = Date().addingTimeInterval(28)
        let sts = await signatureTimestamp(for: videoId)
        var visitor = await InnerTube.shared.ensureVisitorData()
        var potTask = makePoTokenTask(videoId: videoId, visitorData: visitor)

        let first = await resolvePass(videoId: videoId, sts: sts,
                                      deadline: deadline, potTask: potTask)
        switch first {
        case .success(let stream):
            return stream
        case .failure(let failure):
            if failure.isHardUnavailable {
                deadUntil[videoId] = Date().addingTimeInterval(120)
                throw ResolveFailure(underlying: failure.error,
                                     diagnostics: failure.diagnostics)
            }
            // One fresh-session retry: a burned visitor session can wall
            // every identity at once. Hard-unavailable tracks skip it —
            // a new session cannot resurrect a removed/private track.
            guard Date().addingTimeInterval(2) < deadline else {
                throw ResolveFailure(underlying: failure.error,
                                     diagnostics: failure.diagnostics)
            }
            Self.log.info("fresh-session retry for \(videoId, privacy: .public)")
            visitor = await InnerTube.shared.refreshVisitorData()
            potTask = makePoTokenTask(videoId: videoId, visitorData: visitor)
            let second = await resolvePass(videoId: videoId, sts: sts,
                                           deadline: deadline, potTask: potTask)
            switch second {
            case .success(let stream):
                return stream
            case .failure(let retryFailure):
                let diagnostics = failure.diagnostics + " · SESSION-RETRY · " + retryFailure.diagnostics
                Self.log.error("resolve failed \(videoId, privacy: .public) [\(diagnostics, privacy: .public)]")
                if retryFailure.isHardUnavailable {
                    deadUntil[videoId] = Date().addingTimeInterval(120)
                }
                throw ResolveFailure(underlying: retryFailure.error,
                                     diagnostics: diagnostics)
            }
        }
    }

    private struct PassFailure {
        let error: StreamError
        let diagnostics: String
        let answered: Int
        let hardUnavailable: Int
        var isHardUnavailable: Bool { answered > 0 && hardUnavailable == answered }
    }

    private enum PassResult {
        case success(ResolvedStream)
        case failure(PassFailure)
    }

    private func makePoTokenTask(videoId: String,
                                 visitorData: String?) -> Task<PoTokenPair?, Never>? {
        guard let visitorData, !visitorData.isEmpty else { return nil }
        return Task {
            await PoTokenMinter.shared.tokens(videoId: videoId, visitorData: visitorData)
        }
    }

    /// The persisted last-working identity goes first; the rest keep the
    /// catalog order. A network that answers one identity usually keeps
    /// answering it, so repeat plays stop paying for dead identities.
    private func orderedLadder() -> [ClientIdentity] {
        guard let tag = UserDefaults.standard.string(forKey: Self.lastWorkingKey),
              let index = Self.ladder.firstIndex(where: { $0.tag == tag }),
              index > 0 else { return Self.ladder }
        var ordered = Self.ladder
        let winner = ordered.remove(at: index)
        ordered.insert(winner, at: 0)
        return ordered
    }

    private static let lastWorkingKey = "sonariq.stream.lastWorkingClientTag"

    private func resolvePass(videoId: String, sts: Int?, deadline: Date,
                             potTask: Task<PoTokenPair?, Never>?) async -> PassResult {
        var lastError: StreamError = .badResponse
        var codes: [String] = []
        var answered = 0
        var hardUnavailable = 0
        var unavailableReason: String?
        var potPair: PoTokenPair?
        var potResolved = false

        for identity in orderedLadder() {
            let remaining = deadline.timeIntervalSinceNow
            guard remaining > 0.5 else {
                codes.append("\(identity.tag):SKIP-TIME")
                continue
            }

            // Tokens mint beside the native identities; only web/TV
            // attempts wait for the pair, and only inside the budget.
            var attemptPot: PoTokenPair?
            if identity.usesPoToken {
                if !potResolved {
                    potPair = await potTask?.value
                    potResolved = true
                    codes.append(potPair == nil ? "POT-FAIL" : "POT-OK")
                }
                attemptPot = potPair
            }
            guard deadline.timeIntervalSinceNow > 0.5 else {
                codes.append("\(identity.tag):SKIP-TIME")
                continue
            }

            do {
                let stream = try await withClientTimeout(
                    seconds: min(7, max(1, deadline.timeIntervalSinceNow))
                ) {
                    try await self.attemptIdentity(identity, videoId: videoId,
                                                   sts: sts, potPair: attemptPot)
                }
                deadUntil[videoId] = nil
                UserDefaults.standard.set(identity.tag, forKey: Self.lastWorkingKey)
                codes.append("\(identity.tag):OK")
                Self.log.info("resolved \(videoId, privacy: .public) via \(identity.tag, privacy: .public) [\(codes.joined(separator: " · "), privacy: .public)]")
                return .success(stream)
            } catch let failure as AttemptFailure {
                lastError = failure.error
                codes.append(failure.code == "TIMEOUT" ? "\(identity.tag):TIMEOUT" : failure.code)
                if failure.answered {
                    answered += 1
                    if failure.hardUnavailable {
                        hardUnavailable += 1
                        unavailableReason = failure.unavailableReason
                    }
                }
            } catch {
                lastError = .unreachable
                codes.append("\(identity.tag):NET")
            }
        }

        if !potResolved {
            // The pass ended before any web identity ran (budget); report
            // the token outcome if it is already known, without waiting.
            codes.append("POT-SKIP")
        }
        let diagnostics = codes.joined(separator: " · ")
        Self.log.error("resolve pass failed \(videoId, privacy: .public) [\(diagnostics, privacy: .public)]")
        if answered > 0, hardUnavailable == answered, let unavailableReason {
            lastError = .unplayable(unavailableReason)
        }
        return .failure(PassFailure(error: lastError, diagnostics: diagnostics,
                                    answered: answered,
                                    hardUnavailable: hardUnavailable))
    }

    private func attemptIdentity(_ identity: ClientIdentity, videoId: String,
                                 sts: Int?, potPair: PoTokenPair?) async throws -> ResolvedStream {
        let formats: [Format]
        do {
            formats = try await playerFormats(videoId: videoId, sts: sts,
                                              identity: identity,
                                              poToken: potPair?.playerRequestPoToken)
        } catch let error as StreamError {
            var failure = AttemptFailure(error: error,
                                         code: "\(identity.tag):\(Self.code(for: error))")
            if case .unplayable(let reason) = error {
                failure.answered = true
                failure.hardUnavailable = Self.isHardUnavailable(reason)
                failure.unavailableReason = reason
            }
            throw failure
        } catch let error as URLError where error.code == .timedOut {
            throw AttemptFailure(error: .unreachable, code: "\(identity.tag):TIMEOUT")
        } catch {
            throw AttemptFailure(error: .unreachable, code: "\(identity.tag):NET")
        }

        // iOS must have AAC-in-MP4: AVAudioEngine cannot read Opus/WebM,
        // so an identity offering only those has failed this attempt.
        let mp4 = formats.filter { $0.mime.contains("audio/mp4") }
        guard !mp4.isEmpty else {
            Self.log.error("\(identity.tag, privacy: .public): OK but no AAC among \(formats.count) formats")
            throw AttemptFailure(error: .unplayable("No playable audio found."),
                                 code: formats.isEmpty ? "\(identity.tag):NOFMT" : "\(identity.tag):NOAAC(\(formats.count))",
                                 answered: true)
        }
        let sorted = mp4.sorted { $0.bitrate < $1.bitrate }
        let best = sorted.last(where: { $0.bitrate / 1000 <= maxKbps }) ?? sorted.first!
        var picks = [best]
        if let lowest = sorted.first, lowest.bitrate != best.bitrate {
            picks.append(lowest)
        }
        var lastFailure: AttemptFailure?
        for pick in picks {
            do {
                return try await finalize(format: pick, videoId: videoId,
                                          tag: identity.tag,
                                          streamingPoToken: potPair?.streamingDataPoToken)
            } catch let failure as AttemptFailure {
                var f = failure
                f.answered = true
                lastFailure = f
            } catch let error as StreamError {
                lastFailure = AttemptFailure(
                    error: error, code: "\(identity.tag):\(Self.code(for: error))",
                    answered: true)
            }
        }
        throw lastFailure ?? AttemptFailure(error: .badResponse,
                                            code: "\(identity.tag):NOFMT",
                                            answered: true)
    }

    private func withClientTimeout<T>(seconds: Double,
                                      operation: @escaping () async throws -> T) async throws -> T {
        try await withThrowingTaskGroup(of: T.self) { group in
            group.addTask { try await operation() }
            group.addTask {
                try await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
                throw AttemptFailure(error: .unreachable, code: "TIMEOUT")
            }
            do {
                guard let result = try await group.next() else {
                    throw AttemptFailure(error: .unreachable, code: "TIMEOUT")
                }
                group.cancelAll()
                return result
            } catch let failure as AttemptFailure where failure.code == "TIMEOUT" {
                group.cancelAll()
                throw failure
            }
        }
    }

    /// Compact diagnostic code for a stream error.
    private static func code(for error: StreamError) -> String {
        switch error {
        case .badResponse: return "BADRESP"
        case .loginRequired: return "LOGIN"
        case .unplayable: return "UNPLAY"
        case .decipherFailed: return "CIPHER"
        case .refused: return "REFUSED"
        case .unreachable: return "NET"
        }
    }

    /// Reasons that mean the track itself is gone (removed, private,
    /// region-locked), as opposed to this session being distrusted.
    private static func isHardUnavailable(_ reason: String) -> Bool {
        let r = reason.lowercased()
        return r.contains("unavailable") || r.contains("private")
            || r.contains("removed") || r.contains("not available")
            || r.contains("copyright") || r.contains("terminated")
    }

    // MARK: - Player request

    private struct Format {
        let mime: String
        let bitrate: Int
        let url: String?
        let cipher: String?
        let loudnessDb: Double?
    }

    private func playerFormats(videoId: String, sts: Int?,
                               identity: ClientIdentity,
                               poToken: String? = nil) async throws -> [Format] {
        let url = URL(string: "\(identity.host)/youtubei/v1/player?key=\(Self.apiKey)&prettyPrint=false")!
        var client = identity.context
        let visitor = await InnerTube.shared.ensureVisitorData()
        if let visitor { client["visitorData"] = visitor }
        var context: [String: Any] = [
            "client": client,
            "user": ["lockedSafetyMode": false],
            "request": ["useSsl": true],
        ]
        if let embedUrl = identity.embedUrl {
            context["thirdParty"] = ["embedUrl": embedUrl]
        }
        var body: [String: Any] = [
            "context": context,
            "videoId": videoId,
            "contentCheckOk": true,
            "racyCheckOk": true,
        ]
        if identity.usesPoToken, let poToken {
            body["serviceIntegrityDimensions"] = ["poToken": poToken]
        }
        if identity.sendsPlaybackContext {
            var playback: [String: Any] = ["html5Preference": "HTML5_PREF_WANTS"]
            if let sts { playback["signatureTimestamp"] = sts }
            body["playbackContext"] = ["contentPlaybackContext": playback]
        }
        var req = URLRequest(url: url)
        req.timeoutInterval = 7
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(identity.userAgent, forHTTPHeaderField: "User-Agent")
        req.setValue(identity.numericId, forHTTPHeaderField: "X-YouTube-Client-Name")
        req.setValue(identity.version, forHTTPHeaderField: "X-YouTube-Client-Version")
        if let visitor {
            req.setValue(visitor, forHTTPHeaderField: "X-Goog-Visitor-Id")
        }
        if let origin = identity.webOrigin {
            req.setValue(origin, forHTTPHeaderField: "Origin")
            req.setValue(origin, forHTTPHeaderField: "X-Origin")
            req.setValue(origin + "/", forHTTPHeaderField: "Referer")
        }
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, _) = try await session.data(for: req)
        guard let json = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw StreamError.badResponse
        }
        let status = J.dict(json["playabilityStatus"])
        let state = J.str(status?["status"]) ?? ""
        let reason = J.str(status?["reason"]) ?? ""
        Self.log.info("\(identity.tag, privacy: .public): playability=\(state, privacy: .public) reason=\(reason, privacy: .public)")
        if state == "LOGIN_REQUIRED" {
            throw StreamError.loginRequired(J.str(status?["reason"]))
        }
        if state != "OK" {
            throw StreamError.unplayable(J.str(status?["reason"]) ?? "This track can't be played.")
        }
        let formats = J.arr(J.dict(json["streamingData"])?["adaptiveFormats"]) ?? []
        let parsed: [Format] = formats.compactMap { f -> Format? in
            guard let d = J.dict(f),
                  let mime = J.str(d["mimeType"]),
                  let bitrate = J.int(d["bitrate"]) else { return nil }
            return Format(mime: mime, bitrate: bitrate,
                          url: J.str(d["url"]),
                          cipher: J.str(d["signatureCipher"]) ?? J.str(d["signature_cipher"]) ?? J.str(d["cipher"]),
                          loudnessDb: J.dbl(d["loudnessDb"]))
        }
        let plain = parsed.filter { $0.url != nil }.count
        let ciphered = parsed.filter { $0.url == nil && $0.cipher != nil }.count
        Self.log.info("\(identity.tag, privacy: .public): \(parsed.count) formats, \(plain) plain, \(ciphered) ciphered")
        return parsed
    }

    // MARK: - Finalize: decipher, n-transform, probe

    private func finalize(format: Format, videoId: String, tag: String,
                          streamingPoToken: String? = nil) async throws -> ResolvedStream {
        var urlString: String
        if let u = format.url {
            urlString = u
        } else if let c = format.cipher {
            urlString = try await decipher(cipher: c, videoId: videoId, tag: tag)
        } else {
            throw AttemptFailure(error: .badResponse, code: "\(tag):NOFMT")
        }
        urlString = await descrambleN(in: urlString, videoId: videoId)
        if let streamingPoToken {
            urlString = Self.appendingPoToken(streamingPoToken, to: urlString)
        }
        guard let components = URLComponents(string: urlString),
              let url = components.url else {
            throw AttemptFailure(error: .badResponse, code: "\(tag):BADURL")
        }
        let headers = Self.mediaHeaders(for: url)
        try await probe(url: url, headers: headers, tag: tag)
        return ResolvedStream(url: url, headers: headers, mimeType: format.mime,
                              bitrate: format.bitrate, loudnessDb: format.loudnessDb,
                              fileExtension: "m4a")
    }

    /// Attaches the streaming token as `pot=`, replacing any token the
    /// minted URL already carries. String surgery, not URLComponents, so
    /// the signed query parameters are never re-encoded.
    private static func appendingPoToken(_ token: String, to urlString: String) -> String {
        if let range = urlString.range(of: "([?&])pot=[^&]*", options: .regularExpression) {
            let separator = String(urlString[range].prefix(1))
            return urlString.replacingCharacters(in: range, with: "\(separator)pot=\(token)")
        }
        return urlString + (urlString.contains("?") ? "&" : "?") + "pot=" + token
    }

    // MARK: - Cipher

    private struct CipherConfig: Decodable {
        struct Entry: Decodable {
            let sig: String?
            let nClass: String?
            let sts: Int?
            let aliases: [String]?
        }
        let players: [String: Entry]
    }

    private func cipherConfigValue(forceRefresh: Bool = false) async -> CipherConfig? {
        if !forceRefresh, let c = cipherConfig { return c }
        if let t = cipherConfigTask { return await t.value }
        let task = Task<CipherConfig?, Never> { [session] in
            do {
                let url = URL(string: "https://raw.githubusercontent.com/ZemerTeam/zemer-cipher/master/library/src/main/assets/player_configs.json")!
                let (data, _) = try await session.data(from: url)
                return try JSONDecoder().decode(CipherConfig.self, from: data)
            } catch { return nil }
        }
        cipherConfigTask = task
        let c = await task.value
        cipherConfigTask = nil
        if let c { cipherConfig = c }
        return c ?? cipherConfig
    }

    private func cipherEntry(for hash: String, in config: CipherConfig) -> CipherConfig.Entry? {
        config.players[hash]
            ?? config.players.values.first(where: { $0.aliases?.contains(hash) == true })
    }

    /// The current base.js player hash. The watch page is the classic
    /// source but bot-walled networks get an interstitial without any
    /// player reference, so try the embed page and the iframe API too —
    /// both name the player and are walled far less often.
    private func playerHash(for videoId: String) async -> String? {
        if let cached = cachedPlayerHash,
           Date().timeIntervalSince(cached.at) < 6 * 3600 {
            return cached.hash
        }
        let sources: [(String, String)] = [
            ("embed", "https://www.youtube.com/embed/\(videoId)"),
            ("iframe_api", "https://www.youtube.com/iframe_api"),
            ("watch", "https://www.youtube.com/watch?v=\(videoId)"),
        ]
        for (label, urlString) in sources {
            do {
                var req = URLRequest(url: URL(string: urlString)!)
                req.setValue(InnerTube.webRemixUA, forHTTPHeaderField: "User-Agent")
                req.setValue("en-US,en;q=0.9", forHTTPHeaderField: "Accept-Language")
                let (data, _) = try await session.data(for: req)
                let html = String(data: data, encoding: .utf8) ?? ""
                // Tolerate JSON-escaped slashes (\/s\/player\/...).
                if let r = html.range(of: "\\\\?/s\\\\?/player\\\\?/([\\w\\-\\.]+)\\\\?/",
                                      options: .regularExpression) {
                    let raw = String(html[r])
                    let hash = raw
                        .replacingOccurrences(of: "\\/", with: "/")
                        .replacingOccurrences(of: "/s/player/", with: "")
                        .replacingOccurrences(of: "/", with: "")
                    if !hash.isEmpty {
                        Self.log.info("player hash \(hash, privacy: .public) via \(label, privacy: .public)")
                        cachedPlayerHash = (hash, Date())
                        return hash
                    }
                }
                Self.log.error("player hash: no match via \(label, privacy: .public) (\(data.count) bytes)")
            } catch {
                Self.log.error("player hash: \(label, privacy: .public) fetch failed")
            }
        }
        return nil
    }

    private func baseJs(for hash: String) async -> String? {
        if let js = baseJsCache[hash] { return js }
        do {
            let url = URL(string: "https://www.youtube.com/s/player/\(hash)/player_ias.vflset/en_US/base.js")!
            let (data, _) = try await session.data(from: url)
            guard let js = String(data: data, encoding: .utf8), !js.isEmpty else { return nil }
            baseJsCache[hash] = js
            return js
        } catch { return nil }
    }

    private func signatureTimestamp(for videoId: String) async -> Int? {
        guard let hash = await playerHash(for: videoId),
              let config = await cipherConfigValue(),
              let entry = cipherEntry(for: hash, in: config) else { return nil }
        return entry.sts
    }

    /// Deciphers a signatureCipher query string into a playable URL.
    private func decipher(cipher: String, videoId: String, tag: String) async throws -> String {
        var comps = URLComponents()
        comps.query = cipher
        let items = comps.queryItems ?? []
        guard let s = items.first(where: { $0.name == "s" })?.value,
              let base = items.first(where: { $0.name == "url" })?.value else {
            throw AttemptFailure(error: .badResponse, code: "\(tag):CIPHER-SHAPE")
        }
        let sp = items.first(where: { $0.name == "sp" })?.value ?? "sig"
        let sig = try await descrambleSignature(s, videoId: videoId, tag: tag)
        var urlComps = URLComponents(string: base) ?? URLComponents()
        var qi = urlComps.queryItems ?? []
        qi.append(URLQueryItem(name: sp, value: sig))
        urlComps.queryItems = qi
        guard let out = urlComps.url?.absoluteString else {
            throw AttemptFailure(error: .badResponse, code: "\(tag):CIPHER-URL")
        }
        return out
    }

    /// Runs the descramble function on `s` inside JavaScriptCore. Each
    /// failure stage gets its own diagnostic code: no hash discovered, no
    /// config fetched, player missing from config, template unparsable,
    /// or the JS itself refusing.
    private func descrambleSignature(_ s: String, videoId: String, tag: String) async throws -> String {
        func fail(_ stage: String) -> AttemptFailure {
            Self.log.error("\(tag, privacy: .public): decipher failed at \(stage, privacy: .public)")
            return AttemptFailure(error: .decipherFailed, code: "\(tag):CIPHER-\(stage)")
        }
        guard let hash = await playerHash(for: videoId) else { throw fail("NOHASH") }
        guard let js = await baseJs(for: hash) else { throw fail("NOJS") }
        guard var config = await cipherConfigValue() else { throw fail("NOCONFIG") }
        var entry = cipherEntry(for: hash, in: config)
        if entry == nil {
            // The player may have rotated ahead of our cached config.
            if let fresh = await cipherConfigValue(forceRefresh: true) {
                config = fresh
                entry = cipherEntry(for: hash, in: config)
            }
        }
        guard let entry, let template = entry.sig else { throw fail("NOENTRY") }
        // Template looks like "Tl(48,5831,INPUT)"; function names may
        // contain "$" (the config ships names like "$9" and "b$").
        guard let open = template.firstIndex(of: "("), template.hasSuffix(",INPUT)") else {
            throw fail("TEMPLATE")
        }
        let name = String(template[..<open])
        let argsStart = template.index(after: open)
        let argsEnd = template.index(template.endIndex, offsetBy: -7) // strip ",INPUT)"
        guard argsEnd >= argsStart,
              name.range(of: "^[\\w$]+$", options: .regularExpression) != nil else {
            throw fail("TEMPLATE")
        }
        let args = String(template[argsStart..<argsEnd])
        guard args.range(of: "^[0-9,]+$", options: .regularExpression) != nil else {
            throw fail("TEMPLATE")
        }
        do {
            let out = try await runJs(baseJs: js, call: "\(name)(\(args),__input)", input: s)
            Self.log.info("\(tag, privacy: .public): decipher ok via \(name, privacy: .public) (player \(hash, privacy: .public))")
            return out
        } catch {
            throw fail("JS")
        }
    }

    /// Best-effort `n`-param transform. Skipping it doesn't break playback —
    /// it throttles the download — so failure here is non-fatal.
    private func descrambleN(in urlString: String, videoId: String) async -> String {
        guard var comps = URLComponents(string: urlString),
              var items = comps.queryItems,
              let nIdx = items.firstIndex(where: { $0.name == "n" }),
              let n = items[nIdx].value,
              let hash = await playerHash(for: videoId),
              let js = await baseJs(for: hash),
              let config = await cipherConfigValue(),
              let entry = cipherEntry(for: hash, in: config),
              let nClass = entry.nClass else { return urlString }
        // nClass names the object holding the transform; try it as a function first.
        for candidate in ["\(nClass)('__input')", "\(nClass).n('__input')"] {
            // __input is bound by runJs; the call shapes above pass the
            // literal token name, so substitute the bound variable.
            let call = candidate.replacingOccurrences(of: "'__input'", with: "__input")
            if let out = try? await runJs(baseJs: js, call: call, input: n), !out.isEmpty, out != n {
                items[nIdx].value = out
                comps.queryItems = items
                return comps.url?.absoluteString ?? urlString
            }
        }
        return urlString
    }

    private func runJs(baseJs: String, call: String, input: String) async throws -> String {
        try await withCheckedThrowingContinuation { cont in
            DispatchQueue.global(qos: .userInitiated).async {
                guard let ctx = JSContext() else {
                    cont.resume(throwing: StreamError.decipherFailed)
                    return
                }
                ctx.evaluateScript(baseJs)
                let escaped = input
                    .replacingOccurrences(of: "\\", with: "\\\\")
                    .replacingOccurrences(of: "'", with: "\\'")
                ctx.evaluateScript("var __input='\(escaped)';")
                let result = ctx.evaluateScript("var __out=\(call); __out;")
                if let s = result?.toString(), !s.isEmpty, s != "undefined" {
                    cont.resume(returning: s)
                } else {
                    cont.resume(throwing: StreamError.decipherFailed)
                }
            }
        }
    }

    // MARK: - Probe

    /// Never trust a URL until bytes come back. Probes a real-sized range —
    /// googlevideo serves small ranges to a distrusted session and 403s the
    /// ranges playback actually uses.
    private func probe(url: URL, headers: [String: String], tag: String) async throws {
        let comps = URLComponents(url: url, resolvingAgainstBaseURL: false)
        let length = comps?.queryItems?.first(where: { $0.name == "clen" })?.value.flatMap(Int.init)
        let chunk = Self.rangeBytes(for: url)
        let start: Int
        if let length, length > 1_048_576 + 16_384 {
            start = 1_048_576 // past 1 MiB: some clients authorize only the first MiB
        } else {
            start = 0
        }
        let end: Int
        if let length { end = min(start + chunk, length) - 1 } else { end = start + chunk - 1 }
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        req.setValue("bytes=\(start)-\(end)", forHTTPHeaderField: "Range")
        for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 6
        config.timeoutIntervalForResource = 6
        do {
            let (data, response) = try await URLSession(configuration: config).data(for: req)
            let code = (response as? HTTPURLResponse)?.statusCode ?? 0
            let type = (response as? HTTPURLResponse)?.value(forHTTPHeaderField: "Content-Type") ?? ""
            Self.log.info("\(tag, privacy: .public): probe HTTP \(code) type=\(type, privacy: .public) bytes=\(data.count)")
            if [403, 404, 410].contains(code) {
                throw AttemptFailure(error: .refused, code: "\(tag):PROBE-\(code)")
            }
            guard (200...299).contains(code) || code == 206 else {
                throw AttemptFailure(error: .unreachable, code: "\(tag):PROBE-\(code)")
            }
            guard type.hasPrefix("audio/") else {
                throw AttemptFailure(error: .refused, code: "\(tag):PROBE-TYPE")
            }
            guard data.count >= 16_384 else {
                throw AttemptFailure(error: .unreachable, code: "\(tag):PROBE-SHORT")
            }
        } catch let e as AttemptFailure {
            throw e
        } catch {
            throw AttemptFailure(error: .unreachable, code: "\(tag):PROBE-NET")
        }
    }

    // MARK: - Media headers

    /// Headers the byte fetch must carry, matching the client baked into the
    /// URL's `c`/`cver` params. Native clients send User-Agent only.
    static func mediaHeaders(for url: URL) -> [String: String] {
        let comps = URLComponents(url: url, resolvingAgainstBaseURL: false)
        let name = comps?.queryItems?.first(where: { $0.name == "c" })?.value?.uppercased() ?? "IOS"
        let version = comps?.queryItems?.first(where: { $0.name == "cver" })?.value
        var headers: [String: String] = [:]
        if name.hasPrefix("WEB_REMIX") {
            headers["User-Agent"] = InnerTube.webRemixUA
            headers["Origin"] = "https://music.youtube.com"
            headers["Referer"] = "https://music.youtube.com/"
        } else if name.hasPrefix("WEB") || name == "MWEB" {
            headers["User-Agent"] = InnerTube.webRemixUA
            headers["Origin"] = "https://www.youtube.com"
            headers["Referer"] = "https://www.youtube.com/"
        } else if name == "ANDROID_MUSIC" {
            headers["User-Agent"] = androidMusicUA
        } else if name == "ANDROID_VR" {
            headers["User-Agent"] = version == "1.43.32" ? androidVrLegacyUA : androidVrUA
        } else if name == "TVHTML5" {
            headers["User-Agent"] = tvUA
            headers["Origin"] = "https://www.youtube.com"
            headers["Referer"] = "https://www.youtube.com/"
        } else if name.hasPrefix("TVHTML5") {
            headers["User-Agent"] = tvEmbeddedUA
        } else if name.hasPrefix("ANDROID") {
            headers["User-Agent"] = androidUA
        } else if name.hasPrefix("IOS") {
            headers["User-Agent"] = version == "21.29.1" ? iosRecentUA : iosUA
        } else {
            headers["User-Agent"] = iosUA
        }
        return headers
    }

    private static func rangeBytes(for url: URL) -> Int {
        let comps = URLComponents(url: url, resolvingAgainstBaseURL: false)
        let name = comps?.queryItems?.first(where: { $0.name == "c" })?.value?.uppercased() ?? ""
        if name == "ANDROID_VR" || name.hasPrefix("TVHTML5_SIMPLY") { return 512 * 1024 }
        return 1024 * 1024
    }
}

enum StreamError: Error, LocalizedError {
    case badResponse
    case loginRequired(String?)
    case unplayable(String)
    case decipherFailed
    case refused
    case unreachable

    var errorDescription: String? {
        switch self {
        case .badResponse: return "The music service answered in a way we couldn't read."
        case .loginRequired(let r): return r ?? "Sign in to confirm you're not a bot."
        case .unplayable(let r): return r
        case .decipherFailed: return "Couldn't unlock this track's stream."
        case .refused: return "The music service refused this track."
        case .unreachable: return "Couldn't reach the music service. Check your connection."
        }
    }
}
