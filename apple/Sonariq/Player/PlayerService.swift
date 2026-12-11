import Foundation
import UIKit
import AVFoundation
import MediaPlayer
import Combine
import ActivityKit

/// Playback engine: two decks, each a chain of
/// player → delay → time pitch → sweep EQ → 7-band EQ → gain, both feeding
/// the main mixer. Two decks are what make the smart transitions real —
/// crossfades, beatmatched blends, filter sweeps, bass swaps, echo-outs and
/// drop swaps all need the next track audible while the current one is
/// still playing. The equalizer shapes the real output on both decks:
/// per-deck EQ units mirror the user's gains, with transition automation
/// layered on top and restored afterwards.
///
/// Background audio, lock-screen / Control Center integration, Live
/// Activity, per-track lyrics (word timings win when a provider truly has
/// them; the AI engine may measure timings from the track's own audio when
/// it does not), listening statistics, autoplay suggestions at the end of
/// the queue, and a sleep timer.
@MainActor
final class PlayerService: ObservableObject {
    @Published private(set) var queue: [Song] = []
    @Published private(set) var currentIndex: Int?
    @Published private(set) var isPlaying = false
    @Published private(set) var buffering = false
    @Published private(set) var bufferingError: String?
    /// Compact per-identity resolver diagnostic codes for the last failure,
    /// shown under the error so a screenshot pinpoints where resolution died.
    @Published private(set) var bufferingDiagnostic: String?
    @Published var progress: Double = 0
    @Published private(set) var currentLyrics: [LyricsLine] = []
    @Published private(set) var lyricsLoading = false

    /// The user's equalizer (UI-facing). Per-deck EQ units mirror it.
    @Published var equalizer = Equalizer()

    /// Style of the most recent smart transition, for display ("Blend",
    /// "Beatmatch", …). Nil until a transition has run.
    @Published private(set) var lastTransitionStyle: String?
    /// When the sleep timer will stop playback, if one is set.
    @Published private(set) var sleepTimerEndsAt: Date?
    /// True when playback stops at the end of the current track.
    @Published private(set) var sleepAfterTrack = false
    /// Shuffle: next (manual or at the boundary) picks a random queue
    /// item instead of the following one.
    @Published private(set) var shuffleEnabled =
        UserDefaults.standard.bool(forKey: "shuffleEnabled")
    /// Repeat mode for the track boundary.
    @Published private(set) var repeatMode: RepeatMode =
        RepeatMode(rawValue: UserDefaults.standard.string(forKey: "repeatMode") ?? "") ?? .off
    /// Measured amplitude peaks of the current track's file (0...1,
    /// evenly spaced), for the waveform seek bar. Empty until measured.
    @Published private(set) var waveformPeaks: [Float] = []

    // MARK: Settings (UserDefaults-backed; Settings writes the same keys)

    private var automixEnabled: Bool {
        UserDefaults.standard.object(forKey: "automixEnabled") as? Bool ?? true
    }
    private var autoplayEnabled: Bool {
        UserDefaults.standard.object(forKey: "autoplayEnabled") as? Bool ?? true
    }
    private var crossfadeSeconds: Double {
        UserDefaults.standard.object(forKey: "crossfadeSeconds") as? Double ?? 6
    }

    // MARK: Decks

    /// One playback deck. All access happens on the main actor.
    private final class Deck {
        let playerNode = AVAudioPlayerNode()
        let delay = AVAudioUnitDelay()
        let timePitch = AVAudioUnitTimePitch()
        let sweepEQ = AVAudioUnitEQ(numberOfBands: 1)
        let eqUnit: AVAudioUnitEQ
        let gainNode = AVAudioMixerNode()

        var file: AVAudioFile?
        var format: AVAudioFormat?
        var song: Song?
        var segmentOffsetSec: Double = 0
        var segmentStartSample: AVAudioFramePosition = 0
        var sampleRate: Double = 44_100
        /// Bumped on every load; stale segment completions check it.
        var generation = 0
        /// Transition automation level, 0...1 (1 = full volume).
        var mixLevel: Float = 1
        /// Low-band EQ automation offset in dB (bass swap), restored after.
        var lowOffsetDb: Float = 0

        init() {
            eqUnit = AVAudioUnitEQ(numberOfBands: Equalizer.frequencies.count)
            for (i, band) in eqUnit.bands.enumerated() {
                band.filterType = .parametric
                band.frequency = Equalizer.frequencies[i]
                band.bandwidth = 1.0
                band.gain = 0
                band.bypass = false
            }
            delay.delayTime = 0.35
            delay.feedback = 35
            delay.wetDryMix = 0
            delay.lowPassCutoff = 12_000
            let sweep = sweepEQ.bands[0]
            sweep.filterType = .lowPass
            sweep.frequency = 19_000
            sweep.bypass = false
            gainNode.outputVolume = 1
        }
    }

    private let engine = AVAudioEngine()
    private let deckA: Deck
    private let deckB: Deck
    private var currentDeck: Deck
    private var idleDeck: Deck { currentDeck === deckA ? deckB : deckA }

    private var progressTimer: Timer?
    private var lastTickAt: Date?
    private var cancellables = Set<AnyCancellable>()
    private var lyricsTask: Task<Void, Never>?
    private var aiLyricsTask: Task<Void, Never>?
    /// Activity<SonariqActivityAttributes> when running (iOS 16.1+);
    /// type-erased so the stored property itself needs no availability.
    private var liveActivity: Any?
    private var lastActivityPush: (songId: UInt64, playing: Bool, at: Date)?
    private var lastArtworkSongId: UInt64?
    private var remoteArtwork: MPMediaItemArtwork?
    private var remoteArtworkImage: UIImage?
    private var fetchingArtworkFor: UInt64?

    // Transition state
    private var preparedPlan: TransitionPlan?
    private var preparedNextIndex: Int?
    private var preparedDeckReady = false
    private var prepareTask: Task<Void, Never>?
    private var transitioning = false
    private var activePlan: TransitionPlan?
    private var transitionStartedAt: Date?
    private var transitionTimer: Timer?
    private var transitionFromPosition: Double = 0

