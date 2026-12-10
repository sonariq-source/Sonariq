import SwiftUI

/// Floating glass pill mini player. Tap to open the full player;
/// play/pause and next stay reachable without opening it. The error
/// state keeps the resolver diagnostic line so a screenshot pinpoints
/// where a stream failed.
struct MiniPlayerView: View {
    @EnvironmentObject var player: PlayerService
    let onTap: () -> Void

    var body: some View {
        if let song = player.currentSong {
            HStack(spacing: 12) {
                ArtworkThumb(song: song)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                VStack(alignment: .leading, spacing: 2) {
                    Text(song.title)
                        .foregroundColor(Theme.text)
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)
                    if let err = player.bufferingError, !player.buffering, !player.isPlaying {
                        Text(err)
                            .foregroundColor(Theme.accent)
                            .font(.caption)
                            .lineLimit(1)
                        if let diag = player.bufferingDiagnostic {
                            Text(diag)
                                .foregroundColor(Theme.textDim)
                                .font(.caption2.monospaced())
                                .lineLimit(2)
                        }
                    } else {
                        Text(song.artist)
                            .foregroundColor(Theme.textDim)
                            .font(.caption)
                            .lineLimit(1)
                    }
                }
                Spacer(minLength: 4)
                if player.buffering {
                    ProgressView()
                        .tint(Theme.accent)
                } else if player.bufferingError != nil, !player.isPlaying {
                    Button { player.retryCurrent() } label: {
                        Image(systemName: "arrow.clockwise")
                            .foregroundColor(Theme.accent)
                            .font(.title3)
                    }
                    .accessibilityLabel("Retry")
                } else {
                    Button { player.toggle() } label: {
                        Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                            .foregroundColor(Theme.text)
                            .font(.title2)
                            .frame(width: 40, height: 40)
                    }
                    .accessibilityLabel(player.isPlaying ? "Pause" : "Play")
                    Button { player.next() } label: {
                        Image(systemName: "forward.fill")
                            .foregroundColor(Theme.text)
                            .font(.title3)
                            .frame(width: 36, height: 40)
                    }
                    .accessibilityLabel("Next track")
                }
            }
            .padding(.leading, 8)
            .padding(.trailing, 12)
            .padding(.vertical, 8)
            .sonariqGlassPill()
            .contentShape(Capsule())
            .onTapGesture { onTap() }
        }
    }
}

