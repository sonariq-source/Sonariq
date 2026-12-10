import Foundation

// MARK: - Measured lyrics from the track's own audio
//
// Produces word timings by measuring the track's own audio against text
// that already exists, or transcribes the audio when no text exists at
// all. Timings here are measured, never invented: a word is timed only
// where the audio was heard to say it, words that could not be matched
// merge into the span of a neighbour that was, and a sheet whose words
// cannot be matched at all stays line-synced unless every line agrees
// on one steady offset. Results are provisional — a source that already
// carries true word timings is never touched, and storing a result in
// place of a provider's word timings is the caller's decision, not this
// engine's.

enum AiLyricsKind {
    case transcription
    case measuredWords
    case uniformOffset
}

struct AiLyricsOutcome {
    let lines: [LyricsLine]
    let kind: AiLyricsKind
}

enum AiLyricsEngine {
    static var isAvailable: Bool { TranscriptionClient.isConfigured }

    /// The fewest transcribed words worth believing at all.
    private static let minWords = 8
    /// Lines are grouped into one sung line across gaps no larger.
    private static let lineGapSec = 0.8
    /// How far before a line's stamp its first word may start.
    private static let windowLeadMs: Int64 = 500
    /// How far past the next line's stamp the last word may land.
    private static let windowTailMs: Int64 = 1_500
    /// Assumed room after the final line when nothing follows it.
    private static let lastLineRoomMs: Int64 = 5_000

    static func enhance(
        songTitle: String,
        durationSec: Double,
        fileURL: URL,
        existingLines: [LyricsLine]
    ) async -> AiLyricsOutcome? {
        guard isAvailable else { return nil }
        // A sheet that already carries word timings is never touched.
        if existingLines.contains(where: { $0.isWordSynced }) { return nil }

        let prompt = promptText(from: existingLines)

        var result = await TranscriptionClient.transcribe(
            fileURL: fileURL, prompt: prompt
        )
        if (result?.words.count ?? 0) < minWords {
            result = await TranscriptionClient.transcribe(
                fileURL: fileURL, prompt: prompt, model: "whisper-large-v3-turbo"
            )
        }
        guard let result, result.words.count >= minWords else { return nil }

        if existingLines.isEmpty {
            return transcriptionOutcome(
                words: result.words, segments: result.segments,
                durationSec: durationSec
            )
        }
        return alignmentOutcome(lines: existingLines, words: result.words)
    }

    // MARK: Prompt

    /// The existing sheet's text, offered as context for the
    /// transcription: its non-blank lines joined, capped at 700
    /// characters. Nil when there is no sheet to draw from.
    private static func promptText(from lines: [LyricsLine]) -> String? {
        guard !lines.isEmpty else { return nil }
        let joined = lines
            .map { $0.text }
            .filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
            .joined(separator: " ")
        guard !joined.isEmpty else { return nil }
        return String(joined.prefix(700))
    }

    // MARK: Transcription path (no existing sheet)

    private static func transcriptionOutcome(
        words: [TranscribedWord],
        segments: [TranscribedSegment],
        durationSec: Double
    ) -> AiLyricsOutcome? {
        guard let first = words.first, let last = words.last else { return nil }
        // Span gate: a transcription that covers only a sliver of the
        // track is not the track's lyrics.
        guard durationSec > 0 else { return nil }
        guard last.endSec - first.startSec >= durationSec / 5 else { return nil }

        var groups: [(segmentText: String?, words: [TranscribedWord])] = []
        if !segments.isEmpty {
            for segment in segments {
                let inside = words.filter { word in
                    let midpoint = (word.startSec + word.endSec) / 2
                    return midpoint >= segment.startSec && midpoint <= segment.endSec
                }
                if !inside.isEmpty {
                    groups.append((segmentText: segment.text, words: inside))
                }
            }
            return finishTranscription(groups: groups)
        }
        var current: [TranscribedWord] = []
        for word in words {
            if let previous = current.last,
               word.startSec - previous.endSec > lineGapSec {
                groups.append((segmentText: nil, words: current))
                current = []
            }
            current.append(word)
        }
        if !current.isEmpty { groups.append((segmentText: nil, words: current)) }
        return finishTranscription(groups: groups)
    }