    /// Remote starts that failed back-to-back. A few auto-skips recover
    /// from individually dead tracks; beyond that the failure is the
    /// service or the network, and cycling the whole queue only spins —
    /// the player lands in its error state instead.
    private var consecutiveRemoteFailures = 0

    // Waveform / haptics measurement state
    private var waveformTask: Task<Void, Never>?
    private var hapticEnvelope: [Float] = []
    private var hapticBucketSeconds: Double = 0.2
    /// Queue indices played under shuffle, for a truthful Previous.
    private var shuffleHistory: [Int] = []

    // Sleep timer state
    private var sleepTimer: Timer?
    private var sleepFadeTimer: Timer?
    private var sleepFade: Float = 1

    var currentSong: Song? {
        guard let i = currentIndex, queue.indices.contains(i) else { return nil }
        return queue[i]
    }

    init() {
        deckA = Deck()
        deckB = Deck()
        currentDeck = deckA
        for deck in [deckA, deckB] {
            engine.attach(deck.playerNode)
            engine.attach(deck.delay)
            engine.attach(deck.timePitch)
            engine.attach(deck.sweepEQ)
            engine.attach(deck.eqUnit)
            engine.attach(deck.gainNode)
        }
        syncEQ()

        progressTimer = Timer.scheduledTimer(withTimeInterval: 0.5, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.tick() }
        }

        NotificationCenter.default.publisher(for: AVAudioSession.interruptionNotification)
            .sink { [weak self] note in
                Task { @MainActor in self?.handleInterruption(note) }
            }
            .store(in: &cancellables)

        NotificationCenter.default.publisher(for: AVAudioSession.routeChangeNotification)
            .sink { [weak self] note in
                Task { @MainActor in self?.handleRouteChange(note) }
            }
            .store(in: &cancellables)