/// Full now-playing screen. The layout follows the player style picked
/// in Settings: vinyl (the default), Pop (square artwork), or the
/// classic standard artwork player. Portrait in every style carries
/// one prominent synced lyric line with the next line dimmed, a
/// waveform seek bar measured from the track's own audio, and the
/// five-button transport (shuffle, previous, play/pause, next,
/// repeat). Landscape vinyl keeps its dedicated turntable layout.
struct NowPlayingView: View {
    @EnvironmentObject var player: PlayerService
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.verticalSizeClass) private var verticalSizeClass
    @AppStorage("playerStyle") private var playerStyle = PlayerStyle.defaultStyle.rawValue
    @StateObject private var paletteModel = ArtworkPaletteModel()
    /// Landscape vinyl only: false shows the synced lyrics in the side
    /// column (the default), true swaps in the queue.
    @State private var landscapeShowQueue = false
    /// Portrait vinyl only: true replaces the full player with the
    /// lyrics-only view (shrunk record at the top, lyrics filling the
    /// rest, all other player chrome gone).
    @State private var portraitShowLyrics = false
    /// Landscape vinyl only: in-progress scrub fraction on the seek
    /// line in the side column (nil when not scrubbing).
    @State private var landscapeScrubFraction: Double?

    private var style: PlayerStyle {
        PlayerStyle(rawValue: playerStyle) ?? .defaultStyle
    }
    private var isVinyl: Bool { style == .vinyl }

    var body: some View {
        NavigationStack {
            ZStack {
                if isVinyl, player.currentSong != nil {
                    // The vinyl style brings its own artwork-tinted backdrop.
                    VinylAmbientBackground(model: paletteModel)
                } else {
                    ArtworkBackdrop()
                }
                if let song = player.currentSong {
                    switch style {
                    case .vinyl: vinylLayout(song: song)
                    case .pop: popLayout(song: song)
                    case .standard: standardLayout(song: song)
                    }
                } else {
                    Text("Nothing playing")
                        .foregroundColor(Theme.textDim)
                }
            }
            .navigationTitle("Now Playing")
            .navigationBarTitleDisplayMode(.inline)
            .onAppear {
                if let song = player.currentSong { paletteModel.load(for: song) }
            }
            .onChange(of: player.currentSong?.id) { _, _ in
                if let song = player.currentSong { paletteModel.load(for: song) }
            }
        }
    }

    // MARK: - Vinyl layout

    /// Vinyl composition: the record in the upper half, then artist /
    /// title, the prominent lyric line, the waveform seek bar and the
    /// transport. Progress also lives on the ring around the record.
    /// In landscape the vinyl style switches to the turntable layout.
    private func vinylLayout(song: Song) -> some View {
        GeometryReader { geo in
            if geo.size.width > geo.size.height {
                vinylLandscapeLayout(song: song, geo: geo)
            } else if portraitShowLyrics {
                vinylLyricsOnlyLayout(song: song, geo: geo)
            } else {
                let discSize = min(geo.size.width * 0.90, geo.size.height * 0.48)
                VStack(spacing: 0) {
                    VinylDiscView(song: song)
                        .frame(width: discSize, height: discSize)
                        .padding(.top, 6)

                    Spacer(minLength: 4)

                    vinylHeader(song: song)

                    ProminentLyricLine()
                        .padding(.horizontal, 28)
                        .padding(.top, 12)

                    WaveformSeekView(song: song)
                        .padding(.horizontal, 28)
                        .padding(.top, 10)

                    transportRow
                        .padding(.top, 12)

                    Button {
                        withAnimation(.easeInOut(duration: 0.3)) {
                            portraitShowLyrics = true
                        }
                    } label: {
                        Label("Synced lyrics", systemImage: "text.quote")
                            .foregroundColor(Theme.accentSoft)
                            .font(.subheadline)
                    }
                    .padding(.top, 12)
                    .padding(.bottom, 8)
                }
                .frame(width: geo.size.width, height: geo.size.height)
            }
        }
    }

    // MARK: - Vinyl lyrics-only layout (portrait)

    /// Lyrics-only view (portrait vinyl): ONLY the record, shrunk toward
    /// the top with its tonearm parked (it keeps spinning and a tap on
    /// its body still toggles play/pause), and the lyrics view filling
    /// the rest of the screen. The header, transport row and lyrics
    /// entry are not rendered at all while this is open. The way back
    /// is a floating close button over the record's top-right corner;
    /// tapping it restores the full player exactly as it was.
    private func vinylLyricsOnlyLayout(song: Song, geo: GeometryProxy) -> some View {
        let discSize = min(geo.size.width * 0.52, geo.size.height * 0.34)
        return VStack(spacing: 0) {
            ZStack(alignment: .topTrailing) {
                VinylDiscView(song: song, forceTonearmParked: true)
                    .frame(width: discSize, height: discSize)
                    .frame(maxWidth: .infinity)

                Button {
                    withAnimation(.easeInOut(duration: 0.3)) {
                        portraitShowLyrics = false
                    }
                } label: {
                    Image(systemName: "chevron.down.circle.fill")
                        .font(.system(size: 30))
                        .foregroundColor(Theme.accentSoft)
                        .background(Circle().fill(Theme.background.opacity(0.7)))
                }
                .accessibilityLabel("Hide lyrics")
                .padding(.top, 8)
                .padding(.trailing, 12)
            }
            .padding(.top, 6)

            // Reused as-is (word sync untouched); the clip keeps its
            // full-bleed background inside this area, as in landscape.
            LyricsView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()
        }
        .frame(width: geo.size.width, height: geo.size.height)
    }

    // MARK: - Vinyl landscape layout

    /// Dedicated landscape turntable layout (vinyl style only): the
    /// turntable scene takes the left ~55% with the record sized by the
    /// available height so it is never clipped, and the right ~45% is a
    /// column of header, lyrics (or the queue when swapped in), the
    /// transport row and a lyrics/queue actions row. On compact-height
    /// phones the header collapses while the lyrics are showing so they
    /// get the room, and the transport row is always visible without
    /// scrolling because the middle is the only flexible part.
    private func vinylLandscapeLayout(song: Song, geo: GeometryProxy) -> some View {
        let tablet = horizontalSizeClass == .regular
        let compactPhone = verticalSizeClass == .compact
        let hPad: CGFloat = tablet ? 28 : 14
        let vPad: CGFloat = tablet ? 20 : 10
        let leftWidth = geo.size.width * 0.55
        let discSide = max(min(geo.size.height - vPad * 2, leftWidth - hPad), 60)
        let headerCollapsed = compactPhone && !landscapeShowQueue

        return HStack(spacing: 0) {
            // No progress ring in landscape: progress lives on the seek
            // line in the right column's bottom block. The record keeps
            // its metal rim and tonearm, and tapping its body still
            // toggles play/pause.
            VinylDiscView(song: song, showProgressRing: false)
                .frame(width: discSide, height: discSide)
                .frame(width: leftWidth, height: geo.size.height)

            VStack(spacing: tablet ? 14 : 8) {
                if !headerCollapsed {
                    vinylHeader(song: song)
                }

                // The existing lyrics / queue views, reused as-is; the
                // clip keeps their full-bleed backgrounds inside the
                // column. Lyrics show by default, the queue takes their
                // place when open.
                Group {
                    if landscapeShowQueue {
                        QueueView()
                    } else {
                        LyricsView()
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()

                landscapeSeekLine(song: song)

                transportRow

                HStack(spacing: 28) {
                    Button { landscapeShowQueue = false } label: {
                        Label("Lyrics", systemImage: "text.quote")
                    }
                    .foregroundColor(landscapeShowQueue ? Theme.textDim : Theme.accentSoft)
                    Button { landscapeShowQueue = true } label: {
                        Label("Queue", systemImage: "list.bullet")
                    }
                    .foregroundColor(landscapeShowQueue ? Theme.accentSoft : Theme.textDim)
                }
                .font(.subheadline)
            }
            .padding(.trailing, hPad)
            .padding(.vertical, vPad)
            .frame(width: geo.size.width * 0.45, height: geo.size.height)
        }
        .frame(width: geo.size.width, height: geo.size.height)
    }

    /// Landscape progress as a prominent white line in the bottom
    /// block of the right column: filled portion and playhead,
    /// elapsed/total times below, fully seekable through the same seek
    /// path as the portrait ring (tap jumps, drag scrubs, release
    /// seeks). This replaces the ring around the landscape record.
    private func landscapeSeekLine(song: Song) -> some View {
        let fraction = song.duration > 0
            ? min(max(player.progress / song.duration, 0), 1) : 0
        let shown = landscapeScrubFraction ?? fraction
        return VStack(spacing: 4) {
            GeometryReader { lineGeo in
                let width = lineGeo.size.width
                ZStack(alignment: .leading) {
                    Capsule()
                        .fill(Color.white.opacity(0.15))
                        .frame(height: 5)
                    Capsule()
                        .fill(Theme.accent)
                        .frame(width: max(width * shown, 0), height: 5)
                    Circle()
                        .fill(Theme.accent)
                        .frame(width: 13, height: 13)
                        .overlay(Circle().stroke(Color.white.opacity(0.85), lineWidth: 1.5))
                        .offset(x: min(max(width * shown - 6.5, 0), max(width - 13, 0)))
                }
                .frame(height: 16)
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            guard width > 0 else { return }
                            landscapeScrubFraction = min(max(value.location.x / width, 0), 1)
                        }
                        .onEnded { value in
                            guard width > 0 else { landscapeScrubFraction = nil; return }
                            let f = min(max(value.location.x / width, 0), 1)
                            player.seek(to: f * song.duration)
                            landscapeScrubFraction = nil
                        }
                )
            }
            .frame(height: 16)

            HStack {
                Text(Theme.formatTime(shown * song.duration))
                    .bold()
                    .foregroundColor(Theme.text)
                Spacer()
                Text(Theme.formatTime(song.duration))
                    .foregroundColor(Theme.textDim)
            }
            .font(.caption)
        }
    }

    /// Artist / title / buffering header shared by the portrait and
    /// landscape vinyl layouts.
    private func vinylHeader(song: Song) -> some View {
        VStack(spacing: 4) {
            Text(song.artist)
                .foregroundColor(Theme.textDim)
                .lineLimit(1)
            Text(song.title)
                .font(.title2).bold()
                .foregroundColor(Theme.text)
                .lineLimit(1)
            bufferingNote
        }
        .padding(.horizontal, 24)
    }

    // MARK: - Pop layout

    /// Pop style: big square cover, title/artist, one big lyric line,
    /// waveform seek and the five-button transport. Landscape puts the
    /// cover on the left and the controls in a column on the right.
    private func popLayout(song: Song) -> some View {
        GeometryReader { geo in
            if geo.size.width > geo.size.height {
                HStack(spacing: 28) {
                    ArtworkLarge(song: song)
                        .frame(width: min(geo.size.height * 0.82, geo.size.width * 0.44),
                               height: min(geo.size.height * 0.82, geo.size.width * 0.44))
                    VStack(spacing: 14) {
                        titleBlock(song: song, alignment: .leading)
                        ProminentLyricLine(alignment: .leading)
                        WaveformSeekView(song: song)
                        transportRow
                        lyricsLink
                    }
                    .frame(maxWidth: .infinity)
                }
                .padding(.horizontal, 28)
                .frame(width: geo.size.width, height: geo.size.height)
            } else {
                let cover = min(geo.size.width * 0.88, geo.size.height * 0.44)
                VStack(spacing: 0) {
                    ArtworkLarge(song: song)
                        .frame(width: cover, height: cover)
                        .padding(.top, 12)

                    Spacer(minLength: 8)

                    titleBlock(song: song, alignment: .center)

                    ProminentLyricLine()
                        .padding(.horizontal, 28)
                        .padding(.top, 16)

                    WaveformSeekView(song: song)
                        .padding(.horizontal, 28)
                        .padding(.top, 14)

                    transportRow
                        .padding(.top, 14)

                    lyricsLink
                        .padding(.top, 14)
                        .padding(.bottom, 10)
                }
                .frame(width: geo.size.width, height: geo.size.height)
            }
        }
    }

    // MARK: - Standard layout

    private func standardLayout(song: Song) -> some View {
        GeometryReader { geo in
            if geo.size.width > geo.size.height {
                HStack(spacing: 28) {
                    ArtworkLarge(song: song)
                        .frame(width: min(geo.size.height * 0.78, geo.size.width * 0.4),
                               height: min(geo.size.height * 0.78, geo.size.width * 0.4))
                    VStack(spacing: 14) {
                        titleBlock(song: song, alignment: .leading)
                        ProminentLyricLine(alignment: .leading)
                        WaveformSeekView(song: song)
                        transportRow
                        lyricsLink
                    }
                    .frame(maxWidth: .infinity)
                }
                .padding(.horizontal, 28)
                .frame(width: geo.size.width, height: geo.size.height)
            } else {
                VStack(spacing: 18) {
                    ArtworkLarge(song: song)
                        .padding(.top)
                    titleBlock(song: song, alignment: .center)
                    ProminentLyricLine()
                        .padding(.horizontal, 12)
                    WaveformSeekView(song: song)
                    transportRow
                    lyricsLink
                    Spacer()
                }
                .padding()
                .frame(width: geo.size.width, height: geo.size.height)
            }
        }
    }

    private func titleBlock(song: Song, alignment: HorizontalAlignment) -> some View {
        VStack(alignment: alignment, spacing: 4) {
            Text(song.title)
                .font(.title2).bold()
                .foregroundColor(Theme.text)
                .lineLimit(1)
            Text(song.artist)
                .foregroundColor(Theme.textDim)
                .lineLimit(1)
            bufferingNote
        }
        .frame(maxWidth: .infinity,
               alignment: alignment == .leading ? .leading : .center)
    }

    private var lyricsLink: some View {
        NavigationLink {
            LyricsView()
        } label: {
            Label("Synced lyrics", systemImage: "text.quote")
                .foregroundColor(Theme.accentSoft)
                .font(.subheadline)
        }
    }

    // MARK: - Shared pieces

    @ViewBuilder
    private var bufferingNote: some View {
        if player.buffering {
            HStack(spacing: 8) {
                ProgressView()
                    .tint(Theme.accent)
                    .scaleEffect(0.8)
                Text("Loading stream…")
                    .foregroundColor(Theme.textDim)
                    .font(.caption)
            }
        } else if let err = player.bufferingError {
            VStack(spacing: 6) {
                Text(err)
                    .foregroundColor(Theme.accent)
                    .font(.caption)
                    .lineLimit(2)
                    .multilineTextAlignment(.center)
                if let diag = player.bufferingDiagnostic {
                    Text(diag)
                        .foregroundColor(Theme.textDim)
                        .font(.caption2.monospaced())
                        .multilineTextAlignment(.center)
                }
                Button("Retry") { player.retryCurrent() }
                    .font(.caption.bold())
                    .foregroundColor(Theme.accent)
            }
        }
    }

    /// Five-button transport in a glass pill: shuffle, previous,
    /// play/pause, next, repeat. Shuffle and repeat show their state
    /// (bright with a dot when active, dim when off; repeat-one carries
    /// its "1" badge).
    private var transportRow: some View {
        HStack(spacing: 30) {
            Button { player.toggleShuffle() } label: {
                VStack(spacing: 3) {
                    Image(systemName: "shuffle")
                        .font(.system(size: 17, weight: .semibold))
                    Circle()
                        .fill(player.shuffleEnabled ? Theme.accent : Color.clear)
                        .frame(width: 4, height: 4)
                }
                .foregroundColor(player.shuffleEnabled ? Theme.text : Theme.textFaint)
                .frame(width: 40, height: 48)
            }
            .accessibilityLabel(player.shuffleEnabled ? "Shuffle on" : "Shuffle off")

            Button { player.previous() } label: {
                Image(systemName: "backward.fill")
                    .font(.title2)
                    .frame(width: 44, height: 48)
            }
            .accessibilityLabel("Previous track")

            Button { player.toggle() } label: {
                Image(systemName: player.isPlaying
                      ? "pause.circle.fill" : "play.circle.fill")
                    .font(.system(size: 62))
            }
            .accessibilityLabel(player.isPlaying ? "Pause" : "Play")

            Button { player.next() } label: {
                Image(systemName: "forward.fill")
                    .font(.title2)
                    .frame(width: 44, height: 48)
            }
            .accessibilityLabel("Next track")

            Button { player.cycleRepeatMode() } label: {
                VStack(spacing: 3) {
                    Image(systemName: player.repeatMode == .one ? "repeat.1" : "repeat")
                        .font(.system(size: 17, weight: .semibold))
                    Circle()
                        .fill(player.repeatMode != .off ? Theme.accent : Color.clear)
                        .frame(width: 4, height: 4)
                }
                .foregroundColor(player.repeatMode != .off ? Theme.text : Theme.textFaint)
                .frame(width: 40, height: 48)
            }
            .accessibilityLabel(player.repeatMode.label)
        }
        .foregroundColor(Theme.text)
        .padding(.horizontal, 22)
        .padding(.vertical, 8)
        .sonariqGlassPill()
    }
}

