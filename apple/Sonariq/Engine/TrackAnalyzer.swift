import Foundation
import AVFoundation

enum AnalysisStore {
    static func sanitized(_ trackId: String) -> String {
        var result = ""
        result.reserveCapacity(trackId.count)
        for ch in trackId {
            if ch.isLetter || ch.isNumber || ch == "-" || ch == "_" {
                result.append(ch)
            } else {
                result.append("_")
            }
        }
        if result.isEmpty { result = "unknown" }
        return result
    }

    static func directoryURL() -> URL? {
        guard let caches = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first else {
            return nil
        }
        let dir = caches.appendingPathComponent("sonariq-analysis", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true, attributes: nil)
        return dir
    }

    static func fileURL(trackId: String) -> URL? {
        return directoryURL()?.appendingPathComponent(sanitized(trackId) + ".json")
    }

    static func load(trackId: String) -> TrackAnalysis? {
        guard let url = fileURL(trackId: trackId),
              let data = try? Data(contentsOf: url) else {
            return nil
        }
        let decoder = JSONDecoder()
        return try? decoder.decode(TrackAnalysis.self, from: data)
    }

    static func save(_ a: TrackAnalysis) {
        guard let url = fileURL(trackId: a.trackId) else { return }
        let encoder = JSONEncoder()
        if let data = try? encoder.encode(a) {
            try? data.write(to: url, options: [.atomic])
        }
    }
}

enum TrackAnalyzer {

    static func analyze(fileURL: URL, trackId: String) async -> TrackAnalysis {
        if let cached = AnalysisStore.load(trackId: trackId) {
            // Any saved record is returned: a usable record has duration > 0,
            // and a failed decode is saved with bpm == 0 and status "ready"
            // so that a bad file is not retried forever.
            if cached.trackId == trackId && cached.status == "ready" {
                if cached.duration > 0 || cached.bpm == 0 {
                    return cached
                }
            }
        }

        var failure = TrackAnalysis()
        failure.status = "ready"
        failure.trackId = trackId
        failure.duration = 0
        failure.bpm = 0

        let file: AVAudioFile
        do {
            file = try AVAudioFile(forReading: fileURL)
        } catch {
            AnalysisStore.save(failure)
            return failure
        }

        let format = file.processingFormat
        let sampleRate = format.sampleRate
        let channelCount = Int(format.channelCount)
        guard sampleRate > 0, channelCount > 0, file.length > 0 else {
            AnalysisStore.save(failure)
            return failure
        }

        let totalDuration = Double(file.length) / sampleRate
        let maxDuration: Double = 15.0 * 60.0
        let analysedDuration = min(totalDuration, maxDuration)
        let maxFrames = Int64(analysedDuration * sampleRate)

        // One-pole lowpass coefficients.
        func lowpassAlpha(cutoff: Double) -> Double {
            let x = 2.0 * Double.pi * cutoff / sampleRate
            return x / (1.0 + x)
        }
        let alpha150 = lowpassAlpha(cutoff: 150.0)
        let alpha300 = lowpassAlpha(cutoff: 300.0)
        let alpha3400 = lowpassAlpha(cutoff: 3400.0)

        var lp150State: Double = 0
        var lp300State: Double = 0
        var lp3400State: Double = 0

        let hopSize = 1024
        let hopDuration = Double(hopSize) / sampleRate

        var hopTotal: [Double] = []
        var hopLow: [Double] = []
        var hopVocal: [Double] = []
        // Rough capacity estimate to avoid repeated growth.
        hopTotal.reserveCapacity(Int(analysedDuration / hopDuration) + 2)
        hopLow.reserveCapacity(Int(analysedDuration / hopDuration) + 2)
        hopVocal.reserveCapacity(Int(analysedDuration / hopDuration) + 2)

        var hopSumSq: Double = 0
        var hopSumSqLow: Double = 0
        var hopSumSqVocal: Double = 0
        var hopCount = 0

        let bufferCapacity: AVAudioFrameCount = 65536
        guard let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: bufferCapacity) else {
            AnalysisStore.save(failure)
            return failure
        }