    private static func finishTranscription(
        groups: [(segmentText: String?, words: [TranscribedWord])]
    ) -> AiLyricsOutcome? {
        var lines: [LyricsLine] = []
        for group in groups {
            let timed = group.words.compactMap { word -> LyricWord? in
                let text = word.text.trimmingCharacters(in: .whitespaces)
                guard !text.isEmpty else { return nil }
                return LyricWord(
                    startMs: ms(word.startSec), endMs: ms(word.endSec),
                    text: text, syllables: []
                )
            }
            guard let firstWord = timed.first, let lastWord = timed.last else { continue }
            var text = timed.map { $0.text }.joined(separator: " ")
            if let segmentText = group.segmentText?
                .trimmingCharacters(in: .whitespaces),
               !segmentText.isEmpty {
                text = segmentText
            }
            lines.append(LyricsLine(
                timeMs: firstWord.startMs,
                text: text,
                words: timed,
                sungUntilMs: lastWord.endMs
            ))
        }
        guard !lines.isEmpty else { return nil }
        return AiLyricsOutcome(lines: lines, kind: .transcription)
    }

    // MARK: Alignment path (existing line-synced sheet)

    private struct Anchor {
        let wordIndex: Int
        let token: TranscribedWord
        var tokenStartMs: Int64 { ms(token.startSec) }
    }

    private struct EmittedWord {
        var startMs: Int64
        var endMs: Int64
        var text: String
    }

    private static func alignmentOutcome(
        lines: [LyricsLine],
        words: [TranscribedWord]
    ) -> AiLyricsOutcome? {
        var anchorsByLine: [Int: [Anchor]] = [:]
        var measured: [Int: LyricsLine] = [:]

        for (index, line) in lines.enumerated() {
            if line.isGap { continue }
            let rawWords = line.text
                .split(whereSeparator: { $0.isWhitespace })
                .map(String.init)
            guard !rawWords.isEmpty else { continue }
            let normalised = rawWords.map(normalizeToken)

            let nextStart = nextNonGapStart(lines: lines, after: index)
                ?? line.timeMs + lastLineRoomMs
            let window = words.filter { word in
                let startMs = ms(word.startSec)
                return startMs >= line.timeMs - windowLeadMs
                    && startMs <= nextStart + windowTailMs
            }
            let windowNormalised = window.map { normalizeToken($0.text) }

            // Sequential scan: each word of the line takes the next
            // token at or after the cursor that matches it, so a word
            // repeated in the line consumes its tokens in order.
            var anchors: [Anchor] = []
            var cursor = 0
            for (wordIndex, wanted) in normalised.enumerated() {
                guard !wanted.isEmpty else { continue }
                var scan = cursor
                while scan < window.count {
                    let offered = windowNormalised[scan]
                    if !offered.isEmpty
                        && (offered == wanted
                            || (wanted.count >= 5 && withinOneEdit(wanted, offered))) {
                        anchors.append(Anchor(wordIndex: wordIndex, token: window[scan]))
                        cursor = scan + 1
                        break
                    }
                    scan += 1
                }
            }
            anchorsByLine[index] = anchors

            let wordCount = rawWords.count
            let needed = wordCount >= 4 ? 2 : 1
            guard anchors.count * 2 >= wordCount, anchors.count >= needed,
                  let built = buildMeasuredLine(
                    line: line, index: index, lines: lines,
                    rawWords: rawWords, anchors: anchors
                  ) else { continue }
            measured[index] = built
        }

        if !measured.isEmpty {
            let merged = lines.enumerated().map { measured[$0.offset] ?? $0.element }
            return AiLyricsOutcome(lines: merged, kind: .measuredWords)
        }
        return uniformOffsetOutcome(lines: lines, anchorsByLine: anchorsByLine)
    }