/// One prominent synced lyric line with the next line dimmed beneath
/// it. Word-synced lines light word by word exactly as the full
/// lyrics view does; line-synced lines show whole. Instrumental gaps
/// show a quiet note marker. With no lyrics the space stays reserved
/// so the layout does not jump when they arrive.
struct ProminentLyricLine: View {
    @EnvironmentObject var player: PlayerService
    var alignment: HorizontalAlignment = .center

    private var positionMs: Int64 { Int64(player.progress * 1000) }

    private var currentIndex: Int? {
        player.currentLyrics.lastIndex(where: { $0.timeMs <= positionMs })
    }

    var body: some View {
        VStack(alignment: alignment, spacing: 6) {
            if let index = currentIndex,
               player.currentLyrics.indices.contains(index) {
                let line = player.currentLyrics[index]
                if line.isGap {
                    Image(systemName: "music.note")
                        .font(.title3)
                        .foregroundColor(Theme.textDim)
                        .frame(height: 34)
                } else if line.isWordSynced {
                    wordText(line)
                        .font(.system(size: 26, weight: .bold))
                        .multilineTextAlignment(alignment == .leading ? .leading : .center)
                        .lineLimit(2)
                        .minimumScaleFactor(0.7)
                } else {
                    Text(line.text)
                        .font(.system(size: 26, weight: .bold))
                        .foregroundColor(Theme.text)
                        .multilineTextAlignment(alignment == .leading ? .leading : .center)
                        .lineLimit(2)
                        .minimumScaleFactor(0.7)
                }
                if let next = nextLine(after: index) {
                    Text(next.text)
                        .font(.system(size: 17, weight: .semibold))
                        .foregroundColor(Theme.textFaint)
                        .multilineTextAlignment(alignment == .leading ? .leading : .center)
                        .lineLimit(1)
                }
            } else if player.lyricsLoading {
                ProgressView()
                    .tint(Theme.accent)
                    .frame(height: 34)
            } else {
                Text(player.currentLyrics.isEmpty ? " " : "♪")
                    .font(.title3)
                    .foregroundColor(Theme.textDim)
                    .frame(height: 34)
            }
        }
        .frame(maxWidth: .infinity,
               alignment: alignment == .leading ? .leading : .center)
        .animation(.easeInOut(duration: 0.25), value: currentIndex)
    }