        var framesRead: Int64 = 0
        var decodeFailed = false

        while framesRead < maxFrames {
            do {
                try file.read(into: buffer)
            } catch {
                decodeFailed = true
                break
            }
            let frameLength = Int(buffer.frameLength)
            if frameLength == 0 { break }
            guard let channelData = buffer.floatChannelData else {
                decodeFailed = true
                break
            }
            let framesToUse = min(frameLength, Int(maxFrames - framesRead))
            for i in 0..<framesToUse {
                var mono: Double = 0
                for ch in 0..<channelCount {
                    mono += Double(channelData[ch][i])
                }
                mono /= Double(channelCount)

                lp150State += alpha150 * (mono - lp150State)
                lp300State += alpha300 * (mono - lp300State)
                lp3400State += alpha3400 * (mono - lp3400State)
                let band = lp3400State - lp300State

                hopSumSq += mono * mono
                hopSumSqLow += lp150State * lp150State
                hopSumSqVocal += band * band
                hopCount += 1

                if hopCount >= hopSize {
                    let n = Double(hopSize)
                    hopTotal.append(hopSumSq / n)
                    hopLow.append(hopSumSqLow / n)
                    hopVocal.append(hopSumSqVocal / n)
                    hopSumSq = 0
                    hopSumSqLow = 0
                    hopSumSqVocal = 0
                    hopCount = 0
                }
            }
            framesRead += Int64(frameLength)
            if frameLength < Int(bufferCapacity) {
                // End of file reached on a short read.
                if framesRead >= file.length { break }
            }
        }

        if hopCount > 0 {
            let n = Double(hopCount)
            hopTotal.append(hopSumSq / n)
            hopLow.append(hopSumSqLow / n)
            hopVocal.append(hopSumSqVocal / n)
        }

        if decodeFailed || hopTotal.isEmpty {
            AnalysisStore.save(failure)
            return failure
        }

        // MARK: - Energy curves at ~0.5s spacing

        let hopsPerWindow = max(1, Int((0.5 / hopDuration).rounded()))
        let windowCount = (hopTotal.count + hopsPerWindow - 1) / hopsPerWindow

        var energyCurve: [EnergySample] = []
        var lowEnergyCurve: [EnergySample] = []
        var rawVocalShare: [Double] = []
        energyCurve.reserveCapacity(windowCount)
        lowEnergyCurve.reserveCapacity(windowCount)
        rawVocalShare.reserveCapacity(windowCount)

        let eps = 1e-12
        for w in 0..<windowCount {
            let start = w * hopsPerWindow
            let end = min(start + hopsPerWindow, hopTotal.count)
            if start >= end { break }
            var sumTotal: Double = 0
            var sumLow: Double = 0
            var sumVocal: Double = 0
            for i in start..<end {
                sumTotal += hopTotal[i]
                sumLow += hopLow[i]
                sumVocal += hopVocal[i]
            }
            let count = Double(end - start)
            let meanTotal = sumTotal / count
            let meanLow = sumLow / count
            let meanVocal = sumVocal / count
            let centreHop = Double(start) + Double(end - start) / 2.0
            let time = centreHop * hopDuration
            energyCurve.append(EnergySample(time: time, energy: meanTotal))
            lowEnergyCurve.append(EnergySample(time: time, energy: meanLow))
            let share = min(1.0, max(0.0, meanVocal / max(meanTotal, eps)))
            rawVocalShare.append(share)
        }

        // Smooth the vocal share over 3 samples.
        var vocalEnvelope: [Double] = []
        vocalEnvelope.reserveCapacity(rawVocalShare.count)
        for i in 0..<rawVocalShare.count {
            var sum: Double = 0
            var count: Double = 0
            for j in (i - 1)...(i + 1) {
                if j >= 0 && j < rawVocalShare.count {
                    sum += rawVocalShare[j]
                    count += 1
                }
            }
            vocalEnvelope.append(count > 0 ? sum / count : 0)
        }
        let vocalActivityMask = vocalEnvelope

