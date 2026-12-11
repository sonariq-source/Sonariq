import Foundation
import WebKit
import UIKit
import os.log

/// A pair of proof-of-origin tokens for one resolve: the player-request
/// token is bound to the visitor session, the streaming token to the
/// video. Either may be attached only where the resolver decides it helps.
struct PoTokenPair {
    let playerRequestPoToken: String
    let streamingDataPoToken: String
}

/// Mints proof-of-origin tokens the same way the Android app does: a hidden,
/// network-blocked web page runs the BotGuard challenge, exchanges the
/// snapshot for an integrity token, creates the minter exactly once, and
/// mints bound tokens from it until the integrity token expires.
///
/// One page per visitor session. The session token is minted when the page
/// is created; each track's token is minted per resolve. An expired, dead,
/// or wrong-session page is recreated, and a mint failure on an old page
/// gets one retry on a fresh page. Every failure degrades to `nil` — the
/// resolver's no-token ladder — within an 8-second overall budget. This
/// type never crashes or hangs playback.
actor PoTokenMinter {
    static let shared = PoTokenMinter()

    private static let log = Logger(subsystem: "com.sonariq.app", category: "PoTokenMinter")
    private static let requestKey = "O43z0dpjhgX20SCx4KAo"
    private static let userAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    /// Public web-client key, the same value every public web client ships.
    private static let apiKey = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"

    private var page: PoTokenPage?
    private var pageSessionId: String?
    private var streamingPot: String?
    private var pageTask: Task<PoTokenPage, Error>?
    private var pageTaskSessionId: String?
    private var mintLockHeld = false
    private var mintLockWaiters: [CheckedContinuation<Void, Never>] = []

    private init() {}

    /// Tokens for one resolve, or nil when minting is unavailable for any
    /// reason (timeout, challenge refusal, dead page). Callers proceed
    /// without tokens on nil.
    func tokens(videoId: String, visitorData: String) async -> PoTokenPair? {
        await acquireMintLock()
        defer { releaseMintLock() }
        do {
            return try await withTimeout(seconds: 8, onTimeout: {
                await self.clearPage()
            }) {
                try await self.tokensInternal(videoId: videoId, visitorData: visitorData)
            }
        } catch {
            Self.log.error("token minting unavailable; proceeding without tokens")
            await clearPage()
            return nil
        }
    }

    private func acquireMintLock() async {
        if !mintLockHeld {
            mintLockHeld = true
            return
        }
        await withCheckedContinuation { continuation in
            mintLockWaiters.append(continuation)
        }
    }

    private func releaseMintLock() {
        if mintLockWaiters.isEmpty {
            mintLockHeld = false
        } else {
            mintLockWaiters.removeFirst().resume()
        }
    }

    private func tokensInternal(videoId: String, visitorData: String) async throws -> PoTokenPair {
        var recreated = false
        while true {
            let (page, isNewPage) = try await page(for: visitorData, forceRecreate: recreated)
            if isNewPage || streamingPot == nil {
                do {
                    streamingPot = try await page.generatePoToken(identifier: visitorData)
                } catch {
                    await clearPage()
                    if recreated { throw error }
                    recreated = true
                    continue
                }
            }
            guard let playerPot = streamingPot else { throw PoTokenError.unavailable }
            do {
                let streamingToken = try await page.generatePoToken(identifier: videoId)
                return PoTokenPair(playerRequestPoToken: playerPot,
                                   streamingDataPoToken: streamingToken)
            } catch {
                // A mint failure on a pre-existing page gets one retry on a
                // fresh page; a failure on a just-created page is final.
                await clearPage()
                if isNewPage || recreated { throw error }
                recreated = true
            }
        }
    }

    private func page(for sessionId: String, forceRecreate: Bool) async throws -> (PoTokenPage, Bool) {
        if !forceRecreate, let page, pageSessionId == sessionId,
           await page.isUsable {
            return (page, false)
        }
        if !forceRecreate, let pageTask, pageTaskSessionId == sessionId {
            let created = try await pageTask.value
            if pageSessionId == sessionId, page === created {
                return (created, streamingPot == nil)
            }
            return (created, true)
        }
        await clearPage()
        let task = Task { @MainActor in
            try await PoTokenPage.create(userAgent: Self.userAgent,
                                         requestKey: Self.requestKey,
                                         apiKey: Self.apiKey)
        }
        pageTask = task
        pageTaskSessionId = sessionId
        do {
            let created = try await task.value
            if Task.isCancelled {
                await created.close()
                throw CancellationError()
            }
            page = created
            pageSessionId = sessionId
            streamingPot = nil
            pageTask = nil
            pageTaskSessionId = nil
            return (created, true)
        } catch {
            pageTask = nil
            pageTaskSessionId = nil
            throw error
        }
    }

    private func clearPage() async {
        pageTask?.cancel()
        pageTask = nil
        pageTaskSessionId = nil
        if let page {
            await page.close()
        }
        page = nil
        pageSessionId = nil
        streamingPot = nil
    }

    private func withTimeout<T: Sendable>(
        seconds: Double,
        onTimeout: @escaping @Sendable () async -> Void,
        operation: @escaping @Sendable () async throws -> T
    ) async throws -> T {
        try await withThrowingTaskGroup(of: T.self) { group in
            group.addTask { try await operation() }
            group.addTask {
                try await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
                throw PoTokenError.timeout
            }
            do {
                guard let result = try await group.next() else {
                    throw PoTokenError.timeout
                }
                group.cancelAll()
                return result
            } catch {
                if let tokenError = error as? PoTokenError, tokenError == .timeout {
                    // Closing the page resumes any continuation the
                    // operation is parked on, so the group can finish.
                    await onTimeout()
                }
                group.cancelAll()
                throw error
            }
        }
    }
}