    private func nextLine(after index: Int) -> LyricsLine? {
        player.currentLyrics[(index + 1)...].first(where: { !$0.isGap })
    }

    private func wordText(_ line: LyricsLine) -> Text {
        var text = Text("")
        let active = line.words.lastIndex(where: { $0.startMs <= positionMs })
        for (i, word) in line.words.enumerated() {
            let sung = active.map { i <= $0 } ?? false
            text = text + Text(word.text + (i < line.words.count - 1 ? " " : ""))
                .foregroundColor(sung ? Theme.text : Theme.textFaint)
        }
        return text
    }
}

/// Waveform seek bar: bars are the track file's measured amplitude
/// peaks (played portion bright, remainder dim). Tap or drag to seek.
/// Until the measurement lands — or if it cannot — a flat bar row
/// keeps the same seek behaviour.
struct WaveformSeekView: View {
    @EnvironmentObject var player: PlayerService
    let song: Song
    @State private var scrubFraction: Double?

    private var fraction: Double {
        song.duration > 0 ? min(max(player.progress / song.duration, 0), 1) : 0
    }

    var body: some View {
        let shown = scrubFraction ?? fraction
        VStack(spacing: 5) {
            GeometryReader { geo in
                let width = geo.size.width
                let peaks = player.waveformPeaks
                let count = peaks.isEmpty ? 56 : peaks.count
                HStack(alignment: .center, spacing: 2) {
                    ForEach(0..<count, id: \.self) { i in
                        let peak = peaks.isEmpty ? Float(0.22) : peaks[i]
                        let played = Double(i) / Double(max(count - 1, 1)) <= shown
                        Capsule()
                            .fill(played ? Theme.accent : Color.white.opacity(0.28))
                            .frame(height: max(4, CGFloat(peak) * 44))
                    }
                }
                .frame(width: width, height: 48, alignment: .center)
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            guard width > 0 else { return }
                            scrubFraction = min(max(value.location.x / width, 0), 1)
                        }
                        .onEnded { value in
                            guard width > 0 else { scrubFraction = nil; return }
                            let f = min(max(value.location.x / width, 0), 1)
                            player.seek(to: f * song.duration)
                            scrubFraction = nil
                        }
                )
            }
            .frame(height: 48)

