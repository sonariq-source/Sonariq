import SwiftUI
import LocalAuthentication

/// App lock: Face ID / Touch ID with device-passcode fallback, via
/// LocalAuthentication's `deviceOwnerAuthentication` policy — the
/// system itself offers the passcode when biometrics fail, are locked
/// out, or are unavailable, so the owner can never be locked out
/// permanently. If the device has no passcode at all there is nothing
/// to authenticate against and the lock simply does not engage.
@MainActor
final class AppLockManager: ObservableObject {
    static let shared = AppLockManager()

    @Published private(set) var isEnabled: Bool =
        UserDefaults.standard.bool(forKey: "appLockEnabled")
    @Published private(set) var isLocked = false
    /// Privacy cover shown while the app is not active (app switcher).
    @Published private(set) var isCovered = false
    @Published private(set) var lastError: String?

    /// Seconds in the background before returning requires unlocking.
    private let gracePeriod: TimeInterval = 30
    private var backgroundedAt: Date?
    private var authenticating = false

    private init() {
        isLocked = isEnabled
    }

    /// "Face ID", "Touch ID", or "passcode" — what this device offers.
    var biometryLabel: String {
        let context = LAContext()
        var error: NSError?
        _ = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error)
        switch context.biometryType {
        case .faceID: return "Face ID"
        case .touchID: return "Touch ID"
        case .opticID: return "Optic ID"
        default: return "passcode"
        }
    }

    /// Whether the device can authenticate at all (a passcode is set).
    var canAuthenticate: Bool {
        var error: NSError?
        return LAContext().canEvaluatePolicy(.deviceOwnerAuthentication, error: &error)
    }

    /// Turning the lock on (or off) requires proving it's the owner.
    /// Returns the resulting enabled state.
    @discardableResult
    func setEnabled(_ enabled: Bool) async -> Bool {
        guard enabled != isEnabled else { return isEnabled }
        if enabled, !canAuthenticate {
            lastError = "Set a device passcode first — without one there is nothing to unlock with."
            return isEnabled
        }
        let ok = await authenticate(reason: enabled
            ? "Confirm to turn on app lock"
            : "Confirm to turn off app lock")
        guard ok else { return isEnabled }
        isEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: "appLockEnabled")
        isLocked = false
        lastError = nil
        return isEnabled
    }

    /// App moved to the background: cover the UI and start the clock.
    func noteBackgrounded() {
        guard isEnabled else { return }
        isCovered = true
        backgroundedAt = Date()
    }

    /// App became active again: lock if the grace period has passed,
    /// then prompt straight away.
    func noteActivated() {
        isCovered = false
        guard isEnabled, !isLocked else {
            if isEnabled, isLocked { Task { await unlock() } }
            return
        }
        if let backgroundedAt,
           Date().timeIntervalSince(backgroundedAt) > gracePeriod {
            isLocked = true
            Task { await unlock() }
        }
        backgroundedAt = nil
    }

    /// First appearance after launch: prompt if locked.
    func noteLaunched() {
        if isEnabled, isLocked {
            Task { await unlock() }
        }
    }

    func unlock() async {
        guard isLocked, !authenticating else { return }
        // No passcode on the device means no way to authenticate;
        // never trap the owner behind a lock that cannot open.
        guard canAuthenticate else {
            isLocked = false
            return
        }
        if await authenticate(reason: "Unlock Sonariq") {
            isLocked = false
            lastError = nil
        }
    }

    private func authenticate(reason: String) async -> Bool {
        guard !authenticating else { return false }
        authenticating = true
        defer { authenticating = false }
        let context = LAContext()
        context.localizedFallbackTitle = "Use passcode"
        do {
            return try await context.evaluatePolicy(
                .deviceOwnerAuthentication, localizedReason: reason)
        } catch let error as LAError {
            switch error.code {
            case .userCancel, .systemCancel, .appCancel:
                lastError = nil
            case .biometryLockout:
                lastError = "Biometrics are locked out — use your device passcode."
            default:
                lastError = "Authentication failed. Try again, or use your device passcode."
            }
            return false
        } catch {
            lastError = "Authentication failed. Try again."
            return false
        }
    }
}

/// The lock screen: glass card over the blurred backdrop, one clear
/// unlock action. The system prompt (biometrics, then passcode) is
/// presented by LocalAuthentication itself.
struct AppLockView: View {
    @ObservedObject var lock: AppLockManager

    var body: some View {
        ZStack {
            ArtworkBackdrop()
            VStack(spacing: 18) {
                Image(systemName: "lock.fill")
                    .font(.system(size: 40))
                    .foregroundColor(Theme.text)
                Text("Sonariq is locked")
                    .font(.title3).bold()
                    .foregroundColor(Theme.text)
                Text("Unlock with \(lock.biometryLabel) or your device passcode.")
                    .font(.subheadline)
                    .foregroundColor(Theme.textDim)
                    .multilineTextAlignment(.center)
                if let error = lock.lastError {
                    Text(error)
                        .font(.caption)
                        .foregroundColor(Theme.accentSoft)
                        .multilineTextAlignment(.center)
                }
                Button {
                    Task { await lock.unlock() }
                } label: {
                    Label("Unlock", systemImage: "lock.open.fill")
                        .font(.headline)
                        .foregroundColor(.black)
                        .padding(.horizontal, 28)
                        .padding(.vertical, 12)
                        .background(Theme.accent, in: Capsule())
                }
            }
            .padding(28)
            .frame(maxWidth: 340)
            .sonariqGlass(cornerRadius: 28)
            .padding()
        }
    }
}