private enum PoTokenError: Error, Equatable {
    case unavailable
    case timeout
    case badResponse
    case javaScript(String)
}

// MARK: - Hidden BotGuard page

@MainActor
private final class PoTokenPage: NSObject, WKNavigationDelegate {
    private static let log = Logger(subsystem: "com.sonariq.app", category: "PoTokenPage")

    private let userAgent: String
    private let requestKey: String
    private let apiKey: String
    private var webView: WKWebView?
    private var readyContinuation: CheckedContinuation<Void, Error>?
    private var pending: [String: CheckedContinuation<String, Error>] = [:]
    private var expiration: Date?
    private var started = false
    private var allowedInitialNavigation = false
    private(set) var isDead = false
    private var closed = false

    var isExpired: Bool {
        guard let expiration else { return true }
        return Date() >= expiration
    }

    var isUsable: Bool { !closed && !isDead && !isExpired }

    private init(userAgent: String, requestKey: String, apiKey: String) {
        self.userAgent = userAgent
        self.requestKey = requestKey
        self.apiKey = apiKey
        super.init()
    }

    static func create(userAgent: String, requestKey: String, apiKey: String) async throws -> PoTokenPage {
        let page = PoTokenPage(userAgent: userAgent, requestKey: requestKey, apiKey: apiKey)
        try await page.load()
        return page
    }