        // MARK: - Audible region

        func percentile(_ values: [Double], _ p: Double) -> Double {
            if values.isEmpty { return 0 }
            let sorted = values.sorted()
            let idx = min(sorted.count - 1, max(0, Int((p * Double(sorted.count)).rounded(.down))))
            return sorted[idx]
        }

        let energies = energyCurve.map { $0.energy }
        let reference = percentile(energies, 0.85)
        let threshold = 0.1 * reference

        var audibleStart: Double = 0
        var audibleStartIndex = 0
        var contentEnd: Double = analysedDuration
        var contentEndIndex = max(0, energyCurve.count - 1)

        if reference > 0, let firstIdx = energyCurve.firstIndex(where: { $0.energy >= threshold }) {
            audibleStartIndex = firstIdx
            audibleStart = energyCurve[firstIdx].time
        }
        if reference > 0, let lastIdx = energyCurve.lastIndex(where: { $0.energy >= threshold }) {
            contentEndIndex = lastIdx
            contentEnd = energyCurve[lastIdx].time + 0.5
        }
        if contentEnd > analysedDuration { contentEnd = analysedDuration }
        if contentEnd < audibleStart { contentEnd = audibleStart }

        // Vocal probability: mean vocal share across the audible region.
        var vocalProbability: Double = 0
        if contentEndIndex >= audibleStartIndex && !vocalEnvelope.isEmpty {
            var sum: Double = 0
            var count: Double = 0
            let lo = max(0, audibleStartIndex)
            let hi = min(vocalEnvelope.count - 1, contentEndIndex)
            if hi >= lo {
                for i in lo...hi {
                    sum += vocalEnvelope[i]
                    count += 1
                }
            }
            vocalProbability = count > 0 ? sum / count : 0
        }

        // Loudness estimate: integrated RMS over the audible region,
        // converted to dBFS, then offset by -3 dB as an LUFS estimate.
        var loudnessLufs: Double = 0
        do {
            let startHop = audibleStartIndex * hopsPerWindow
            let endHop = min(hopTotal.count, (contentEndIndex + 1) * hopsPerWindow)
            if endHop > startHop {
                var sum: Double = 0
                for i in startHop..<endHop { sum += hopTotal[i] }
                let meanEnergy = sum / Double(endHop - startHop)
                let rms = meanEnergy > 0 ? sqrt(meanEnergy) : 0
                if rms > 0 {
                    loudnessLufs = 20.0 * log10(rms) - 3.0
                }
            }
        }

        // MARK: - Onset envelope and tempo

        var onset: [Double] = []
        onset.reserveCapacity(hopTotal.count)
        for i in 0..<hopTotal.count {
            if i == 0 {
                onset.append(0)
            } else {
                onset.append(max(0, hopTotal[i] - hopTotal[i - 1]))
            }
        }

        var bpm: Double = 0
        var beatInterval: Double = 0
        var beatConfidence: Double = 0

        let minLag = max(1, Int((60.0 / 220.0) / hopDuration))
        let maxLag = max(minLag + 1, Int((60.0 / 40.0) / hopDuration))
        if onset.count > maxLag + 1 {
            var autocorr: [Double] = []
            autocorr.reserveCapacity(maxLag - minLag + 1)
            var bestValue: Double = -1
            var bestLag = minLag
            var sumCorr: Double = 0
            for lag in minLag...maxLag {
                var sum: Double = 0
                let limit = onset.count - lag
                if limit <= 0 {
                    autocorr.append(0)
                    continue
                }
                for i in 0..<limit {
                    sum += onset[i] * onset[i + lag]
                }
                sum /= Double(limit)
                autocorr.append(sum)
                sumCorr += sum
                if sum > bestValue {
                    bestValue = sum
                    bestLag = lag
                }
            }
            let meanCorr = autocorr.isEmpty ? 0 : sumCorr / Double(autocorr.count)
            if bestValue > 0 {
                var rawBpm = 60.0 / (Double(bestLag) * hopDuration)
                while rawBpm < 70.0 { rawBpm *= 2.0 }
                while rawBpm > 180.0 { rawBpm /= 2.0 }
                bpm = rawBpm
                beatConfidence = min(1.0, max(0.0, bestValue / (meanCorr + bestValue)))
            }
        }
        if bpm > 0 {
            beatInterval = 60.0 / bpm
        }