        // Forward equalizer changes so EQ-bound views refresh, and mirror
        // the gains onto both decks' EQ units.
        equalizer.objectWillChange
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                self?.objectWillChange.send()
                self?.syncEQ()
            }
            .store(in: &cancellables)

        setupRemoteCommands()
        MusicHapticsEngine.shared.positionProvider = { [weak self] in
            self?.currentPositionSec() ?? 0
        }
    }

    // MARK: - EQ mirroring

    /// Applies the user's gains to both decks, plus any per-deck automation
    /// offset on the two low bands.
    private func syncEQ() {
        for deck in [deckA, deckB] {
            for (i, band) in deck.eqUnit.bands.enumerated() {
                let automation: Float = i < 2 ? deck.lowOffsetDb : 0
                band.gain = equalizer.gains[i] + automation
                band.bypass = !equalizer.enabled
            }
        }
    }

    private func applyVolume(_ deck: Deck) {
        deck.gainNode.outputVolume = deck.mixLevel * sleepFade
    }

    private func applyVolumes() {
        applyVolume(deckA)
        applyVolume(deckB)
    }

    // MARK: - Queue control

    func play(songs: [Song], startingAt index: Int) {
        guard songs.indices.contains(index) else { return }
        queue = songs
        shuffleHistory = []
        hardStart(at: index)
    }

    func toggleShuffle() {
        shuffleEnabled.toggle()
        UserDefaults.standard.set(shuffleEnabled, forKey: "shuffleEnabled")
        shuffleHistory = []
        // A prepared transition targets the sequential next track,
        // which shuffle/repeat-one no longer guarantees.
        invalidatePrepared()
        prepareTransition()
    }

    func cycleRepeatMode() {
        repeatMode = repeatMode.next
        UserDefaults.standard.set(repeatMode.rawValue, forKey: "repeatMode")
        invalidatePrepared()
        prepareTransition()
    }

    /// A random queue index other than [current], or nil for a
    /// single-item queue.
    private func randomIndex(excluding current: Int) -> Int? {
        guard queue.count > 1 else { return nil }
        var candidate = current
        while candidate == current {
            candidate = Int.random(in: queue.indices)
        }
        return candidate
    }

    /// Pushes the current playback state to the haptics engine.
    private func syncHaptics() {
        MusicHapticsEngine.shared.sync(
            isPlaying: isPlaying, songId: currentSong?.id,
            envelope: hapticEnvelope, bucketSeconds: hapticBucketSeconds)
    }

    func toggle() {
        if isPlaying { pause() } else { resume() }
    }

    func resume() {
        guard currentSong != nil, !isPlaying else { return }
        // In the error state there is no loaded deck to resume — pressing
        // play means "try this track again".
        if bufferingError != nil {
            retryCurrent()
            return
        }
        ensureEngineRunning()
        currentDeck.playerNode.play()
        if transitioning { idleDeck.playerNode.play() }
        isPlaying = true
        syncHaptics()
        updateNowPlayingInfo()
    }

    func pause() {
        progress = currentPositionSec()
        deckA.playerNode.pause()
        deckB.playerNode.pause()
        isPlaying = false
        syncHaptics()
        updateNowPlayingInfo()
    }

    func next() {
        guard let i = currentIndex, !queue.isEmpty else { return }
        if transitioning {
            finishTransition()
            return
        }
        // A prepared smart transition makes even a manual skip smooth.
        if automixEnabled, let plan = preparedPlan, preparedDeckReady,
           let nextIndex = preparedNextIndex, nextIndex == (i + 1) % queue.count,
           queue.indices.contains(nextIndex) {
            beginTransition(plan, fadeOverride: min(plan.fadeDuration, 2.5))
            return
        }
        if shuffleEnabled, let target = randomIndex(excluding: i) {
            shuffleHistory.append(i)
            hardStart(at: target)
            return
        }
        hardStart(at: (i + 1) % queue.count)
    }

    func previous() {
        guard let i = currentIndex, !queue.isEmpty else { return }
        if progress > 3 { seek(to: 0); return }
        if shuffleEnabled, let last = shuffleHistory.popLast(),
           queue.indices.contains(last) {
            hardStart(at: last)
            return
        }
        hardStart(at: (i - 1 + queue.count) % queue.count)
    }

    func seek(to seconds: Double) {
        if transitioning { cancelTransition() }
        let deck = currentDeck
        guard deck.file != nil else { return }
        scheduleSegment(on: deck, fromSec: seconds, autoplay: isPlaying)
        progress = seconds
        MusicHapticsEngine.shared.noteSeek()
        updateNowPlayingInfo()
    }

    // MARK: - Queue editing

    /// Reorders the queue, keeping the current song's position correct.
    func move(from offsets: IndexSet, to destination: Int) {
        let currentId = currentSong?.id
        queue.move(fromOffsets: offsets, toOffset: destination)
        if let id = currentId {
            currentIndex = queue.firstIndex(where: { $0.id == id })
        }
        invalidatePrepared()
    }

    /// Removes songs. Removing the playing song moves to whatever is now at
    /// its position; emptying the queue stops playback.
    func remove(at offsets: IndexSet) {
        let removedIds = Set(offsets.map { queue[$0].id })
        let currentId = currentSong?.id
        let removingCurrent = currentId.map { removedIds.contains($0) } ?? false
        queue.remove(atOffsets: offsets)
        if queue.isEmpty {
            stop()
            return
        }
        if removingCurrent {
            hardStart(at: min(currentIndex ?? 0, queue.count - 1))
        } else if let id = currentId {
            currentIndex = queue.firstIndex(where: { $0.id == id })
            invalidatePrepared()
            prepareTransition()
        }
    }

    func clearQueue() {
        stop()
    }

    func stop() {
        cancelTransition()
        invalidatePrepared()
        deckA.playerNode.stop()
        deckB.playerNode.stop()
        lyricsTask?.cancel()
        aiLyricsTask?.cancel()
        cancelSleepTimer()
        sleepFadeTimer?.invalidate()
        sleepFadeTimer = nil
        sleepFade = 1
        ListeningStats.shared.endTrack()
        AutoplayEngine.shared.resetSession()
        queue = []
        currentIndex = nil
        isPlaying = false
        buffering = false
        bufferingError = nil
        bufferingDiagnostic = nil
        consecutiveRemoteFailures = 0
        progress = 0
        currentLyrics = []
        lyricsLoading = false
        waveformTask?.cancel()
        waveformPeaks = []
        hapticEnvelope = []
        shuffleHistory = []
        syncHaptics()
        lastTransitionStyle = nil
        updateNowPlayingInfo()
        endLiveActivity()
    }

    /// Plays search/browse results: converts to Songs and starts the queue.
    func playRemoteTracks(_ tracks: [RemoteTrack], startingAt index: Int) {
        play(songs: tracks.map(Song.init(remote:)), startingAt: index)
    }

    // MARK: - Sleep timer

    /// Stops playback after [minutes], fading out over the last seconds.
    func setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        sleepAfterTrack = false
        sleepTimerEndsAt = Date().addingTimeInterval(Double(minutes) * 60)
        sleepTimer = Timer.scheduledTimer(withTimeInterval: Double(minutes) * 60, repeats: false) { [weak self] _ in
            Task { @MainActor in self?.sleepTimerFired() }
        }
    }

    /// Stops playback when the current track ends (after any transition).
    func setSleepTimerAfterTrack() {
        cancelSleepTimer()
        sleepAfterTrack = true
    }

    func cancelSleepTimer() {
        sleepTimer?.invalidate()
        sleepTimer = nil
        sleepTimerEndsAt = nil
        sleepAfterTrack = false
    }

    private func sleepTimerFired() {
        sleepTimerEndsAt = nil
        sleepTimer = nil
        guard isPlaying else { return }
        // Fade to silence over four seconds, then pause.
        sleepFadeTimer?.invalidate()
        var steps = 0
        sleepFadeTimer = Timer.scheduledTimer(withTimeInterval: 0.2, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self else { return }
                steps += 1
                self.sleepFade = max(0, 1 - Float(steps) / 20)
                self.applyVolumes()
                if steps >= 20 {
                    self.sleepFadeTimer?.invalidate()
                    self.sleepFadeTimer = nil
                    self.pause()
                    self.sleepFade = 1
                    self.applyVolumes()
                }
            }
        }
    }

    // MARK: - Track starting (hard switches)

    /// Starts the queue item at [index] on the idle deck and makes it
    /// current, with a short click-avoidance fade. Used for cold starts,
    /// manual skips without a prepared transition, and error recovery.
    private func hardStart(at index: Int, skipCount: Int = 0) {
        guard queue.indices.contains(index) else { return }
        cancelTransition()
        invalidatePrepared()
        let song = queue[index]
        if song.isRemote {
            startRemote(song, at: index, skipCount: skipCount)
        } else {
            guard let url = song.assetURL,
                  let file = try? AVAudioFile(forReading: url) else {
                // Unreadable (e.g. protected) — skip it rather than stalling.
                guard skipCount < queue.count else { return }
                hardStart(at: (index + 1) % queue.count, skipCount: skipCount + 1)
                return
            }
            activate(file: file, song: song, at: index)
        }
    }

    /// Remote tracks resolve to a cached file first: the engine downloads
    /// the stream (with the client's exact headers), verifies it, then plays
    /// it through the same EQ pipeline as local files.
    private func startRemote(_ song: Song, at index: Int, skipCount: Int) {
        currentIndex = index
        progress = 0
        buffering = true
        bufferingError = nil
        bufferingDiagnostic = nil
        isPlaying = false
        updateNowPlayingInfo()
        loadLyrics(for: song)
        Task {
            do {
                let url = try await TrackCache.shared.localFile(for: song)
                guard self.stillOn(song, at: index),
                      let file = try? AVAudioFile(forReading: url) else {
                    if self.stillOn(song, at: index) {
                        self.remoteFailed(from: index, skipCount: skipCount,
                                          message: "Couldn't play this track.")
                    }
                    return
                }
                guard self.stillOn(song, at: index) else { return }
                self.activate(file: file, song: song, at: index)
            } catch {
                guard self.stillOn(song, at: index) else { return }
                self.remoteFailed(from: index, skipCount: skipCount,
                                  message: (error as? LocalizedError)?.errorDescription
                                      ?? "Couldn't play this track.",
                                  diagnostic: (error as? ResolveFailure)?.diagnostics)
            }
        }
    }

    /// A remote start failed. Skip ahead a few times for individually
    /// dead tracks; after that, stop on the current song with the error
    /// visible and retryable instead of spinning through the queue.
    private func remoteFailed(from index: Int, skipCount: Int, message: String,
                              diagnostic: String? = nil) {
        consecutiveRemoteFailures += 1
        if consecutiveRemoteFailures < 3, skipCount < queue.count {
            skipAhead(from: index, skipCount: skipCount)
            return
        }
        buffering = false
        isPlaying = false
        bufferingError = message
        bufferingDiagnostic = diagnostic
        updateNowPlayingInfo()
    }

    /// Retries the current track from scratch after a failure.
    func retryCurrent() {
        guard let i = currentIndex, queue.indices.contains(i) else { return }
        consecutiveRemoteFailures = 0
        bufferingError = nil
        bufferingDiagnostic = nil
        hardStart(at: i)
    }

    /// True when the queue hasn't moved past this song while we were busy.
    private func stillOn(_ song: Song, at index: Int) -> Bool {
        currentIndex == index && queue.indices.contains(index) && queue[index].id == song.id
    }

    private func skipAhead(from index: Int, skipCount: Int) {
        guard skipCount < queue.count else {
            buffering = false
            return
        }
        hardStart(at: (index + 1) % queue.count, skipCount: skipCount + 1)
    }

    /// Makes [file] the current track on the idle deck and starts it.
    private func activate(file: AVAudioFile, song: Song, at index: Int) {
        let deck = idleDeck
        loadDeck(deck, file: file, song: song, startAt: 0)
        deck.mixLevel = 1
        applyVolume(deck)
        // Silence the deck that was playing, if any.
        let old = currentDeck
        if old !== deck {
            old.playerNode.stop()
            resetDeckAutomation(old)
        }
        currentDeck = deck
        currentIndex = index
        progress = 0
        buffering = false
        bufferingError = nil
        bufferingDiagnostic = nil
        consecutiveRemoteFailures = 0
        ensureEngineRunning()
        deck.playerNode.play()
        isPlaying = true
        measureWaveform(fileURL: file.url, song: song)
        syncHaptics()
        noteTrackStarted(song)
        updateNowPlayingInfo()
        loadLyrics(for: song)
        prefetchNext(after: index)
        prepareTransition()
    }

    /// Read-ahead: while this track plays, the next remote track downloads
    /// so it's instant when the queue gets there.
    private func prefetchNext(after index: Int) {
        guard !queue.isEmpty else { return }
        let next = (index + 1) % queue.count
        guard queue.indices.contains(next), queue[next].isRemote else { return }
        let song = queue[next]
        Task { await TrackCache.shared.prefetch(song) }
    }

    // MARK: - Deck plumbing

    private func ensureEngineRunning() {
        if !engine.isRunning { try? engine.start() }
    }

    /// Connects a deck's chain with [format], reconnecting when the format
    /// changes. The deck's player must be stopped when this runs.
    private func connectDeck(_ deck: Deck, format: AVAudioFormat) {
        if deck.format == format { return }
        engine.disconnectNodeOutput(deck.playerNode)
        engine.disconnectNodeOutput(deck.delay)
        engine.disconnectNodeOutput(deck.timePitch)
        engine.disconnectNodeOutput(deck.sweepEQ)
        engine.disconnectNodeOutput(deck.eqUnit)
        engine.disconnectNodeOutput(deck.gainNode)
        engine.connect(deck.playerNode, to: deck.delay, format: format)
        engine.connect(deck.delay, to: deck.timePitch, format: format)
        engine.connect(deck.timePitch, to: deck.sweepEQ, format: format)
        engine.connect(deck.sweepEQ, to: deck.eqUnit, format: format)
        engine.connect(deck.eqUnit, to: deck.gainNode, format: format)
        engine.connect(deck.gainNode, to: engine.mainMixerNode, format: format)
        deck.format = format
    }

    /// Loads [file] onto [deck], cued at [startAt] seconds, not yet playing.
    private func loadDeck(_ deck: Deck, file: AVAudioFile, song: Song, startAt: Double) {
        deck.playerNode.stop()
        connectDeck(deck, format: file.processingFormat)
        deck.file = file
        deck.song = song
        deck.sampleRate = file.processingFormat.sampleRate
        scheduleSegment(on: deck, fromSec: startAt, autoplay: false)
    }

    private func scheduleSegment(on deck: Deck, fromSec seconds: Double, autoplay: Bool) {
        guard let file = deck.file else { return }
        deck.playerNode.stop()
        let frame = AVAudioFramePosition(max(0, seconds) * deck.sampleRate)
        let remaining = file.length - frame
        guard remaining > 0 else { deckSegmentFinished(deck, generation: deck.generation); return }
        deck.segmentOffsetSec = Double(frame) / deck.sampleRate
        deck.generation += 1
        let generation = deck.generation
        deck.playerNode.scheduleSegment(file, startingFrame: frame,
                                        frameCount: AVAudioFrameCount(remaining), at: nil) { [weak self] in
            Task { @MainActor in self?.deckSegmentFinished(deck, generation: generation) }
        }
        if let nodeTime = deck.playerNode.lastRenderTime,
           let pt = deck.playerNode.playerTime(forNodeTime: nodeTime) {
            deck.segmentStartSample = pt.sampleTime
        }
        if autoplay { deck.playerNode.play() }
        if deck === currentDeck {
            progress = deck.segmentOffsetSec
        }
    }

    /// Sample-accurate position of the current deck from the render clock;
    /// falls back to the last known value when the clock isn't available.
    private func currentPositionSec() -> Double {
        positionSec(of: currentDeck) ?? progress
    }

    private func positionSec(of deck: Deck) -> Double? {
        guard let nodeTime = deck.playerNode.lastRenderTime,
              let playerTime = deck.playerNode.playerTime(forNodeTime: nodeTime),
              playerTime.sampleRate > 0 else { return nil }
        let elapsed = Double(playerTime.sampleTime - deck.segmentStartSample) / playerTime.sampleRate
        return max(0, deck.segmentOffsetSec + elapsed)
    }

    // MARK: - Smart transitions

    private func invalidatePrepared() {
        preparedPlan = nil
        preparedNextIndex = nil
        preparedDeckReady = false
        prepareTask?.cancel()
        prepareTask = nil
    }

    /// Works out the transition into the next track: resolves its file,
    /// analyses both tracks (cached on disk after the first pass), plans
    /// with the transition planner, and cues the file on the idle deck.
    /// With AutoMix off this degrades to a plain crossfade of the user's
    /// chosen length; with crossfade at zero nothing is prepared and the
    /// decks hand off at the track boundary.
    private func prepareTransition() {
        invalidatePrepared()
        guard let i = currentIndex, !queue.isEmpty else { return }
        let nextIndex = (i + 1) % queue.count
        guard nextIndex != i else { return }
        // At the end of the queue there is no next track to blend into;
        // autoplay (or the wrap) is handled at the boundary instead.
        guard i + 1 < queue.count else { return }
        // Under shuffle the next track is random, and under repeat-one
        // it is this track again — a prepared blend into i+1 would be
        // wrong, so the boundary is handled by hard start instead.
        guard !shuffleEnabled, repeatMode != .one else { return }
        let fade = crossfadeSeconds
        guard automixEnabled || fade > 0 else { return }
        guard let currentSong else { return }
        let nextSong = queue[nextIndex]
        preparedNextIndex = nextIndex
        let mixOn = automixEnabled
        prepareTask = Task {
            // Resolve the next track's file (downloads warm the cache).
            let nextURL: URL?
            if let asset = nextSong.assetURL {
                nextURL = asset
            } else if nextSong.isRemote {
                nextURL = try? await TrackCache.shared.localFile(for: nextSong)
            } else {
                nextURL = nil
            }
            guard !Task.isCancelled, self.preparedNextIndex == nextIndex,
                  let nextURL, let nextFile = try? AVAudioFile(forReading: nextURL) else { return }

            // Analyses: the current track's file is already local; analyse
            // both in the background (results are cached per track).
            var outAnalysis: TrackAnalysis?
            var inAnalysis: TrackAnalysis?
            if mixOn {
                let currentURL: URL?
                if let asset = currentSong.assetURL {
                    currentURL = asset
                } else {
                    currentURL = await TrackCache.shared.existingLocalFile(for: currentSong)
                }
                if let currentURL {
                    outAnalysis = await TrackAnalyzer.analyze(fileURL: currentURL,
                                                              trackId: Self.analysisKey(for: currentSong))
                }
                inAnalysis = await TrackAnalyzer.analyze(fileURL: nextURL,
                                                         trackId: Self.analysisKey(for: nextSong))
            }
            guard !Task.isCancelled, self.preparedNextIndex == nextIndex,
                  self.currentIndex == i else { return }

            let plan: TransitionPlan
            if mixOn {
                plan = TransitionPlanner.plan(outgoing: outAnalysis, incoming: inAnalysis,
                                              crossfadeSeconds: fade)
            } else {
                let end = outAnalysis?.contentEndTime ?? currentSong.duration
                plan = TransitionPlan(style: .blend, tier: .plainCrossfade,
                                      fadeDuration: fade,
                                      outStartTime: max(0, end - fade),
                                      inStartTime: 0, tempoRatio: 1,
                                      reasons: ["plain crossfade"])
            }
            self.preparedPlan = plan
            // Cue the incoming file on the idle deck, silent.
            let deck = self.idleDeck
            self.loadDeck(deck, file: nextFile, song: nextSong, startAt: plan.inStartTime)
            deck.mixLevel = 0
            self.applyVolume(deck)
            self.preparedDeckReady = true
        }
    }

    private static func analysisKey(for song: Song) -> String {
        song.videoId ?? "local-\(song.id)"
    }

    private func checkTransitionTrigger() {
        guard !transitioning, let plan = preparedPlan, preparedDeckReady,
              let nextIndex = preparedNextIndex,
              queue.indices.contains(nextIndex),
              let i = currentIndex, nextIndex == (i + 1) % queue.count else { return }
        if progress >= plan.outStartTime {
            beginTransition(plan)
        }
    }

    /// Starts the planned transition now. [fadeOverride] shortens the fade
    /// for manual skips.
    private func beginTransition(_ plan: TransitionPlan, fadeOverride: Double? = nil) {
        guard let nextIndex = preparedNextIndex,
              queue.indices.contains(nextIndex) else { return }
        let incoming = idleDeck
        guard incoming.file != nil, incoming.song?.id == queue[nextIndex].id else { return }
        let fade = fadeOverride ?? plan.fadeDuration
        activePlan = plan
        transitioning = true
        transitionStartedAt = Date()
        transitionFromPosition = progress
        preparedPlan = nil
        preparedDeckReady = false
        preparedNextIndex = nextIndex

        // Style setup.
        switch plan.style {
        case .beatmatchBlend:
            incoming.timePitch.rate = Float(plan.tempoRatio)
        case .filterSweep:
            currentDeck.sweepEQ.bands[0].filterType = .lowPass
            currentDeck.sweepEQ.bands[0].frequency = 19_000
            incoming.sweepEQ.bands[0].filterType = .highPass
            incoming.sweepEQ.bands[0].frequency = 300
        case .echoOut:
            currentDeck.delay.wetDryMix = 0
        default:
            break
        }
        ensureEngineRunning()
        incoming.playerNode.play()
        if fade <= 0.06 {
            applyTransitionAutomation(1)
            finishTransition()
            return
        }
        transitionTimer?.invalidate()
        transitionTimer = Timer.scheduledTimer(withTimeInterval: 0.03, repeats: true) { [weak self] _ in
            Task { @MainActor in
                guard let self, let started = self.transitionStartedAt else { return }
                let t = min(1, Date().timeIntervalSince(started) / fade)
                self.applyTransitionAutomation(Float(t))
                if t >= 1 { self.finishTransition() }
            }
        }
    }

    /// Applies one automation frame at progress [t] (0...1) of the active
    /// transition: gain curves plus the style's own automation.
    private func applyTransitionAutomation(_ t: Float) {
        guard let plan = activePlan else { return }
        let outgoing = currentDeck
        let incoming = idleDeck
        let angle = Double(t) * Double.pi / 2
        switch plan.style {
        case .cut, .dropSwap:
            outgoing.mixLevel = t < 1 ? 1 : 0
            incoming.mixLevel = t < 1 ? 0 : 1
        case .echoOut:
            outgoing.mixLevel = Float(pow(Double(1 - t), 1.5))
            incoming.mixLevel = Float(sin(angle))
            outgoing.delay.wetDryMix = 40 * t
        case .bassSwap:
            outgoing.mixLevel = Float(cos(angle))
            incoming.mixLevel = Float(sin(angle))
            let swap = min(1, max(0, (t - 0.3) / 0.4))
            outgoing.lowOffsetDb = -18 * swap
            incoming.lowOffsetDb = -18 * (1 - swap)
            syncEQ()
        case .filterSweep:
            outgoing.mixLevel = Float(cos(angle))
            incoming.mixLevel = Float(sin(angle))
            outgoing.sweepEQ.bands[0].frequency = Float(19_000 * pow(500.0 / 19_000.0, Double(t)))
            incoming.sweepEQ.bands[0].frequency = Float(300 * pow(19_000.0 / 300.0, Double(t)))
        case .blend, .beatmatchBlend:
            outgoing.mixLevel = Float(cos(angle))
            incoming.mixLevel = Float(sin(angle))
        }
        applyVolumes()
    }

    /// Completes the active transition: the incoming deck becomes current.
    private func finishTransition() {
        guard transitioning, let nextIndex = preparedNextIndex,
              queue.indices.contains(nextIndex) else { return }
        transitionTimer?.invalidate()
        transitionTimer = nil
        transitioning = false
        let outgoing = currentDeck
        let incoming = idleDeck
        let style = activePlan?.style
        activePlan = nil
        transitionStartedAt = nil

        incoming.mixLevel = 1
        incoming.timePitch.rate = 1
        applyVolume(incoming)

        if style == .echoOut {
            // Let the echo tail ring out over the new track, then stop.
            outgoing.mixLevel = 0.12
            applyVolume(outgoing)
            let gen = outgoing.generation
            Timer.scheduledTimer(withTimeInterval: 1.1, repeats: false) { [weak self] _ in
                Task { @MainActor in
                    guard let self, outgoing.generation == gen else { return }
                    outgoing.playerNode.stop()
                    self.resetDeckAutomation(outgoing)
                }
            }
        } else {
            outgoing.playerNode.stop()
            resetDeckAutomation(outgoing)
        }

        let wasPlaying = isPlaying
        currentDeck = incoming
        currentIndex = nextIndex
        preparedNextIndex = nil
        progress = positionSec(of: incoming) ?? 0
        isPlaying = wasPlaying
        if wasPlaying { incoming.playerNode.play() }
        if let style { lastTransitionStyle = Self.label(for: style) }
        let song = queue[nextIndex]
        if let url = incoming.file?.url {
            measureWaveform(fileURL: url, song: song)
        }
        syncHaptics()
        noteTrackStarted(song)
        updateNowPlayingInfo()
        loadLyrics(for: song)
        prefetchNext(after: nextIndex)
        prepareTransition()

        if sleepAfterTrack {
            sleepAfterTrack = false
            pause()
        }
    }

    /// Aborts an in-flight transition, staying on the current track.
    private func cancelTransition() {
        guard transitioning else { return }
        transitionTimer?.invalidate()
        transitionTimer = nil
        transitioning = false
        activePlan = nil
        transitionStartedAt = nil
        let incoming = idleDeck
        incoming.playerNode.stop()
        resetDeckAutomation(incoming)
        currentDeck.mixLevel = 1
        applyVolume(currentDeck)
        preparedNextIndex = nil
    }

    /// Restores a deck's automation to neutral after a transition or stop.
    private func resetDeckAutomation(_ deck: Deck) {
        deck.mixLevel = 1
        deck.lowOffsetDb = 0
        deck.timePitch.rate = 1
        deck.delay.wetDryMix = 0
        deck.sweepEQ.bands[0].filterType = .lowPass
        deck.sweepEQ.bands[0].frequency = 19_000
        applyVolume(deck)
        syncEQ()
    }

    private static func label(for style: TransitionStyle) -> String {
        switch style {
        case .blend: return "Blend"
        case .beatmatchBlend: return "Beatmatch"
        case .cut: return "Cut"
        case .echoOut: return "Echo out"
        case .filterSweep: return "Filter sweep"
        case .bassSwap: return "Bass swap"
        case .dropSwap: return "Drop swap"
        }
    }

    // MARK: - Track boundaries

    private func deckSegmentFinished(_ deck: Deck, generation: Int) {
        guard deck.generation == generation else { return }
        guard deck === currentDeck else { return }
        // The outgoing deck finishing mid-transition needs no action: the
        // transition timer completes the swap on its own clock.
        guard !transitioning else { return }
        handleNaturalEnd()
    }

    /// The current track played to its end with no transition running:
    /// advance, ask autoplay for more when the queue is exhausted, or wrap
    /// (the behaviour the player has always had).
    private func handleNaturalEnd() {
        guard let i = currentIndex, !queue.isEmpty else { return }
        if sleepAfterTrack {
            sleepAfterTrack = false
            pause()
            seek(to: 0)
            return
        }
        if repeatMode == .one {
            hardStart(at: i)
            return
        }
        if shuffleEnabled, let target = randomIndex(excluding: i) {
            shuffleHistory.append(i)
            hardStart(at: target)
            return
        }
        if i + 1 < queue.count {
            hardStart(at: i + 1)
            return
        }
        if autoplayEnabled, let seed = currentSong {
            Task {
                let extra = await AutoplayEngine.shared.suggestions(after: seed, in: self.queue)
                guard self.currentIndex == i else { return }
                if !extra.isEmpty {
                    self.queue.append(contentsOf: extra)
                    self.hardStart(at: i + 1)
                } else if self.repeatMode == .all {
                    self.hardStart(at: 0)
                } else {
                    self.pause()
                    self.seek(to: 0)
                }
            }
        } else if repeatMode == .all {
            hardStart(at: 0)
        } else {
            // Repeat off and no autoplay: the queue ends here.
            pause()
            seek(to: 0)
        }
    }

    /// Bookkeeping shared by every path that makes a song current: stats
    /// and the autoplay session memory both hear about real plays only.
    private func noteTrackStarted(_ song: Song) {
        ListeningStats.shared.endTrack()
        ListeningStats.shared.beginTrack(song)
        AutoplayEngine.shared.notePlayed(song)
    }

    // MARK: - Tick

    private func tick() {
        let now = Date()
        defer { lastTickAt = now }
        guard isPlaying else { return }
        if let last = lastTickAt {
            let dt = now.timeIntervalSince(last)
            if dt > 0, dt < 5 { ListeningStats.shared.addListened(seconds: dt) }
        }
        progress = currentPositionSec()
        checkTransitionTrigger()
        updateNowPlayingInfo()
    }

    // MARK: - Lyrics

    private func loadLyrics(for song: Song) {
        lyricsTask?.cancel()
        aiLyricsTask?.cancel()
        currentLyrics = []
        lyricsLoading = true
        lyricsTask = Task {
            let result = await LyricsEngine.fetch(for: song)
            guard !Task.isCancelled else { return }
            currentLyrics = result?.lines ?? []
            lyricsLoading = false
            // When the providers have nothing — or only line timings — the
            // AI engine may measure timings from the track's own audio.
            // It runs in the background and swaps the lines in when ready;
            // provider word timings are never touched.
            if result == nil || result?.hasWordTimings == false {
                self.enhanceLyricsWithAi(for: song, existing: result?.lines ?? [],
                                         hadProviderResult: result != nil)
            }
        }
    }

    private func enhanceLyricsWithAi(for song: Song, existing: [LyricsLine], hadProviderResult: Bool) {
        guard AiLyricsEngine.isAvailable else { return }
        aiLyricsTask = Task {
            let fileURL: URL?
            if let asset = song.assetURL {
                fileURL = asset
            } else if let cached = await TrackCache.shared.existingLocalFile(for: song) {
                fileURL = cached
            } else {
                fileURL = try? await TrackCache.shared.localFile(for: song)
            }
            guard !Task.isCancelled, let fileURL, self.currentSong?.id == song.id else { return }
            let outcome = await AiLyricsEngine.enhance(songTitle: song.title,
                                                       durationSec: song.duration,
                                                       fileURL: fileURL,
                                                       existingLines: existing)
            guard !Task.isCancelled, let outcome, self.currentSong?.id == song.id else { return }
            self.currentLyrics = outcome.lines
            // A pure transcription is stored only because the cache was
            // empty (the providers found nothing); measured timings on
            // provider lines stay in memory, so a later lookup can still
            // replace them with true provider timings.
            if outcome.kind == .transcription && !hadProviderResult {
                LyricsEngine.storeTranscription(outcome, for: song)
            }
        }
    }

    // MARK: - System integration

    private func handleInterruption(_ note: Notification) {
        guard let info = note.userInfo,
              let raw = info[AVAudioSessionInterruptionTypeKey] as? UInt,
              let type = AVAudioSession.InterruptionType(rawValue: raw) else { return }
        switch type {
        case .began:
            pause()
        case .ended:
            let options = info[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
            if AVAudioSession.InterruptionOptions(rawValue: options).contains(.shouldResume) {
                resume()
            }
        @unknown default:
            break
        }
    }

    private func handleRouteChange(_ note: Notification) {
        guard let info = note.userInfo,
              let raw = info[AVAudioSessionRouteChangeReasonKey] as? UInt,
              AVAudioSession.RouteChangeReason(rawValue: raw) == .oldDeviceUnavailable else { return }
        pause() // Headphones unplugged.
    }

    private func setupRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.resume() }
            return .success
        }
        center.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }
        center.togglePlayPauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.toggle() }
            return .success
        }
        center.nextTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.next() }
            return .success
        }
        center.previousTrackCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.previous() }
            return .success
        }
    }

    // MARK: - Live Activity

    /// Pushes the now-playing Live Activity: on track change, play/pause, and
    /// at most every 5 seconds for progress (the system throttles harder).
    private func syncLiveActivity() {
        guard #available(iOS 16.1, *) else { return }
        guard let song = currentSong else {
            endLiveActivity()
            return
        }
        let now = Date()
        let localImage = song.artwork?.image(at: CGSize(width: 160, height: 160))
        let image = localImage ?? (song.id == lastArtworkSongId ? remoteArtworkImage : nil)
        let state = SonariqActivityAttributes.ContentState(
            title: song.title,
            artist: song.artist,
            isPlaying: isPlaying,
            progress: progress,
            duration: song.duration,
            artworkData: image?.pngData()
        )
        if let activity = liveActivity as? Activity<SonariqActivityAttributes> {
            let last = lastActivityPush
            let changed = last?.songId != song.id || last?.playing != isPlaying
            let stale = last.map { now.timeIntervalSince($0.at) > 5 } ?? true
            guard changed || stale else { return }
            lastActivityPush = (song.id, isPlaying, now)
            Task {
                if #available(iOS 16.2, *) {
                    await activity.update(ActivityContent(state: state, staleDate: nil))
                } else {
                    await activity.update(using: state)
                }
            }
        } else {
            guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
            let attributes = SonariqActivityAttributes(songId: song.id)
            let started: Activity<SonariqActivityAttributes>?
            if #available(iOS 16.2, *) {
                started = try? Activity.request(
                    attributes: attributes,
                    content: .init(state: state, staleDate: nil),
                    pushType: nil
                )
            } else {
                started = try? Activity.request(
                    attributes: attributes,
                    contentState: state,
                    pushType: nil
                )
            }
            if let activity = started {
                liveActivity = activity
                lastActivityPush = (song.id, isPlaying, now)
            }
        }
    }

    private func endLiveActivity() {
        guard #available(iOS 16.1, *),
              let activity = liveActivity as? Activity<SonariqActivityAttributes> else { return }
        liveActivity = nil
        lastActivityPush = nil
        Task {
            if #available(iOS 16.2, *) {
                await activity.end(nil, dismissalPolicy: .immediate)
            } else {
                await activity.end(using: nil, dismissalPolicy: .immediate)
            }
        }
    }

    private func updateNowPlayingInfo() {
        syncLiveActivity()
        guard let song = currentSong else {
            MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
            return
        }
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: song.title,
            MPMediaItemPropertyArtist: song.artist,
            MPMediaItemPropertyAlbumTitle: song.album,
            MPMediaItemPropertyPlaybackDuration: song.duration,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: progress,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0,
        ]
        if let artwork = song.artwork {
            info[MPMediaItemPropertyArtwork] = artwork
        } else if song.id == lastArtworkSongId, let artwork = remoteArtwork {
            info[MPMediaItemPropertyArtwork] = artwork
        } else if let url = song.remoteArtworkURL {
            fetchRemoteArtwork(url, for: song)
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }

    /// Downloads a streamed track's artwork once per song, for the lock
    /// screen and Live Activity.
    private func fetchRemoteArtwork(_ url: URL, for song: Song) {
        guard fetchingArtworkFor != song.id else { return }
        fetchingArtworkFor = song.id
        Task {
            defer { Task { @MainActor in
                if self.fetchingArtworkFor == song.id { self.fetchingArtworkFor = nil }
            } }
            guard let (data, _) = try? await URLSession.shared.data(from: url),
                  let image = UIImage(data: data) else { return }
            let artwork = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
            await MainActor.run {
                self.lastArtworkSongId = song.id
                self.remoteArtwork = artwork
                self.remoteArtworkImage = image
                if self.currentSong?.id == song.id { self.updateNowPlayingInfo() }
            }
        }
    }

    // MARK: - Waveform and haptics envelope

    /// Measures the track file's amplitude peaks off the main actor:
    /// a coarse set for the waveform seek bar and a fine envelope
    /// (one peak every 0.2s) for rhythm haptics. Both come from the
    /// actual audio samples; failure leaves them empty and the UI
    /// falls back to a plain seek bar.
    private func measureWaveform(fileURL: URL, song: Song) {
        waveformTask?.cancel()
        waveformPeaks = []
        hapticEnvelope = []
        let songId = song.id
        waveformTask = Task.detached(priority: .utility) {
            guard let measured = Self.measurePeaks(fileURL: fileURL),
                  !Task.isCancelled else { return }
            await MainActor.run {
                guard self.currentSong?.id == songId else { return }
                self.waveformPeaks = measured.waveform
                self.hapticEnvelope = measured.envelope
                self.hapticBucketSeconds = measured.bucketSeconds
                self.syncHaptics()
            }
        }
    }

    private nonisolated static func measurePeaks(
        fileURL: URL
    ) -> (waveform: [Float], envelope: [Float], bucketSeconds: Double)? {
        guard let file = try? AVAudioFile(forReading: fileURL) else { return nil }
        let format = file.processingFormat
        let sampleRate = format.sampleRate
        guard sampleRate > 0, file.length > 0 else { return nil }
        let bucketSeconds = 0.2
        let framesPerBucket = max(1, Int(sampleRate * bucketSeconds))
        let bucketCount = max(1, Int(file.length) / framesPerBucket)
        var envelope = [Float](repeating: 0, count: bucketCount)
        let chunkFrames: AVAudioFrameCount = 65_536
        guard let buffer = AVAudioPCMBuffer(pcmFormat: format,
                                            frameCapacity: chunkFrames) else { return nil }
        var framePosition: Int64 = 0
        while framePosition < file.length {
            do {
                try file.read(into: buffer, frameCount: chunkFrames)
            } catch {
                break
            }
            let count = Int(buffer.frameLength)
            guard count > 0, let channels = buffer.floatChannelData else { break }
            let channelCount = Int(format.channelCount)
            for frame in 0..<count {
                var peak: Float = 0
                for channel in 0..<channelCount {
                    peak = max(peak, abs(channels[channel][frame]))
                }
                let bucket = min(Int(framePosition + Int64(frame)) / framesPerBucket,
                                 bucketCount - 1)
                if peak > envelope[bucket] { envelope[bucket] = peak }
            }
            framePosition += Int64(count)
            if count < Int(chunkFrames) { break }
        }
        let loudest = envelope.max() ?? 0
        guard loudest > 0.01 else { return nil }
        // Normalise so quiet masters still show a readable waveform;
        // a gentle curve lifts low-level detail.
        let normalized = envelope.map { pow(min($0 / loudest, 1), 0.7) }
        let waveformCount = 96
        var waveform = [Float](repeating: 0, count: waveformCount)
        for (index, value) in normalized.enumerated() {
            let slot = min(index * waveformCount / max(normalized.count, 1),
                           waveformCount - 1)
            waveform[slot] = max(waveform[slot], value)
        }
        return (waveform, normalized, bucketSeconds)
    }
}

/// Repeat behaviour at the track boundary.
enum RepeatMode: String {
    case off, all, one

    var next: RepeatMode {
        switch self {
        case .off: return .all
        case .all: return .one
        case .one: return .off
        }
    }

    var label: String {
        switch self {
        case .off: return "Repeat off"
        case .all: return "Repeat all"
        case .one: return "Repeat one"
        }
    }
}