    private func load() async throws {
        let configuration = WKWebViewConfiguration()
        configuration.websiteDataStore = .nonPersistent()
        let controller = WKUserContentController()
        controller.add(WeakScriptMessageHandler(delegate: self), name: "SonariqPoToken")
        configuration.userContentController = controller

        // Block every network load from inside the page. The challenge and
        // integrity exchanges happen natively below; the page itself only
        // runs the interpreter program it is handed.
        if let rules = try? await WKContentRuleListStore.default()
            .compileContentRuleList(
                forIdentifier: "SonariqPoTokenBlockAll",
                encodedContentRuleList: #"[{"trigger":{"url-filter":".*"},"action":{"type":"block"}}]"#) {
            controller.add(rules)
        }

        let webView = WKWebView(frame: CGRect(x: 0, y: 0, width: 1, height: 1),
                                configuration: configuration)
        webView.customUserAgent = userAgent
        webView.navigationDelegate = self
        webView.isHidden = true
        webView.alpha = 0.01
        webView.isUserInteractionEnabled = false
        self.webView = webView

        // Some web engines throttle timers in detached views; park the
        // 1x1 hidden view in the key window so the challenge can run.
        if let window = UIApplication.shared.connectedScenes
            .compactMap({ $0 as? UIWindowScene })
            .flatMap(\.windows)
            .first(where: \.isKeyWindow) {
            window.addSubview(webView)
        }

        try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
                readyContinuation = continuation
                webView.loadHTMLString(Self.html, baseURL: URL(string: "https://www.youtube.com"))
            }
        } onCancel: {
            Task { @MainActor in self.close() }
        }
    }

    func generatePoToken(identifier: String) async throws -> String {
        guard !closed, !isDead, let webView else { throw PoTokenError.unavailable }
        let requestId = UUID().uuidString
        let identifierBytes = Array(identifier.utf8).map(String.init).joined(separator: ",")
        return try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { continuation in
            pending[requestId] = continuation
            let script = """
            (function() {
              var requestId = '\(requestId)';
              try {
                obtainPoToken(new Uint8Array([\(identifierBytes)])).then(function(token) {
                  window.webkit.messageHandlers.SonariqPoToken.postMessage(
                    {type: 'token', id: requestId, value: Array.from(token)});
                }).catch(function(error) {
                  window.webkit.messageHandlers.SonariqPoToken.postMessage(
                    {type: 'tokenError', id: requestId, message: String(error)});
                });
              } catch (error) {
                window.webkit.messageHandlers.SonariqPoToken.postMessage(
                  {type: 'tokenError', id: requestId, message: String(error)});
              }
            })();
            """
            webView.evaluateJavaScript(script) { [weak self] _, error in
                guard let self, error != nil else { return }
                self.failPending(requestId, error: PoTokenError.javaScript("evaluate failed"))
            }
            }
        } onCancel: {
            Task { @MainActor in
                self.failPending(requestId, error: CancellationError())
            }
        }
    }

    func close() {
        guard !closed else { return }
        closed = true
        isDead = true
        if let readyContinuation {
            self.readyContinuation = nil
            readyContinuation.resume(throwing: PoTokenError.unavailable)
        }
        let pending = self.pending
        self.pending = [:]
        for continuation in pending.values {
            continuation.resume(throwing: PoTokenError.unavailable)
        }
        webView?.stopLoading()
        webView?.configuration.userContentController
            .removeScriptMessageHandler(forName: "SonariqPoToken")
        webView?.removeFromSuperview()
        webView = nil
    }

    // MARK: Navigation (initial document only)

    func webView(_ webView: WKWebView,
                 decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if !allowedInitialNavigation {
            allowedInitialNavigation = true
            decisionHandler(.allow)
        } else {
            decisionHandler(.cancel)
        }
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        guard !started else { return }
        started = true
        Task { await self.startChallenge() }
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        failInitialization(PoTokenError.unavailable)
    }

    func webView(_ webView: WKWebView,
                 didFailProvisionalNavigation navigation: WKNavigation!,
                 withError error: Error) {
        failInitialization(PoTokenError.unavailable)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        isDead = true
        failInitialization(PoTokenError.unavailable)
        let pending = self.pending
        self.pending = [:]
        for continuation in pending.values {
            continuation.resume(throwing: PoTokenError.unavailable)
        }
    }

    // MARK: Challenge flow

    private func startChallenge() async {
        do {
            let challengeBody = try await serviceRequest(
                path: "Create", body: "[ \"\(requestKey)\" ]")
            let challengeJSON = try Self.parseChallengeData(challengeBody)
            guard let webView else { throw PoTokenError.unavailable }
            let script = """
            try {
              var data = \(challengeJSON);
              runBotGuard(data).then(function(result) {
                window.webPoSignalOutput = result.webPoSignalOutput;
                window.webkit.messageHandlers.SonariqPoToken.postMessage(
                  {type: 'botguard', value: result.botguardResponse});
              }).catch(function(error) {
                window.webkit.messageHandlers.SonariqPoToken.postMessage(
                  {type: 'error', message: String(error)});
              });
            } catch (error) {
              window.webkit.messageHandlers.SonariqPoToken.postMessage(
                {type: 'error', message: String(error)});
            }
            """
            webView.evaluateJavaScript(script) { [weak self] _, error in
                if error != nil { self?.failInitialization(PoTokenError.javaScript("challenge evaluate failed")) }
            }
        } catch {
            failInitialization(error)
        }
    }

    private func handleBotguardResponse(_ botguardResponse: String) async {
        do {
            let body = try await serviceRequest(
                path: "GenerateIT",
                body: "[ \"\(requestKey)\", \"\(botguardResponse)\" ]")
            let (integrityBytes, ttlSeconds) = try Self.parseIntegrityTokenData(body)
            // Ten minutes of margin, mirroring Android; never already dead.
            expiration = Date().addingTimeInterval(max(30, ttlSeconds - 600))
            guard let webView else { throw PoTokenError.unavailable }
            let bytes = integrityBytes.map(String.init).joined(separator: ",")
            let script = """
            try {
              window.integrityToken = new Uint8Array([\(bytes)]);
              createPoTokenMinter(window.webPoSignalOutput, window.integrityToken)
                .then(function() {
                  window.webkit.messageHandlers.SonariqPoToken.postMessage({type: 'ready'});
                }).catch(function(error) {
                  window.webkit.messageHandlers.SonariqPoToken.postMessage(
                    {type: 'error', message: String(error)});
                });
            } catch (error) {
              window.webkit.messageHandlers.SonariqPoToken.postMessage(
                {type: 'error', message: String(error)});
            }
            """
            webView.evaluateJavaScript(script) { [weak self] _, error in
                if error != nil { self?.failInitialization(PoTokenError.javaScript("minter evaluate failed")) }
            }
        } catch {
            failInitialization(error)
        }
    }

    private func serviceRequest(path: String, body: String) async throws -> String {
        var request = URLRequest(url: URL(string: "https://www.youtube.com/api/jnn/v1/\(path)")!)
        request.httpMethod = "POST"
        request.httpBody = Data(body.utf8)
        request.timeoutInterval = 5
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.setValue("application/json+protobuf", forHTTPHeaderField: "Content-Type")
        request.setValue(apiKey, forHTTPHeaderField: "x-goog-api-key")
        request.setValue("grpc-web-javascript/0.1", forHTTPHeaderField: "x-user-agent")
        let (data, response) = try await URLSession.shared.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200,
              let text = String(data: data, encoding: .utf8), !text.isEmpty else {
            throw PoTokenError.badResponse
        }
        return text
    }

    private func failInitialization(_ error: Error) {
        isDead = true
        if let readyContinuation {
            self.readyContinuation = nil
            readyContinuation.resume(throwing: error)
        }
    }

    private func failPending(_ requestId: String, error: Error) {
        if let continuation = pending.removeValue(forKey: requestId) {
            continuation.resume(throwing: error)
        }
    }

    // MARK: Parsing (mirrors the Android protocol)

    private static func parseChallengeData(_ raw: String) throws -> String {
        guard let data = raw.data(using: .utf8),
              let root = try JSONSerialization.jsonObject(with: data) as? [Any] else {
            throw PoTokenError.badResponse
        }
        let challenge: [Any]
        if root.count > 1, let scrambled = root[1] as? String {
            let descrambled = try decodeYouTubeBase64(scrambled).map { $0 &+ 97 }
            guard let parsed = try JSONSerialization.jsonObject(with: Data(descrambled)) as? [Any] else {
                throw PoTokenError.badResponse
            }
            challenge = parsed
        } else if let first = root.first as? [Any] {
            challenge = first
        } else {
            throw PoTokenError.badResponse
        }
        guard challenge.count > 7,
              let messageId = challenge[0] as? String,
              let interpreterHash = challenge[3] as? String,
              let program = challenge[4] as? String,
              let globalName = challenge[5] as? String,
              let blob = challenge[7] as? String else {
            throw PoTokenError.badResponse
        }
        func firstString(_ value: Any) -> Any {
            if let array = value as? [Any],
               let found = array.first(where: { $0 is String }) {
                return found
            }
            return NSNull()
        }
        let object: [String: Any] = [
            "messageId": messageId,
            "interpreterJavascript": [
                "privateDoNotAccessOrElseSafeScriptWrappedValue": firstString(challenge[1]),
                "privateDoNotAccessOrElseTrustedResourceUrlWrappedValue": firstString(challenge[2]),
            ],
            "interpreterHash": interpreterHash,
            "program": program,
            "globalName": globalName,
            "clientExperimentsStateBlob": blob,
        ]
        let json = try JSONSerialization.data(withJSONObject: object)
        guard let text = String(data: json, encoding: .utf8) else {
            throw PoTokenError.badResponse
        }
        return text
    }

    private static func parseIntegrityTokenData(_ raw: String) throws -> ([UInt8], Double) {
        guard let data = raw.data(using: .utf8),
              let root = try JSONSerialization.jsonObject(with: data) as? [Any],
              root.count > 1,
              let token = root[0] as? String else {
            throw PoTokenError.badResponse
        }
        let ttl: Double
        if let number = root[1] as? NSNumber {
            ttl = number.doubleValue
        } else if let text = root[1] as? String, let value = Double(text) {
            ttl = value
        } else {
            throw PoTokenError.badResponse
        }
        return (try decodeYouTubeBase64(token), ttl)
    }

    private static func decodeYouTubeBase64(_ value: String) throws -> [UInt8] {
        var normalized = value
            .replacingOccurrences(of: "-", with: "+")
            .replacingOccurrences(of: "_", with: "/")
            .replacingOccurrences(of: ".", with: "=")
        while normalized.count % 4 != 0 { normalized.append("=") }
        guard let data = Data(base64Encoded: normalized) else {
            throw PoTokenError.badResponse
        }
        return Array(data)
    }

    private static func encodeToken(bytes: [Int]) throws -> String {
        guard (50...200).contains(bytes.count),
              bytes.allSatisfy({ (0...255).contains($0) }) else {
            throw PoTokenError.badResponse
        }
        return Data(bytes.map(UInt8.init)).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
    }

    // MARK: Page

    private static let html = """
    <!DOCTYPE html>
    <html lang="en"><head><title></title><script>
    var bgVmFunctions = null;
    var bgVm = null;
    var bgProgram = null;
    var poTokenMinter = null;

    function loadBotGuard(challengeData) {
      bgVm = window[challengeData.globalName];
      bgProgram = challengeData.program;
      bgVmFunctions = null;
      if (!bgVm) throw new Error('VM not found');
      if (!bgVm.a) throw new Error('Could not load program');
      var vmFunctionsCallback = function(asyncSnapshotFunction, shutdownFunction,
                                         passEventFunction, checkCameraFunction) {
        bgVmFunctions = {
          asyncSnapshotFunction: asyncSnapshotFunction,
          shutdownFunction: shutdownFunction,
          passEventFunction: passEventFunction,
          checkCameraFunction: checkCameraFunction
        };
      };
      try {
        bgVm.a(bgProgram, vmFunctionsCallback, true, undefined,
               function() {}, [[], []]);
      } catch (e) {
        throw new Error('Could not execute program: ' + e.message);
      }
      return new Promise(function(resolve, reject) {
        var attempts = 0;
        var checkInterval = setInterval(function() {
          if (bgVmFunctions && bgVmFunctions.asyncSnapshotFunction) {
            clearInterval(checkInterval);
            resolve({vmFunctions: bgVmFunctions, vm: bgVm, program: bgProgram});
          } else if (attempts >= 10000) {
            clearInterval(checkInterval);
            reject(new Error('Timeout waiting for snapshot function'));
          }
          attempts++;
        }, 1);
      });
    }

    function snapshot(botguard, args) {
      return new Promise(function(resolve, reject) {
        if (!botguard.vmFunctions || !botguard.vmFunctions.asyncSnapshotFunction) {
          reject(new Error('Async snapshot function not found'));
          return;
        }
        try {
          botguard.vmFunctions.asyncSnapshotFunction(
            function(response) { resolve(response); },
            [args.contentBinding, args.signedTimestamp,
             args.webPoSignalOutput, args.skipPrivacyBuffer]);
        } catch (e) {
          reject(new Error('Snapshot failed: ' + e.message));
        }
      });
    }

    function runBotGuard(challengeData) {
      var interpreterJavascript =
        challengeData.interpreterJavascript.privateDoNotAccessOrElseSafeScriptWrappedValue;
      if (!interpreterJavascript) throw new Error('No interpreter JavaScript');
      new Function(interpreterJavascript)();
      var webPoSignalOutput = [];
      return loadBotGuard({
        globalName: challengeData.globalName,
        program: challengeData.program
      }).then(function(botguard) {
        return snapshot(botguard, {webPoSignalOutput: webPoSignalOutput});
      }).then(function(botguardResponse) {
        return {webPoSignalOutput: webPoSignalOutput,
                botguardResponse: botguardResponse};
      });
    }

    async function createPoTokenMinter(webPoSignalOutput, integrityToken) {
      var getMinter = webPoSignalOutput && webPoSignalOutput[0];
      if (typeof getMinter !== 'function') throw new Error('Minter factory missing');
      var mintCallback = await getMinter(integrityToken);
      if (typeof mintCallback !== 'function') throw new Error('Minter callback missing');
      poTokenMinter = mintCallback;
    }

    async function obtainPoToken(identifier) {
      if (!poTokenMinter) throw new Error('Minter not initialized');
      var result = await poTokenMinter(identifier);
      if (!(result instanceof Uint8Array)) throw new Error('Token is not bytes');
      return result;
    }
    </script></head><body></body></html>
    """
}