        // MARK: - First beat, downbeats, phrases

        var firstBeat: Double = 0
        if beatInterval > 0 {
            var bestScore: Double = -1
            var bestOffset: Double = 0
            var offset = 0.0
            while offset < beatInterval {
                var score: Double = 0
                for k in 0..<32 {
                    let t = offset + Double(k) * beatInterval
                    let idx = Int(t / hopDuration)
                    if idx >= 0 && idx < onset.count {
                        score += onset[idx]
                    }
                }
                if score > bestScore {
                    bestScore = score
                    bestOffset = offset
                }
                offset += hopDuration
            }
            firstBeat = bestOffset
        }

        var downbeats: [Double] = []
        var phraseBoundaries: [Double] = []
        if beatInterval > 0 {
            var t = firstBeat
            // Advance to the first grid point at or after the audible start.
            while t < audibleStart { t += beatInterval }
            // Downbeats every 4 beats, phrases every 8 beats, counted from
            // firstBeat so both grids stay aligned with it.
            let startK: Int = {
                if firstBeat >= audibleStart { return 0 }
                return Int(((audibleStart - firstBeat) / beatInterval).rounded(.up))
            }()
            var k = startK
            while true {
                let gridTime = firstBeat + Double(k) * beatInterval
                if gridTime > contentEnd { break }
                if k % 4 == 0 && gridTime >= audibleStart {
                    downbeats.append(gridTime)
                }
                if k % 8 == 0 && gridTime >= audibleStart {
                    phraseBoundaries.append(gridTime)
                }
                k += 1
            }
            _ = t
        }

        // MARK: - Intro / outro

        var outroStart = contentEnd
        if reference > 0 {
            let outroThreshold = 0.35 * reference
            let searchStart = max(audibleStart, contentEnd - 45.0)
            var candidate = contentEnd
            var i = contentEndIndex
            while i >= 0 {
                let sample = energyCurve[i]
                if sample.time < searchStart { break }
                if sample.energy < outroThreshold {
                    candidate = sample.time
                    i -= 1
                } else {
                    break
                }
            }
            outroStart = candidate
        }

        var introEnd = audibleStart + 4.0
        if let boundary = phraseBoundaries.first(where: { $0 >= audibleStart + 2.0 }) {
            introEnd = boundary
        }
        if introEnd > contentEnd { introEnd = contentEnd }

        // MARK: - Mix candidates

        func energyPercentile(atTime time: Double) -> Double {
            if energies.isEmpty { return 0 }
            guard let idx = energyCurve.firstIndex(where: { $0.time >= time }) else { return 1.0 }
            let value = energyCurve[idx].energy
            let below = energies.filter { $0 < value }.count
            return Double(below) / Double(energies.count)
        }

        func meanEnergy(from: Double, to: Double) -> Double {
            var sum: Double = 0
            var count: Double = 0
            for sample in energyCurve {
                if sample.time >= from && sample.time < to {
                    sum += sample.energy
                    count += 1
                }
            }
            return count > 0 ? sum / count : 0
        }

        var mixInCandidates: [MixCandidate] = []
        let inPhraseLimit = analysedDuration * 0.4
        for boundary in phraseBoundaries where boundary <= inPhraseLimit {
            let score = 0.4 + 0.3 * energyPercentile(atTime: boundary)
            mixInCandidates.append(MixCandidate(time: boundary, score: min(1.0, score), type: "phrase"))
        }

