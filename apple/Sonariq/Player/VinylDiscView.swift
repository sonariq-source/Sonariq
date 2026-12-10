import SwiftUI
import UIKit
import Combine

/// Vinyl player style: a photoreal record, centred in its frame and
/// occupying most of the width. The record face is a generated texture
/// (hundreds of fine grooves, track bands, baked highlight arcs) rendered
/// once and cached; it rotates at 18 degrees per second while playing and
/// coasts to a stop on pause. A fixed light layer and bright metal rim sit
/// above the rotating layer and never turn. The centre label is the track
/// artwork at a real label proportion (0.36 of the disc diameter); tracks
/// without artwork get a printed Sonariq label, so the record is never
/// blank. A working tonearm rides above the disc: parked off the record
/// when paused, swinging in to the groove when playing, and tracking
/// inward with real progress (including scrubbing on the ring).
///
/// Progress is a full circular ring around the record, starting at
/// 12 o'clock, with a playhead dot; tapping or dragging along the ring
/// seeks. Tapping the body of the record itself (inside the ring band)
/// toggles play/pause through the same action as the transport button
/// and flashes a brief play/pause glyph over the centre. Elapsed and
/// total times sit centred under the record. Reduce Motion stops the
/// spin (the coast still settles) and sets the tonearm without
/// animation.
struct VinylDiscView: View {
    @EnvironmentObject var player: PlayerService
    let song: Song
    /// When true the tonearm stays parked off the record regardless of
    /// play state (used by the shrunk record in the lyrics-only view).
    var forceTonearmParked: Bool = false
    /// When false the progress ring, playhead dot and under-record time
    /// readout are not drawn and the rim does not seek (used by the
    /// landscape layout, which presents progress as a seekable line in
    /// its side column instead). The metal rim, tonearm and disc-tap
    /// play/pause are unaffected. Portrait keeps the default (ring on).
    var showProgressRing: Bool = true

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var angle: Double = 0
    @State private var speed: Double = 0 // degrees per second
    @State private var lastTick: Date?
    @State private var scrubFraction: Double?
    /// Tonearm swing: 0 = parked off the record, 1 = stylus in the groove.
    @State private var swing: Double = 0
    // Disc-tap tracking inside the shared gesture: where and when the
    // touch started, and whether it moved far enough to be a drag.
    @State private var dragStart: CGPoint?
    @State private var dragStartDate: Date?
    @State private var dragMoved = false
    // Brief play/pause glyph flash over the record centre after a disc tap.
    @State private var flashShowsPlay = false
    @State private var flashOpacity: Double = 0
    @State private var flashGeneration = 0

    /// Effective tonearm target for the current play state.
    private var swingTarget: Double {
        (player.isPlaying && !forceTonearmParked) ? 1 : 0
    }

    /// 3 revolutions per minute.
    private static let spinRate: Double = 18
    /// Centre label diameter as a fraction of the disc diameter.
    private static let labelFraction: CGFloat = 0.36

    private var fraction: Double {
        guard song.duration > 0 else { return 0 }
        return min(max(player.progress / song.duration, 0), 1)
    }

    private var shownFraction: Double { scrubFraction ?? fraction }

