import Foundation
import CoreHaptics
import UIKit

/// Rhythm haptics synced to playback, built directly on CoreHaptics.
///
/// Apple's system Music Haptics accessibility feature is not exposed as
/// an API an app can drive for its own audio, so Sonariq derives the
/// pattern itself: when a track starts, the player measures the cached
/// file's amplitude envelope (one peak value every 0.2 seconds). While
/// the track plays, this engine watches the playback position and
/// fires a transient haptic on each envelope peak, with intensity
/// scaled by that peak's strength — the beat you feel is the beat in
/// the file, not a metronome.
///
/// Everything is availability-guarded and failure-silent: no haptic
/// hardware, an engine that refuses to start, or a pattern that fails
/// to play all degrade to "no haptics" and never touch playback.
@MainActor
final class MusicHapticsEngine: ObservableObject {
    static let shared = MusicHapticsEngine()

    /// Whether this device has a haptic engine at all (iPhones do;
    /// most iPads do not, and the Settings toggle says so).
    let isSupported: Bool = CHHapticEngine.capabilitiesForHardware().supportsHaptics

    @Published private(set) var isEnabled: Bool =
        UserDefaults.standard.bool(forKey: "musicHapticsEnabled")

    /// Supplies the live playback position in seconds. Set by the player.
    var positionProvider: (() -> Double)?

    private var engine: CHHapticEngine?
    private var timer: Timer?
    private var envelope: [Float] = []
    private var envelopeBucketSeconds: Double = 0.2
    private var songId: UInt64?
    private var lastBucketIndex = -1
    private var lastFiredAt: Date = .distantPast
    private var isPlaying = false

    private init() {}

    func setEnabled(_ enabled: Bool) {
        isEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: "musicHapticsEnabled")
        if enabled {
            startEngineIfNeeded()
            restartTimer()
        } else {
            stopTimer()
            engine?.stop()
        }
    }

    /// Called by the player whenever playback state or the track
    /// changes. [envelope] is the current track's measured amplitude
    /// peaks; empty means "not measured yet" and simply stays silent.
    func sync(isPlaying: Bool, songId: UInt64?, envelope: [Float], bucketSeconds: Double) {
        self.isPlaying = isPlaying
        if songId != self.songId {
            self.songId = songId
            lastBucketIndex = -1
        }
        self.envelope = envelope
        envelopeBucketSeconds = max(bucketSeconds, 0.05)
        guard isEnabled, isSupported else { return }
        if isPlaying {
            startEngineIfNeeded()
            restartTimer()
        } else {
            stopTimer()
        }
    }

    /// Playback jumped (seek): forget where we were so the next peak
    /// fires from the new position.
    func noteSeek() {
        lastBucketIndex = -1
    }

    // MARK: - Engine

    private func startEngineIfNeeded() {
        guard isSupported, engine == nil else {
            try? engine?.start()
            return
        }
        do {
            let created = try CHHapticEngine()
            created.isAutoShutdownEnabled = true
            created.stoppedHandler = { [weak self] _ in
                Task { @MainActor in self?.engine = nil }
            }
            created.resetHandler = { [weak self] in
                Task { @MainActor in
                    try? self?.engine?.start()
                }
            }
            try created.start()
            engine = created
        } catch {
            engine = nil
        }
    }

    private func restartTimer() {
        stopTimer()
        guard isEnabled, isSupported, isPlaying else { return }
        timer = Timer.scheduledTimer(withTimeInterval: 0.05, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.tick() }
        }
    }

    private func stopTimer() {
        timer?.invalidate()
        timer = nil
    }

    private func tick() {
        guard isEnabled, isPlaying, !envelope.isEmpty,
              let position = positionProvider?(), position >= 0 else { return }
        let index = Int(position / envelopeBucketSeconds)
        guard index != lastBucketIndex, envelope.indices.contains(index) else { return }
        let previous = lastBucketIndex
        lastBucketIndex = index
        // Only fire when playback advanced into this bucket naturally,
        // not when it jumped here from far away.
        guard previous >= 0, index - previous <= 3 else { return }
        let amplitude = envelope[index]
        // A peak: strong in absolute terms and not still rising into
        // the next bucket (that next bucket will fire instead).
        let next = envelope.indices.contains(index + 1) ? envelope[index + 1] : 0
        guard amplitude > 0.45, amplitude >= next * 0.92 else { return }
        let now = Date()
        guard now.timeIntervalSince(lastFiredAt) >= 0.18 else { return }
        lastFiredAt = now
        fire(intensity: min(1, 0.35 + amplitude * 0.65))
    }

    private func fire(intensity: Float) {
        guard let engine else {
            startEngineIfNeeded()
            return
        }
        do {
            let event = CHHapticEvent(
                eventType: .hapticTransient,
                parameters: [
                    CHHapticEventParameter(parameterID: .hapticIntensity, value: intensity),
                    CHHapticEventParameter(parameterID: .hapticSharpness, value: 0.55),
                ],
                relativeTime: 0
            )
            let pattern = try CHHapticPattern(events: [event], parameters: [])
            let player = try engine.makePlayer(with: pattern)
            try player.start(atTime: CHHapticTimeImmediate)
        } catch {
            // Silent by design: haptics must never disturb playback.
        }
    }
}