        var introDropCandidate: MixCandidate? = nil
        do {
            let limit = analysedDuration * 0.3
            var bestRatio: Double = 1.0
            var bestTime: Double = 0
            for sample in energyCurve where sample.time <= limit {
                let prev = meanEnergy(from: sample.time - 1.0, to: sample.time)
                let next = meanEnergy(from: sample.time, to: sample.time + 1.0)
                if prev > eps {
                    let ratio = next / prev
                    if ratio > bestRatio {
                        bestRatio = ratio
                        bestTime = sample.time
                    }
                }
            }
            if bestRatio > 1.0 {
                let score = min(1.0, max(0.0, (bestRatio - 1.0) / 2.0))
                introDropCandidate = MixCandidate(time: bestTime, score: score, type: "intro_drop")
                if let c = introDropCandidate {
                    mixInCandidates.append(c)
                }
            }
        }

        var mixInTime = audibleStart
        if let drop = introDropCandidate, drop.score >= 0.55 {
            mixInTime = drop.time
        } else if let earliest = phraseBoundaries.first {
            mixInTime = earliest
        }

        var mixOutCandidates: [MixCandidate] = []
        let outPhraseStart = analysedDuration * 0.6
        for boundary in phraseBoundaries where boundary >= outPhraseStart {
            let prev = meanEnergy(from: boundary - 1.0, to: boundary)
            let next = meanEnergy(from: boundary, to: boundary + 1.0)
            let drop = prev > eps ? min(1.0, max(0.0, 1.0 - next / prev)) : 0
            let score = min(1.0, 0.4 + 0.4 * drop)
            mixOutCandidates.append(MixCandidate(time: boundary, score: score, type: "phrase"))
        }
        mixOutCandidates.append(MixCandidate(time: contentEnd, score: 0.75, type: "content_end"))

        do {
            let searchStart = analysedDuration * 0.5
            var bestDrop: Double = 0
            var bestTime: Double = 0
            var found = false
            for sample in energyCurve where sample.time >= searchStart {
                let prev = meanEnergy(from: sample.time - 2.0, to: sample.time)
                let next = meanEnergy(from: sample.time, to: sample.time + 2.0)
                if prev > eps && next < 0.5 * prev {
                    let dropDepth = 1.0 - next / prev
                    if dropDepth > bestDrop {
                        bestDrop = dropDepth
                        bestTime = sample.time
                        found = true
                    }
                }
            }
            if found {
                let score = min(1.0, max(0.0, bestDrop))
                mixOutCandidates.append(MixCandidate(time: bestTime, score: score, type: "energy_cliff"))
            }
        }

        var mixOutTime = contentEnd
        do {
            let eligible = mixOutCandidates.filter { contentEnd - $0.time <= 12.0 }
            if let best = eligible.max(by: { $0.score < $1.score }) {
                mixOutTime = best.time
            }
        }

        // MARK: - Assemble

        var analysis = TrackAnalysis()
        analysis.status = "ready"
        analysis.trackId = trackId
        analysis.duration = totalDuration
        analysis.bpm = bpm
        analysis.beatInterval = beatInterval
        analysis.beatConfidence = beatConfidence
        analysis.downbeats = downbeats
        analysis.phraseBoundaries = phraseBoundaries
        analysis.firstBeat = firstBeat
        analysis.audibleStartTime = audibleStart
        analysis.introEndTime = introEnd
        analysis.contentEndTime = contentEnd
        analysis.outroStartTime = outroStart
        analysis.mixInTime = mixInTime
        analysis.mixOutTime = mixOutTime
        analysis.mixInCandidates = mixInCandidates
        analysis.mixOutCandidates = mixOutCandidates
        analysis.energyCurve = energyCurve
        analysis.lowEnergyCurve = lowEnergyCurve
        analysis.vocalActivityMask = vocalActivityMask
        analysis.vocalEnvelope = vocalEnvelope
        analysis.vocalProbability = vocalProbability
        analysis.loudnessLufs = loudnessLufs

        AnalysisStore.save(analysis)
        return analysis
    }
}