            HStack {
                Text(Theme.formatTime(shown * song.duration))
                    .bold()
                    .foregroundColor(Theme.text)
                Spacer()
                Text(Theme.formatTime(song.duration))
                    .foregroundColor(Theme.textDim)
            }
            .font(.caption)
        }
    }
}

/// Large artwork with a music-note fallback.
struct ArtworkLarge: View {
    let song: Song

    var body: some View {
        Group {
            if let art = song.artwork,
               let img = art.image(at: CGSize(width: 600, height: 600)) {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFill()
            } else if let url = song.remoteArtworkURL {
                AsyncImage(url: url) { phase in
                    switch phase {
                    case .success(let image):
                        image.resizable().scaledToFill()
                    default:
                        RoundedRectangle(cornerRadius: 18)
                            .fill(Theme.surface2)
                            .overlay(
                                Image(systemName: "music.note")
                                    .font(.system(size: 64))
                                    .foregroundColor(Theme.accentSoft)
                            )
                    }
                }
            } else {
                RoundedRectangle(cornerRadius: 18)
                    .fill(Theme.surface2)
                    .overlay(
                        Image(systemName: "music.note")
                            .font(.system(size: 64))
                            .foregroundColor(Theme.accentSoft)
                    )
            }
        }
        .aspectRatio(1, contentMode: .fit)
        .clipped()
        .cornerRadius(18)
        .overlay(
            RoundedRectangle(cornerRadius: 18)
                .strokeBorder(Color.white.opacity(0.22), lineWidth: 1)
        )
        .shadow(color: .black.opacity(0.55), radius: 24, y: 14)
    }
}