extension PoTokenPage: WKScriptMessageHandler {
    func userContentController(_ userContentController: WKUserContentController,
                               didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any],
              let type = body["type"] as? String else { return }
        switch type {
        case "botguard":
            if let value = body["value"] as? String {
                Task { await self.handleBotguardResponse(value) }
            } else {
                failInitialization(PoTokenError.badResponse)
            }
        case "ready":
            if let readyContinuation {
                self.readyContinuation = nil
                readyContinuation.resume()
            }
        case "error":
            failInitialization(PoTokenError.javaScript("page error"))
        case "token":
            guard let id = body["id"] as? String,
                  let continuation = pending.removeValue(forKey: id) else { return }
            let rawBytes = body["value"] as? [Any] ?? []
            let bytes = rawBytes.compactMap { ($0 as? NSNumber)?.intValue }
            do {
                continuation.resume(returning: try Self.encodeToken(bytes: bytes))
            } catch {
                continuation.resume(throwing: error)
            }
        case "tokenError":
            if let id = body["id"] as? String {
                isDead = true
                failPending(id, error: PoTokenError.javaScript("mint failed"))
            }
        default:
            break
        }
    }
}

/// WKUserContentController retains its handler; this proxy keeps the page
/// from retaining itself through its own web view.
private final class WeakScriptMessageHandler: NSObject, WKScriptMessageHandler {
    weak var delegate: WKScriptMessageHandler?

    init(delegate: WKScriptMessageHandler) {
        self.delegate = delegate
    }

    func userContentController(_ userContentController: WKUserContentController,
                               didReceive message: WKScriptMessage) {
        delegate?.userContentController(userContentController, didReceive: message)
    }
}
