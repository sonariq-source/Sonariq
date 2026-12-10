import Foundation

enum TransitionStyle: String { case blend, beatmatchBlend, cut, echoOut, filterSweep, bassSwap, dropSwap }
enum TransitionTier { case beatmatched, djAssisted, plainCrossfade }
struct TransitionPlan {
    let style: TransitionStyle
    let tier: TransitionTier
    let fadeDuration: Double   // overlap seconds; ~0.05 for cut/dropSwap
    let outStartTime: Double   // outgoing-track time at which the transition begins
    let inStartTime: Double    // offset into the incoming track to start from
    let tempoRatio: Double     // rate for the incoming deck during overlap (1 = none)
    let reasons: [String]
}

enum TransitionPlanner {
    // Policy constants mirroring the Android app.
    static let minBeatmatchConfidence: Double = 0.55
    static let minDJConfidence: Double = 0.2
    static let minValidBpm: Double = 40
    static let maxValidBpm: Double = 220
    static let maxTransparentStretch: Double = 0.04
    static let maxSpeedUpStretch: Double = 0.10
    static let vocalActiveThreshold: Double = 0.6
    static let maxDiscardedMusic: Double = 12

    static func plan(outgoing: TrackAnalysis?, incoming: TrackAnalysis?, crossfadeSeconds: Double) -> TransitionPlan {
        let fadeRequested = max(0, crossfadeSeconds)

        func clamped(_ plan: TransitionPlan, outgoing: TrackAnalysis?) -> TransitionPlan {
            var outStart = max(0, plan.outStartTime)
            let inStart = max(0, plan.inStartTime)
            if let out = outgoing, out.contentEndTime > 0 {
                if outStart + plan.fadeDuration > out.contentEndTime + 2 {
                    outStart = max(0, out.contentEndTime + 2 - plan.fadeDuration)
                }
            }
            if outStart == plan.outStartTime && inStart == plan.inStartTime {
                return plan
            }
            return TransitionPlan(
                style: plan.style,
                tier: plan.tier,
                fadeDuration: plan.fadeDuration,
                outStartTime: outStart,
                inStartTime: inStart,
                tempoRatio: plan.tempoRatio,
                reasons: plan.reasons
            )
        }

        // Plain crossfade when either side is missing or unusable.
        guard let out = outgoing, let inc = incoming, out.isUsable, inc.isUsable,
              out.bpm >= minValidBpm, out.bpm <= maxValidBpm,
              inc.bpm >= minValidBpm, inc.bpm <= maxValidBpm else {
            let outEnd = outgoing?.contentEndTime ?? outgoing?.duration ?? 0
            let outStart = outgoing == nil ? 0 : max(0, outEnd - fadeRequested)
            let plan = TransitionPlan(
                style: .blend,
                tier: .plainCrossfade,
                fadeDuration: fadeRequested,
                outStartTime: outStart,
                inStartTime: incoming?.audibleStartTime ?? 0,
                tempoRatio: 1,
                reasons: ["analysis missing or unusable, using plain crossfade"]
            )
            return clamped(plan, outgoing: outgoing)
        }

        // Octave-fold the incoming bpm toward the outgoing bpm.
        var foldedIn = inc.bpm
        if out.bpm > 0 {
            while foldedIn / out.bpm < 0.67 { foldedIn *= 2.0 }
            while foldedIn / out.bpm > 1.5 { foldedIn /= 2.0 }
        }
        let stretchRatio = out.bpm > 0 ? foldedIn / out.bpm : 1
        let deviation = abs(stretchRatio - 1)
        let speedUpNeeded = foldedIn < out.bpm ? (out.bpm / foldedIn - 1) : 0
        let speedUpOnly = foldedIn < out.bpm && speedUpNeeded <= maxSpeedUpStretch

        let outAudible = out.audibleStartTime ?? 0
        let incAudible = inc.audibleStartTime ?? 0

        // Beatmatched tier.
        if out.beatConfidence >= minBeatmatchConfidence,
           inc.beatConfidence >= minBeatmatchConfidence,
           deviation <= maxTransparentStretch || speedUpOnly {
            let beat = out.beatInterval > 0 ? out.beatInterval : 60.0 / out.bpm
            var fade = fadeRequested
            var reasons: [String] = ["beat confidence high enough for beatmatching"]
            if beat > 0 {
                let beats = (fadeRequested / beat).rounded()
                let clampedBeats = min(16.0, max(4.0, beats))
                fade = clampedBeats * beat
                if fade > 12 { fade = 12 }
                reasons.append("fade quantised to a whole number of beats")
            }
            if speedUpOnly && deviation > maxTransparentStretch {
                reasons.append("incoming track sped up within the allowed stretch")
            }
            let outStart = max(outAudible, out.mixOutTime - fade)
            let plan = TransitionPlan(
                style: .beatmatchBlend,
                tier: .beatmatched,
                fadeDuration: fade,
                outStartTime: outStart,
                inStartTime: inc.mixInTime,
                tempoRatio: foldedIn > 0 ? out.bpm / foldedIn : 1,
                reasons: reasons
            )
            return clamped(plan, outgoing: out)
        }

        // DJ-assisted tier.
        if out.beatConfidence >= minDJConfidence, inc.beatConfidence >= minDJConfidence {
            var reasons: [String] = []
            if out.beatConfidence < minBeatmatchConfidence || inc.beatConfidence < minBeatmatchConfidence {
                reasons.append("beat confidence too low for beatmatching")
            } else {
                reasons.append("tempo stretch too large for beatmatching")
            }

            // 1. Drop swap.
            let dropCandidate = inc.mixInCandidates.first(where: {
                ($0.type == "intro_drop" || $0.type == "main_drop") && $0.score >= 0.6
            })
            if let drop = dropCandidate, out.outroStartTime > 0 {
                reasons.append("incoming drop candidate available for a drop swap")
                let plan = TransitionPlan(
                    style: .dropSwap,
                    tier: .djAssisted,
                    fadeDuration: 0.05,
                    outStartTime: out.mixOutTime,
                    inStartTime: drop.time,
                    tempoRatio: 1,
                    reasons: reasons
                )
                return clamped(plan, outgoing: out)
            }

            // 2. Filter sweep on a vocal clash.
            let outVocal = meanVocal(out, near: out.mixOutTime)
            let inVocal = meanVocal(inc, near: inc.mixInTime)
            if outVocal >= vocalActiveThreshold, inVocal >= vocalActiveThreshold {
                let fade = min(fadeRequested, 12)
                reasons.append("vocals active on both tracks, using a filter sweep")
                let plan = TransitionPlan(
                    style: .filterSweep,
                    tier: .djAssisted,
                    fadeDuration: fade,
                    outStartTime: max(0, out.mixOutTime - fade),
                    inStartTime: inc.mixInTime,
                    tempoRatio: 1,
                    reasons: reasons
                )
                return clamped(plan, outgoing: out)
            }

            // 3. Bass swap.
            if !out.lowEnergyCurve.isEmpty, !inc.lowEnergyCurve.isEmpty {
                let fade = min(fadeRequested, 12)
                reasons.append("low energy data available, using a bass swap")
                let plan = TransitionPlan(
                    style: .bassSwap,
                    tier: .djAssisted,
                    fadeDuration: fade,
                    outStartTime: max(0, out.mixOutTime - fade),
                    inStartTime: inc.mixInTime,
                    tempoRatio: 1,
                    reasons: reasons
                )
                return clamped(plan, outgoing: out)
            }

            // 4. Echo out.
            let outroLength = out.contentEndTime - out.outroStartTime
            if outroLength >= 6, fadeRequested >= 6 {
                reasons.append("long outro available, using an echo out")
                let plan = TransitionPlan(
                    style: .echoOut,
                    tier: .djAssisted,
                    fadeDuration: fadeRequested,
                    outStartTime: max(0, out.mixOutTime - fadeRequested),
                    inStartTime: inc.mixInTime,
                    tempoRatio: 1,
                    reasons: reasons
                )
                return clamped(plan, outgoing: out)
            }

            // 5. Cut.
            if fadeRequested <= 1.5 {
                let anchor = out.phraseBoundaries.filter { $0 <= out.mixOutTime }.last ?? out.mixOutTime
                reasons.append("short crossfade requested, using a cut on a phrase boundary")
                let plan = TransitionPlan(
                    style: .cut,
                    tier: .djAssisted,
                    fadeDuration: 0.05,
                    outStartTime: anchor,
                    inStartTime: inc.mixInTime,
                    tempoRatio: 1,
                    reasons: reasons
                )
                return clamped(plan, outgoing: out)
            }

            // 6. Default DJ-assisted blend.
            reasons.append("using a blend with beat-quantised anchors")
            let plan = TransitionPlan(
                style: .blend,
                tier: .djAssisted,
                fadeDuration: fadeRequested,
                outStartTime: max(0, out.mixOutTime - fadeRequested),
                inStartTime: inc.mixInTime,
                tempoRatio: 1,
                reasons: reasons
            )
            return clamped(plan, outgoing: out)
        }

        // Plain crossfade with analysed anchors.
        let plan = TransitionPlan(
            style: .blend,
            tier: .plainCrossfade,
            fadeDuration: fadeRequested,
            outStartTime: max(0, out.contentEndTime - fadeRequested),
            inStartTime: incAudible,
            tempoRatio: 1,
            reasons: ["beat confidence too low for beatmatching", "beat confidence too low for DJ assistance"]
        )
        return clamped(plan, outgoing: out)
    }

    static func meanVocal(_ analysis: TrackAnalysis, near time: Double) -> Double {
        let mask = analysis.vocalActivityMask
        if mask.isEmpty { return 0 }
        if analysis.energyCurve.count == mask.count, !analysis.energyCurve.isEmpty {
            var sum: Double = 0
            var count: Double = 0
            for i in 0..<mask.count {
                if abs(analysis.energyCurve[i].time - time) <= 2.0 {
                    sum += mask[i]
                    count += 1
                }
            }
            return count > 0 ? sum / count : 0
        }
        // Fallback: mask samples are spaced about 0.5s apart.
        let centre = Int(time / 0.5)
        var sum: Double = 0
        var count: Double = 0
        for i in (centre - 4)...(centre + 4) {
            if i >= 0 && i < mask.count {
                sum += mask[i]
                count += 1
            }
        }
        return count > 0 ? sum / count : 0
    }
}