    /// Builds the word-timed form of one passing line. Anchored words
    /// take their token's span; an unmatched word merges into the
    /// previous emitted word, words before the first anchor prepend to
    /// it, and trailing unmatched words extend the last word. Word text
    /// is always the sheet's own raw word, never the token's.
    private static func buildMeasuredLine(
        line: LyricsLine,
        index: Int,
        lines: [LyricsLine],
        rawWords: [String],
        anchors: [Anchor]
    ) -> LyricsLine? {
        guard let firstAnchor = anchors.first else { return nil }
        var emitted: [EmittedWord] = []

        let leading = rawWords[0..<firstAnchor.wordIndex]
        let firstText = (Array(leading) + [rawWords[firstAnchor.wordIndex]])
            .joined(separator: " ")
        emitted.append(EmittedWord(
            startMs: ms(firstAnchor.token.startSec),
            endMs: ms(firstAnchor.token.endSec),
            text: firstText
        ))

        var previousAnchor = firstAnchor
        for anchor in anchors.dropFirst() {
            let between = rawWords[(previousAnchor.wordIndex + 1)..<anchor.wordIndex]
            if !between.isEmpty {
                emitted[emitted.count - 1].text += " " + between.joined(separator: " ")
                emitted[emitted.count - 1].endMs = max(
                    emitted[emitted.count - 1].endMs, ms(anchor.token.startSec)
                )
            }
            emitted.append(EmittedWord(
                startMs: ms(anchor.token.startSec),
                endMs: ms(anchor.token.endSec),
                text: rawWords[anchor.wordIndex]
            ))
            previousAnchor = anchor
        }

        if let lastAnchor = anchors.last {
            let trailing = rawWords[(lastAnchor.wordIndex + 1)..<rawWords.count]
            if !trailing.isEmpty {
                emitted[emitted.count - 1].text += " " + trailing.joined(separator: " ")
                let lastEnd = ms(lastAnchor.token.endSec)
                if index + 1 < lines.count {
                    emitted[emitted.count - 1].endMs = min(lines[index + 1].timeMs, lastEnd + 2_000)
                } else {
                    emitted[emitted.count - 1].endMs = lastEnd + 400
                }
            }
        }

        let timed = emitted.map {
            LyricWord(startMs: $0.startMs, endMs: max($0.startMs, $0.endMs),
                      text: $0.text, syllables: [])
        }
        guard let lastTimed = timed.last else { return nil }
        return LyricsLine(
            timeMs: line.timeMs,
            text: line.text,
            words: timed,
            sungUntilMs: lastTimed.endMs
        )
    }

    private static func nextNonGapStart(lines: [LyricsLine], after index: Int) -> Int64? {
        var probe = index + 1
        while probe < lines.count {
            if !lines[probe].isGap { return lines[probe].timeMs }
            probe += 1
        }
        return nil
    }

    // MARK: Uniform offset fallback

    /// When no line could be measured word by word but enough lines
    /// agree on where their first word actually starts, the whole sheet
    /// is early or late by one steady amount and is shifted by it. The
    /// agreement must be tight, and the shift worth applying and sane.
    private static func uniformOffsetOutcome(
        lines: [LyricsLine],
        anchorsByLine: [Int: [Anchor]]
    ) -> AiLyricsOutcome? {
        var deltas: [Int64] = []
        for (index, anchors) in anchorsByLine {
            guard let first = anchors.first, first.wordIndex == 0 else { continue }
            deltas.append(first.tokenStartMs - lines[index].timeMs)
        }
        guard deltas.count >= 4 else { return nil }
        let median = medianOf(deltas)
        let deviations = deltas.map { abs($0 - median) }
        guard medianOf(deviations) <= 300 else { return nil }
        guard abs(median) >= 250, abs(median) <= 5_000 else { return nil }
        let shifted = lines.map { line in
            LyricsLine(
                timeMs: line.timeMs + median,
                text: line.text,
                words: line.words,
                sungUntilMs: line.sungUntilMs.map { $0 + median }
            )
        }
        return AiLyricsOutcome(lines: shifted, kind: .uniformOffset)
    }

    private static func medianOf(_ values: [Int64]) -> Int64 {
        guard !values.isEmpty else { return 0 }
        let sorted = values.sorted()
        let middle = sorted.count / 2
        if sorted.count % 2 == 1 { return sorted[middle] }
        return (sorted[middle - 1] + sorted[middle]) / 2
    }

    // MARK: Matching helpers

    /// A word reduced to the form matching compares in: lowercased,
    /// punctuation stripped, letters and digits kept. Empty means the
    /// word can never match.
    private static func normalizeToken(_ raw: String) -> String {
        raw.lowercased().filter { $0.isLetter || $0.isNumber }
    }

    /// Whether two strings are within one insertion, deletion or
    /// substitution of each other.
    static func withinOneEdit(_ a: String, _ b: String) -> Bool {
        let first = Array(a)
        let second = Array(b)
        if abs(first.count - second.count) > 1 { return false }
        if first.count == second.count {
            var differences = 0
            for index in first.indices where first[index] != second[index] {
                differences += 1
                if differences > 1 { return false }
            }
            return true
        }
        let (shorter, longer) = first.count < second.count ? (first, second) : (second, first)
        var shortIndex = 0
        var longIndex = 0
        var skipped = false
        while shortIndex < shorter.count && longIndex < longer.count {
            if shorter[shortIndex] == longer[longIndex] {
                shortIndex += 1
                longIndex += 1
            } else {
                if skipped { return false }
                skipped = true
                longIndex += 1
            }
        }
        return true
    }

    /// Seconds to milliseconds, rounded.
    private static func ms(_ seconds: Double) -> Int64 {
        Int64((seconds * 1_000).rounded())
    }
}