    var body: some View {
        GeometryReader { geo in
            let size = min(geo.size.width, geo.size.height)
            // Leave room under the ring for the time readout.
            let ringD = max(size - 46, 60)
            let discD = ringD - 26
            let center = CGPoint(x: geo.size.width / 2, y: (geo.size.height - 24) / 2)
            let ringR = ringD / 2

            ZStack {
                // The record: generated texture and centre label rotate
                // as one layer.
                record(diameter: discD)
                    .frame(width: discD, height: discD)
                    .rotationEffect(.degrees(angle))
                    .position(center)

                // Fixed light wedges and the metal rim: above the record,
                // never rotating.
                fixedLight(diameter: discD)
                    .position(center)

                // Spindle hole, above the record.
                Circle()
                    .fill(Theme.background)
                    .frame(width: 10, height: 10)
                    .overlay(Circle().stroke(Color.white.opacity(0.35), lineWidth: 1))
                    .position(center)

                // Brief play/pause glyph flash after a tap on the record
                // body: fades in fast, out within well under a second.
                ZStack {
                    Circle().fill(Color.black.opacity(0.45))
                    Image(systemName: flashShowsPlay ? "play.fill" : "pause.fill")
                        .font(.system(size: 24, weight: .semibold))
                        .foregroundColor(.white)
                        .offset(x: flashShowsPlay ? 2 : 0)
                }
                .frame(width: 62, height: 62)
                .opacity(flashOpacity)
                .allowsHitTesting(false)
                .position(center)

                if showProgressRing {
                    // Full progress ring around the record, from 12 o'clock.
                    Circle()
                        .stroke(Color.white.opacity(0.15),
                                style: StrokeStyle(lineWidth: 4, lineCap: .round))
                        .frame(width: ringD, height: ringD)
                        .position(center)
                    Circle()
                        .trim(from: 0, to: shownFraction)
                        .stroke(Theme.accent,
                                style: StrokeStyle(lineWidth: 4, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                        .frame(width: ringD, height: ringD)
                        .position(center)

                    // Playhead dot on the ring.
                    Circle()
                        .fill(Theme.accent)
                        .frame(width: 11, height: 11)
                        .overlay(Circle().stroke(Color.white.opacity(0.85), lineWidth: 1.5))
                        .position(point(center: center, radius: ringR,
                                        topDegrees: 360 * shownFraction))
                }

                // Working tonearm above the disc and ring. Pure overlay:
                // every touch passes through to the ring seek below.
                tonearm(center: center, radius: discD / 2)
                    .frame(width: geo.size.width, height: geo.size.height)
                    .allowsHitTesting(false)

                // Elapsed / total under the record (ring layouts only;
                // without a ring the side column's seek line shows them).
                if showProgressRing {
                    HStack(spacing: 6) {
                        Text(Theme.formatTime(shownFraction * song.duration))
                            .bold()
                            .foregroundColor(Theme.text)
                        Text("/")
                            .foregroundColor(Theme.textDim)
                        Text(Theme.formatTime(song.duration))
                            .foregroundColor(Theme.textDim)
                    }
                    .font(.caption)
                    .position(x: center.x, y: center.y + ringR + 18)
                }
            }
            .frame(width: geo.size.width, height: geo.size.height)
            .contentShape(Rectangle())
            .gesture(ringSeekGesture(center: center, radius: ringR))
        }
        .aspectRatio(1, contentMode: .fit)
        .onReceive(Timer.publish(every: 1.0 / 30.0, on: .main, in: .common).autoconnect()) { now in
            tick(to: now)
        }
        .onAppear {
            lastTick = Date()
            swing = swingTarget
        }
        .onChange(of: player.isPlaying) { _, _ in
            setSwing(swingTarget, duration: 0.6)
        }
        .onChange(of: forceTonearmParked) { _, _ in
            setSwing(swingTarget, duration: 0.6)
        }
        .onChange(of: song.id) { _, _ in
            // Lift the arm off the old record, then drop it onto the new
            // one at whatever state playback is in.
            if reduceMotion {
                swing = swingTarget
            } else {
                withAnimation(.easeInOut(duration: 0.26)) { swing = 0 }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.28) {
                    withAnimation(.easeInOut(duration: 0.6)) {
                        swing = swingTarget
                    }
                }
            }
        }
    }

    // MARK: - Spin with coast

    private func tick(to now: Date) {
        defer { lastTick = now }
        guard let last = lastTick else { return }
        let dt = min(now.timeIntervalSince(last), 0.1)
        let target = (player.isPlaying && !reduceMotion) ? Self.spinRate : 0
        if speed < target {
            speed = min(target, speed + 14 * dt)
        } else if speed > target {
            // Gentle deceleration: a playing disc coasts to a stop on pause
            // instead of freezing mid-turn.
            speed = max(target, speed - 8 * dt)
        }
        if speed > 0 {
            angle += speed * dt
            if angle >= 360 { angle.formTruncatingRemainder(dividingBy: 360) }
        }
    }

    // MARK: - Ring seek

    /// Point on a circle for an angle measured clockwise from 12 o'clock.
    private func point(center: CGPoint, radius: CGFloat, topDegrees: Double) -> CGPoint {
        let rad = topDegrees * .pi / 180
        return CGPoint(x: center.x + radius * CGFloat(sin(rad)),
                       y: center.y - radius * CGFloat(cos(rad)))
    }

    /// Converts a touch point to a ring fraction (0 at 12 o'clock,
    /// clockwise), or nil when the touch is far from the ring band.
    private func ringFraction(at location: CGPoint, center: CGPoint, radius: CGFloat) -> Double? {
        let dx = Double(location.x - center.x)
        let dy = Double(location.y - center.y)
        let dist = hypot(dx, dy)
        guard abs(dist - Double(radius)) <= 36 else { return nil }
        var deg = atan2(dx, -dy) * 180 / .pi
        if deg < 0 { deg += 360 }
        return deg / 360
    }

    /// Tap-target resolution, by distance from the record centre:
    /// the ring band (within 36pt of the ring radius, exactly the band
    /// `ringFraction` accepts) is seek-only and never toggles playback;
    /// strictly inside that band is the record body, where a short,
    /// unmoved touch toggles play/pause. The ring band overlaps the
    /// outer edge of the disc, and the ring wins there. There is no
    /// double-tap gesture on the disc, so a single tap is never delayed
    /// or stolen by one.
    private func isDiscBodyTap(at location: CGPoint, center: CGPoint, ringRadius: CGFloat) -> Bool {
        let dist = hypot(Double(location.x - center.x), Double(location.y - center.y))
        // With the ring shown, the body ends where the ring band begins.
        // With no ring (landscape), the whole disc body counts: the disc
        // radius is the ring radius minus the 13pt ring-to-disc gap.
        let limit = showProgressRing ? Double(ringRadius) - 36 : Double(ringRadius) - 13
        return dist <= limit
    }

    /// Toggles playback through the same action as the transport
    /// play/pause button, then flashes the resulting state's glyph.
    private func toggleWithFlash() {
        player.toggle()
        flashShowsPlay = player.isPlaying
        flashGeneration += 1
        let generation = flashGeneration
        if reduceMotion {
            flashOpacity = 1
        } else {
            withAnimation(.easeOut(duration: 0.12)) { flashOpacity = 1 }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
            guard generation == flashGeneration else { return }
            if reduceMotion {
                flashOpacity = 0
            } else {
                withAnimation(.easeIn(duration: 0.25)) { flashOpacity = 0 }
            }
        }
    }

    private func ringSeekGesture(center: CGPoint, radius: CGFloat) -> some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                if dragStart == nil {
                    dragStart = value.startLocation
                    dragStartDate = Date()
                    dragMoved = false
                }
                if hypot(value.location.x - value.startLocation.x,
                         value.location.y - value.startLocation.y) > 12 {
                    dragMoved = true
                }
                if showProgressRing,
                   let f = ringFraction(at: value.location, center: center, radius: radius) {
                    scrubFraction = f
                }
            }
            .onEnded { value in
                let start = dragStart ?? value.startLocation
                let startedAt = dragStartDate ?? Date()
                let wasScrubbing = scrubFraction != nil
                if showProgressRing,
                   let f = ringFraction(at: value.location, center: center, radius: radius)
                    ?? scrubFraction {
                    player.seek(to: f * song.duration)
                } else if !wasScrubbing, !dragMoved,
                          Date().timeIntervalSince(startedAt) < 0.6,
                          isDiscBodyTap(at: start, center: center, ringRadius: radius),
                          isDiscBodyTap(at: value.location, center: center, ringRadius: radius) {
                    toggleWithFlash()
                }
                scrubFraction = nil
                dragStart = nil
                dragStartDate = nil
                dragMoved = false
            }
    }

    // MARK: - Record pieces

    /// The rotating layer: the generated photoreal texture plus the
    /// centre label.
    private func record(diameter: CGFloat) -> some View {
        ZStack {
            Image(uiImage: Self.recordTexture())
                .resizable()
                .frame(width: diameter, height: diameter)
                .clipShape(Circle())

            // Centre label at a real vinyl label proportion.
            label(diameter: diameter * Self.labelFraction)
                .frame(width: diameter * Self.labelFraction,
                       height: diameter * Self.labelFraction)
        }
        .shadow(color: .black.opacity(0.55), radius: 24, x: 0, y: 14)
    }

    /// Fixed light above the rotating layer: two elongated light lobes
    /// and a soft top light that stay put while the record turns beneath
    /// them, masked to the groove annulus so the paper label stays matte
    /// (no gloss ever crosses the label circle), plus the bright metal
    /// platter rim.
    private func fixedLight(diameter: CGFloat) -> some View {
        ZStack {
            ZStack {
                Rectangle()
                    .fill(LinearGradient(
                        colors: [Color.clear, Color.white.opacity(0.14), Color.clear],
                        startPoint: .leading, endPoint: .trailing))
                    .frame(width: diameter * 0.40, height: diameter * 1.25)
                    .rotationEffect(.degrees(24))
                    .offset(x: -diameter * 0.16)
                Rectangle()
                    .fill(LinearGradient(
                        colors: [Color.clear, Color.white.opacity(0.10), Color.clear],
                        startPoint: .leading, endPoint: .trailing))
                    .frame(width: diameter * 0.26, height: diameter * 1.25)
                    .rotationEffect(.degrees(-32))
                    .offset(x: diameter * 0.22)
                // Soft top light, gone by 40% of the height.
                Rectangle()
                    .fill(LinearGradient(
                        gradient: Gradient(stops: [
                            .init(color: Color.white.opacity(0.05), location: 0),
                            .init(color: Color.clear, location: 0.4),
                        ]),
                        startPoint: .top, endPoint: .bottom))
                    .frame(width: diameter, height: diameter)
            }
            .frame(width: diameter, height: diameter)
            .mask {
                // Even-odd style annulus: disc minus the label circle,
                // via a white disc with the label knocked out to black
                // and read as luminance alpha.
                ZStack {
                    Circle().fill(Color.white)
                    Circle()
                        .fill(Color.black)
                        .frame(width: diameter * Self.labelFraction,
                               height: diameter * Self.labelFraction)
                }
                .frame(width: diameter, height: diameter)
                .compositingGroup()
                .luminanceToAlpha()
            }
        }
        .frame(width: diameter, height: diameter)
        .clipShape(Circle())
        .overlay {
            ZStack {
                // Metal lip: an angular sweep of light grays and white.
                Circle()
                    .strokeBorder(
                        AngularGradient(
                            gradient: Gradient(colors: [
                                Color(white: 0.72), Color(white: 1.0),
                                Color(white: 0.42), Color(white: 0.92),
                                Color(white: 0.58), Color(white: 0.72),
                            ]),
                            center: .center),
                        lineWidth: 2.5)
                // Hairline dark line just inside the lip.
                Circle()
                    .stroke(Color.black.opacity(0.55), lineWidth: 1)
                    .padding(3)
            }
        }
        .allowsHitTesting(false)
    }

    @ViewBuilder
    private func label(diameter: CGFloat) -> some View {
        if let art = song.artwork,
           let img = art.image(at: CGSize(width: 500, height: 500)) {
            Image(uiImage: img)
                .resizable()
                .aspectRatio(1, contentMode: .fill)
                .clipShape(Circle())
                .overlay(Circle().stroke(Color.white.opacity(0.15), lineWidth: 1))
        } else if song.remoteArtworkURL != nil {
            RemoteThumb(url: song.remoteArtworkURL, size: diameter, cornerRadius: diameter / 2)
                .aspectRatio(1, contentMode: .fill)
                .clipShape(Circle())
                .overlay(Circle().stroke(Color.white.opacity(0.15), lineWidth: 1))
        } else {
            fallbackLabel(diameter: diameter)
        }
    }

    /// Printed record label for tracks with no artwork (or artwork that
    /// failed to load): a solid deep emerald disc with the Sonariq name
    /// in small caps near the top and the track title and artist printed
    /// below the centre, like a real pressing. Never blank.
    private func fallbackLabel(diameter: CGFloat) -> some View {
        ZStack {
            Circle().fill(Color(white: 0.16))
            Circle()
                .stroke(Color.white.opacity(0.18), lineWidth: 1)
                .padding(diameter * 0.015)
            VStack(spacing: 0) {
                Text("SONARIQ")
                    .font(.system(size: diameter * 0.088, weight: .semibold))
                    .tracking(diameter * 0.012)
                    .foregroundColor(.white)
                    .lineLimit(1)
                    .padding(.top, diameter * 0.13)
                Spacer()
                VStack(spacing: diameter * 0.018) {
                    Text(song.title)
                        .font(.system(size: diameter * 0.072, weight: .semibold))
                        .foregroundColor(.white)
                    Text(song.artist)
                        .font(.system(size: diameter * 0.058))
                        .foregroundColor(.white.opacity(0.68))
                    // Microprint along the bottom of the label, like the
                    // speed/side stamp on a real pressing (straight tiny
                    // centred line — arc-set type is not clean in SwiftUI
                    // text layout).
                    Text("33 1/3 RPM · SIDE A")
                        .font(.system(size: diameter * 0.042, weight: .medium))
                        .tracking(diameter * 0.006)
                        .foregroundColor(.white.opacity(0.55))
                        .padding(.top, diameter * 0.03)
                }
                .lineLimit(1)
                .truncationMode(.tail)
                .frame(width: diameter * 0.78)
                .padding(.bottom, diameter * 0.13)
            }
            .frame(width: diameter, height: diameter)
        }
        .aspectRatio(1, contentMode: .fill)
        .clipShape(Circle())
    }

    // MARK: - Generated record texture

    /// The texture is artwork-independent, so it is rendered exactly once
    /// at 2048 x 2048 and reused for every track and every disc size (the
    /// view scales it). The cache is a static dictionary keyed by size
    /// bucket; with a single fixed render size there is one entry, keyed
    /// 2048. Chosen over per-size renders: one 2048 render is crisp at
    /// every on-screen disc size and never re-renders on rotation, resize
    /// or track change.
    private static var textureCache: [Int: UIImage] = [:]
    private static let textureRenderSize = 2048

    private static func recordTexture() -> UIImage {
        if let cached = textureCache[textureRenderSize] { return cached }
        let image = renderRecordTexture(size: CGFloat(textureRenderSize))
        textureCache[textureRenderSize] = image
        return image
    }

    /// Draws the record face: a near-black base, a fine groove field with
    /// deterministic loudness banding (alternating shiny and dull
    /// passages, like a real pressing), sparse lead-in rings at the edge,
    /// a dull dead-wax run-out before the label, wider track-separation
    /// bands with a bright lead-in ring each, two soft highlight arcs
    /// baked in at low alpha with faint spectral fringe companions, and a
    /// whisper of dust and hairline scratches (the fixed light layer adds
    /// the rest of the light, masked to the grooves).
    private static func renderRecordTexture(size: CGFloat) -> UIImage {
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: size, height: size))
        return renderer.image { context in
            let cg = context.cgContext
            let center = CGPoint(x: size / 2, y: size / 2)
            let radius = size / 2
            // Width scale relative to the old 1024 render, so line weights
            // stay proportionally identical at 2048.
            let s = size / 1024
            var rng = SeededRandom(seed: 0x5EED_1234)

            func circleRect(_ r: CGFloat) -> CGRect {
                CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)
            }

            // Near-black base.
            cg.setFillColor(UIColor(red: 0.03, green: 0.03, blue: 0.035, alpha: 1).cgColor)
            cg.fillEllipse(in: CGRect(x: 0, y: 0, width: size, height: size))

            // Dead wax: the run-out zone between the last groove and the
            // label (0.36R-0.46R) is duller than the groove field.
            let waxPath = CGMutablePath()
            waxPath.addEllipse(in: circleRect(0.46 * radius))
            waxPath.addEllipse(in: circleRect(0.36 * radius))
            cg.setFillColor(UIColor(white: 1, alpha: 0.02).cgColor)
            cg.addPath(waxPath)
            cg.fillPath(using: .evenOdd)

            // Loudness banding: 56 deterministic segments across the
            // groove band, each with a sheen multiplier (0.45-1.5). The
            // sampled sheen interpolates between segment centres, so it
            // is smooth across a few grooves at each boundary instead of
            // stepping. Spacing follows sheen (shiny passages sit
            // slightly wider, 0.85-1.35x), as on a real cut.
            let segmentCount = 56
            var segmentSheen: [Double] = []
            for _ in 0..<segmentCount {
                segmentSheen.append(0.45 + rng.next() * 1.05)
            }
            func sheenAt(_ t: Double) -> Double {
                let pos = min(max(t, 0), 1) * Double(segmentCount) - 0.5
                let i = Int(floor(pos))
                let f = pos - Double(i)
                let a = segmentSheen[min(max(i, 0), segmentCount - 1)]
                let b = segmentSheen[min(max(i + 1, 0), segmentCount - 1)]
                let smooth = f * f * (3 - 2 * f)
                return a + (b - a) * smooth
            }

            // Groove field: fine concentric strokes from the outer edge
            // (0.978R) to the run-out (0.46R), alpha driven by the local
            // band sheen plus a whisper of per-groove jitter.
            let grooveOuter = 0.978 * radius
            let grooveInner = 0.46 * radius
            var groove = grooveOuter
            while groove > grooveInner {
                let t = Double((grooveOuter - groove) / (grooveOuter - grooveInner))
                let sheen = sheenAt(t)
                let alpha = 0.05 * sheen + rng.next() * 0.012
                cg.setStrokeColor(UIColor(white: 1, alpha: alpha).cgColor)
                cg.setLineWidth(0.7 * s)
                cg.strokeEllipse(in: circleRect(groove))
                let spacing = 0.85 + (sheen - 0.45) / 1.05 * 0.5
                groove -= CGFloat(1.15 * spacing) * s
            }

            // Track-separation bands: wider darker gaps, each with one
            // brighter lead-in ring on its outer edge.
            for bandFraction: CGFloat in [0.53, 0.62, 0.71, 0.80, 0.88, 0.94] {
                let band = bandFraction * radius
                cg.setStrokeColor(UIColor(white: 0, alpha: 0.55).cgColor)
                cg.setLineWidth(7 * s)
                cg.strokeEllipse(in: circleRect(band))
                cg.setStrokeColor(UIColor(white: 1, alpha: 0.16).cgColor)
                cg.setLineWidth(1.4 * s)
                cg.strokeEllipse(in: circleRect(band + 5 * s))
            }

            // Lead-in: a few sparse, brighter, widely spaced rings in the
            // margin before the music starts (0.978R-0.998R).
            for leadFraction: CGFloat in [0.982, 0.988, 0.993, 0.997] {
                cg.setStrokeColor(UIColor(white: 1, alpha: 0.18).cgColor)
                cg.setLineWidth(1.2 * s)
                cg.strokeEllipse(in: circleRect(leadFraction * radius))
            }

            // Run-out rings in the dead wax.
            for runFraction: CGFloat in [0.40, 0.435] {
                cg.setStrokeColor(UIColor(white: 1, alpha: 0.10).cgColor)
                cg.setLineWidth(2.2 * s)
                cg.strokeEllipse(in: circleRect(runFraction * radius))
            }

            // Two soft highlight arcs baked into the grooves, each with
            // faint spectral fringe companions offset about 1.2 degrees
            // (red one side, blue the other, green centred), as light
            // splitting off a real groove wall.
            func arc(at arcRadius: CGFloat, from start: CGFloat,
                     to end: CGFloat, width: CGFloat,
                     color: UIColor) {
                cg.setStrokeColor(color.cgColor)
                cg.setLineWidth(width)
                cg.setLineCap(.round)
                cg.addArc(center: center, radius: arcRadius,
                          startAngle: start, endAngle: end, clockwise: false)
                cg.strokePath()
            }
            func highlightArc(at arcRadius: CGFloat, from start: CGFloat,
                              to end: CGFloat, width: CGFloat, alpha: CGFloat) {
                let fringe: CGFloat = 1.2 * .pi / 180
                arc(at: arcRadius, from: start - fringe, to: end - fringe,
                    width: width, color: UIColor(white: 1, alpha: 0.02))
                arc(at: arcRadius, from: start, to: end,
                    width: width, color: UIColor(white: 1, alpha: 0.015))
                arc(at: arcRadius, from: start + fringe, to: end + fringe,
                    width: width, color: UIColor(white: 1, alpha: 0.02))
                arc(at: arcRadius, from: start, to: end, width: width,
                    color: UIColor(white: 1, alpha: alpha))
            }
            highlightArc(at: 0.80 * radius, from: -2.4, to: -1.2,
                         width: 0.34 * radius, alpha: 0.05)
            highlightArc(at: 0.72 * radius, from: 0.9, to: 1.9,
                         width: 0.28 * radius, alpha: 0.07)

            // Dust: seeded specks scattered through the groove annulus,
            // near-invisible individually.
            for _ in 0..<500 {
                let angle = rng.next() * 2 * Double.pi
                let rr = (0.46 + 0.518 * sqrt(rng.next())) * Double(radius)
                let speck = CGFloat(0.8 + rng.next() * 1.6) * s
                let px = center.x + CGFloat(cos(angle) * rr)
                let py = center.y + CGFloat(sin(angle) * rr)
                cg.setFillColor(UIColor(white: 1,
                                        alpha: CGFloat(0.02 + rng.next() * 0.03)).cgColor)
                cg.fillEllipse(in: CGRect(x: px - speck / 2, y: py - speck / 2,
                                          width: speck, height: speck))
            }

            // Hairline scratches: a few short arcs following the grooves
            // and two radial hairlines, all barely there.
            for _ in 0..<8 {
                let rr = CGFloat(0.47 + rng.next() * 0.49) * radius
                let start = CGFloat(rng.next() * 2 * Double.pi)
                let length = CGFloat(0.05 + rng.next() * 0.25)
                arc(at: rr, from: start, to: start + length, width: 0.6 * s,
                    color: UIColor(white: 1, alpha: 0.03))
            }
            cg.setStrokeColor(UIColor(white: 1, alpha: 0.025).cgColor)
            cg.setLineWidth(0.6 * s)
            for _ in 0..<2 {
                let angle = CGFloat(rng.next() * 2 * Double.pi)
                let r1 = CGFloat(0.50 + rng.next() * 0.2) * radius
                let r2 = r1 + CGFloat(0.08 + rng.next() * 0.15) * radius
                cg.move(to: CGPoint(x: center.x + cos(angle) * r1,
                                    y: center.y + sin(angle) * r1))
                cg.addLine(to: CGPoint(x: center.x + cos(angle) * r2,
                                       y: center.y + sin(angle) * r2))
                cg.strokePath()
            }
        }
    }

    // MARK: - Tonearm

    /// Animates the swing state toward a target, honouring Reduce Motion.
    private func setSwing(_ target: Double, duration: Double) {
        if reduceMotion {
            swing = target
        } else {
            withAnimation(.easeInOut(duration: duration)) { swing = target }
        }
    }

    /// Groove radius for a playback fraction: the stylus starts at the
    /// outer groove (0.96R) and tracks to the inner groove (0.44R).
    private func grooveRadius(for fractionValue: Double, radius: CGFloat) -> CGFloat {
        radius * CGFloat(0.96 - 0.52 * min(max(fractionValue, 0), 1))
    }

    /// Arm direction (radians, y down) that puts the stylus tip exactly
    /// on a groove of radius `grooveR`, by the law of cosines. Of the two
    /// geometric solutions, the tip with the larger x is the real one for
    /// a top-right pivot.
    private func armAngle(pivot: CGPoint, center: CGPoint,
                          armLength: CGFloat, grooveRadius grooveR: CGFloat) -> Double {
        let dx = Double(center.x - pivot.x)
        let dy = Double(center.y - pivot.y)
        let d = hypot(dx, dy)
        let length = Double(armLength)
        let phi = atan2(dy, dx)
        let cosAlpha = (d * d + length * length - Double(grooveR) * Double(grooveR))
            / (2 * d * length)
        let alpha = acos(min(max(cosAlpha, -1), 1))
        let first = phi + alpha
        let second = phi - alpha
        let firstX = Double(pivot.x) + length * cos(first)
        let secondX = Double(pivot.x) + length * cos(second)
        return firstX >= secondX ? first : second
    }

    /// Parked arm direction: the progress-0 direction rotated 14 degrees
    /// to whichever side leaves the stylus tip farther from the centre,
    /// so the parked tip rests clear of the record.
    private func parkedAngle(pivot: CGPoint, center: CGPoint,
                             armLength: CGFloat, radius: CGFloat) -> Double {
        let base = armAngle(pivot: pivot, center: center, armLength: armLength,
                            grooveRadius: 0.96 * radius)
        let delta = 14 * Double.pi / 180
        func tipDistance(_ direction: Double) -> Double {
            let tipX = Double(pivot.x) + Double(armLength) * cos(direction)
            let tipY = Double(pivot.y) + Double(armLength) * sin(direction)
            return hypot(tipX - Double(center.x), tipY - Double(center.y))
        }
        return tipDistance(base + delta) >= tipDistance(base - delta)
            ? base + delta : base - delta
    }

    /// The tonearm overlay: pivot base with counterweight stub, arm tube,
    /// and headshell with cartridge at the stylus tip. The displayed
    /// angle blends the parked angle and the live groove angle by the
    /// swing state, so the arm follows the displayed fraction (playback,
    /// scrubbing and seeks alike) whenever it is swung in.
    private func tonearm(center: CGPoint, radius: CGFloat) -> some View {
        let pivot = CGPoint(x: center.x + 0.94 * radius,
                            y: center.y - 0.80 * radius)
        let armLength = 1.30 * radius
        let live = armAngle(pivot: pivot, center: center, armLength: armLength,
                            grooveRadius: grooveRadius(for: shownFraction, radius: radius))
        let parked = parkedAngle(pivot: pivot, center: center,
                                 armLength: armLength, radius: radius)
        let displayed = parked + (live - parked) * swing

        return Canvas { context, _ in
            let dir = CGVector(dx: CGFloat(cos(displayed)), dy: CGFloat(sin(displayed)))
            let tip = CGPoint(x: pivot.x + dir.dx * armLength,
                              y: pivot.y + dir.dy * armLength)
            let dark = Color(red: 0.09, green: 0.09, blue: 0.10)
            let metal = Color(white: 0.78)

            // Soft shadow of the whole arm on the record surface: the
            // same silhouette in flat black, slightly wider, offset
            // down-left. Drawn first so the arm sits on top of it; no
            // blur, just the one extra silhouette pass.
            let shadowOff = CGPoint(x: -0.014 * radius, y: 0.022 * radius)
            let shadowColor = Color.black.opacity(0.18)
            func sh(_ p: CGPoint) -> CGPoint {
                CGPoint(x: p.x + shadowOff.x, y: p.y + shadowOff.y)
            }
            let shadowStubEnd = sh(CGPoint(x: pivot.x - dir.dx * 0.24 * radius,
                                           y: pivot.y - dir.dy * 0.24 * radius))
            var shadowStub = Path()
            shadowStub.move(to: sh(pivot))
            shadowStub.addLine(to: shadowStubEnd)
            context.stroke(shadowStub, with: .color(shadowColor),
                           style: StrokeStyle(lineWidth: 0.10 * radius, lineCap: .round))
            context.fill(Path(ellipseIn: CGRect(
                x: shadowStubEnd.x - 0.085 * radius, y: shadowStubEnd.y - 0.085 * radius,
                width: 0.17 * radius, height: 0.17 * radius)), with: .color(shadowColor))
            var shadowTube = Path()
            shadowTube.move(to: sh(pivot))
            shadowTube.addLine(to: sh(tip))
            context.stroke(shadowTube, with: .color(shadowColor),
                           style: StrokeStyle(lineWidth: 0.06 * radius, lineCap: .round))
            context.fill(Path(ellipseIn: CGRect(
                x: sh(pivot).x - 0.12 * radius, y: sh(pivot).y - 0.12 * radius,
                width: 0.24 * radius, height: 0.24 * radius)), with: .color(shadowColor))
            let shadowHeadAngle = displayed + 18 * Double.pi / 180
            let shadowHeadDir = CGVector(dx: CGFloat(cos(shadowHeadAngle)),
                                         dy: CGFloat(sin(shadowHeadAngle)))
            let shadowHeadPerp = CGVector(dx: -shadowHeadDir.dy, dy: shadowHeadDir.dx)
            let shadowHalf = 0.048 * radius
            let shadowTip = sh(tip)
            let shadowBack = sh(CGPoint(x: tip.x - shadowHeadDir.dx * 0.20 * radius,
                                        y: tip.y - shadowHeadDir.dy * 0.20 * radius))
            var shadowShell = Path()
            shadowShell.move(to: CGPoint(x: shadowTip.x + shadowHeadPerp.dx * shadowHalf,
                                         y: shadowTip.y + shadowHeadPerp.dy * shadowHalf))
            shadowShell.addLine(to: CGPoint(x: shadowTip.x - shadowHeadPerp.dx * shadowHalf,
                                            y: shadowTip.y - shadowHeadPerp.dy * shadowHalf))
            shadowShell.addLine(to: CGPoint(x: shadowBack.x - shadowHeadPerp.dx * shadowHalf * 0.8,
                                            y: shadowBack.y - shadowHeadPerp.dy * shadowHalf * 0.8))
            shadowShell.addLine(to: CGPoint(x: shadowBack.x + shadowHeadPerp.dx * shadowHalf * 0.8,
                                            y: shadowBack.y + shadowHeadPerp.dy * shadowHalf * 0.8))
            shadowShell.closeSubpath()
            context.fill(shadowShell, with: .color(shadowColor))

            // Counterweight stub behind the pivot, with its weight disc.
            let stubEnd = CGPoint(x: pivot.x - dir.dx * 0.24 * radius,
                                  y: pivot.y - dir.dy * 0.24 * radius)
            var stub = Path()
            stub.move(to: pivot)
            stub.addLine(to: stubEnd)
            context.stroke(stub, with: .color(dark),
                           style: StrokeStyle(lineWidth: 0.085 * radius, lineCap: .round))
            context.fill(Path(ellipseIn: CGRect(
                x: stubEnd.x - 0.075 * radius, y: stubEnd.y - 0.075 * radius,
                width: 0.15 * radius, height: 0.15 * radius)), with: .color(dark))
            context.stroke(Path(ellipseIn: CGRect(
                x: stubEnd.x - 0.075 * radius, y: stubEnd.y - 0.075 * radius,
                width: 0.15 * radius, height: 0.15 * radius)),
                with: .color(metal.opacity(0.5)), lineWidth: 1)

            // Arm tube, with a lighter highlight line along it.
            var tube = Path()
            tube.move(to: pivot)
            tube.addLine(to: tip)
            context.stroke(tube, with: .color(dark),
                           style: StrokeStyle(lineWidth: 0.045 * radius, lineCap: .round))
            let perp = CGVector(dx: -dir.dy, dy: dir.dx)
            var highlight = Path()
            highlight.move(to: CGPoint(x: pivot.x + perp.dx * 0.012 * radius,
                                       y: pivot.y + perp.dy * 0.012 * radius))
            highlight.addLine(to: CGPoint(x: tip.x + perp.dx * 0.012 * radius,
                                          y: tip.y + perp.dy * 0.012 * radius))
            context.stroke(highlight, with: .color(Color.white.opacity(0.28)),
                           style: StrokeStyle(lineWidth: 0.012 * radius, lineCap: .round))

            // Pivot base: dark filled disc, metallic ring, centre cap.
            let baseRect = CGRect(x: pivot.x - 0.11 * radius, y: pivot.y - 0.11 * radius,
                                  width: 0.22 * radius, height: 0.22 * radius)
            context.fill(Path(ellipseIn: baseRect), with: .color(dark))
            context.stroke(Path(ellipseIn: baseRect), with: .color(metal),
                           lineWidth: max(1.5, 0.012 * radius))
            context.fill(Path(ellipseIn: CGRect(
                x: pivot.x - 0.045 * radius, y: pivot.y - 0.045 * radius,
                width: 0.09 * radius, height: 0.09 * radius)), with: .color(metal))

            // Headshell at the tip: a small angled quad rotated to the
            // arm angle plus the standard headshell offset, with two
            // silver screws and the stylus nub at the groove point.
            let headAngle = displayed + 18 * Double.pi / 180
            let headDir = CGVector(dx: CGFloat(cos(headAngle)), dy: CGFloat(sin(headAngle)))
            let headPerp = CGVector(dx: -headDir.dy, dy: headDir.dx)
            let halfWidth = 0.038 * radius
            let back = CGPoint(x: tip.x - headDir.dx * 0.20 * radius,
                               y: tip.y - headDir.dy * 0.20 * radius)
            var shell = Path()
            shell.move(to: CGPoint(x: tip.x + headPerp.dx * halfWidth,
                                   y: tip.y + headPerp.dy * halfWidth))
            shell.addLine(to: CGPoint(x: tip.x - headPerp.dx * halfWidth,
                                      y: tip.y - headPerp.dy * halfWidth))
            shell.addLine(to: CGPoint(x: back.x - headPerp.dx * halfWidth * 0.8,
                                      y: back.y - headPerp.dy * halfWidth * 0.8))
            shell.addLine(to: CGPoint(x: back.x + headPerp.dx * halfWidth * 0.8,
                                      y: back.y + headPerp.dy * halfWidth * 0.8))
            shell.closeSubpath()
            context.fill(shell, with: .color(Color(red: 0.13, green: 0.13, blue: 0.14)))
            context.stroke(shell, with: .color(metal.opacity(0.6)), lineWidth: 1)
            for backOff: CGFloat in [0.06, 0.12] {
                let dot = CGPoint(x: tip.x - headDir.dx * backOff * radius,
                                  y: tip.y - headDir.dy * backOff * radius)
                context.fill(Path(ellipseIn: CGRect(
                    x: dot.x - 0.011 * radius, y: dot.y - 0.011 * radius,
                    width: 0.022 * radius, height: 0.022 * radius)), with: .color(metal))
            }
            // Stylus nub at the groove point.
            context.fill(Path(ellipseIn: CGRect(
                x: tip.x - 0.014 * radius, y: tip.y - 0.014 * radius,
                width: 0.028 * radius, height: 0.028 * radius)), with: .color(metal))
        }
    }
}

/// Deterministic pseudo-random source for the groove sheen, so the
/// generated texture is identical on every render.
private struct SeededRandom {
    var state: UInt64

    init(seed: UInt64) { state = seed }

    /// Next value in [0, 1).
    mutating func next() -> Double {
        state = state &* 6364136223846793005 &+ 1442695040888963407
        return Double((state >> 33) & 0x7FFF_FFFF) / Double(0x8000_0000)
    }
}
