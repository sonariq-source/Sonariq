import Foundation

// MARK: - Recording identity and placeholder detection
//
// Whether a candidate a provider found can be the recording the player is
// holding, judged from names alone, and whether a result is a placeholder
// card rather than lyrics. Pure and deterministic: no I/O, no clock, so
// the same names always judge the same way.

enum LyricsIdentity {

// MARK: Version markers

/// The version markers a title declares, read only from its packaging:
/// the contents of bracketed segments and the tail after the last
/// " - ", plus a final unbracketed word of "remix", "live" or
/// "acoustic". Marker names: "remix", "live", "acoustic", "spedUp",
/// "slowed", "radioEdit", "remastered".
static func versionMarkers(_ title: String) -> Set<String> {
var segments: [String] = []
var depth = 0
var current = ""
for char in title {
switch char {
case "(", "[":
if depth == 0 { current = ""}
depth += 1
case ")", "]":
if depth > 0 {
depth -= 1
if depth == 0 { segments.append(current)}
}
default:
if depth > 0 { current.append(char)}
}
}
if let dash = title.range(of: " - ", options:.backwards) {
let tail = String(title[dash.upperBound...])
if !tail.trimmingCharacters(in:.whitespaces).isEmpty {
segments.append(tail)
}
}
var markers = Set<String>()
for segment in segments {
markers.formUnion(markersIn(segment))
}
// The same declarations made without packaging: a catalogue name
// that simply ends in the word declares its version with its last
// word. Only the final word is read.
let normalised = normalizeName(title)
let lastWord = normalised.split(separator: " ").last.map(String.init) ?? normalised
switch lastWord {
case "remix": markers.insert("remix")
case "live": markers.insert("live")
case "acoustic": markers.insert("acoustic")
default: break
}
return markers
}

/// The markers one packaging segment names, if any.
private static func markersIn(_ segment: String) -> Set<String> {
let text = segment.lowercased().replacingOccurrences(of: "-", with: " ")
var found = Set<String>()
if text.contains("remix") { found.insert("remix")}
if text.contains("sped up") || text.contains("spedup") { found.insert("spedUp")}
if text.contains("slowed") || text.contains("slow version") { found.insert("slowed")}
if text.contains("acoustic") { found.insert("acoustic")}
if text.contains("radio edit") { found.insert("radioEdit")}
if text.contains("remaster") { found.insert("remastered")}
// Word-boundaried, so "olive" and "delivered" do not declare a
// concert: the segment's words are compared whole.
if text.split(whereSeparator: { $0.isWhitespace}).map(String.init).contains("live") {
found.insert("live")
}
return found
}

/// The markers whose presence changes what is sung or how it is timed.
/// "remastered" is deliberately absent: a remaster is the same
/// performance, and catalogues file remasters under the plain title
/// as often as not.
private static let hardMarkers: Set<String> = [
"remix", "live", "acoustic", "spedUp", "slowed", "radioEdit",
]

/// Whether a candidate title can be the recording the track title
/// names: their hard version markers must agree exactly.
static func versionsCompatible(trackTitle: String, candidateTitle: String) -> Bool {
let track = versionMarkers(trackTitle).intersection(hardMarkers)
let candidate = versionMarkers(candidateTitle).intersection(hardMarkers)
return track == candidate
}

// MARK: Name matching

/// A name in comparable form: lowercased, punctuation and symbols
/// folded to spaces, whitespace collapsed.
static func normalizeName(_ raw: String) -> String {
var out = ""
out.reserveCapacity(raw.count)
for char in raw.lowercased() {
out.append(char.isLetter || char.isNumber ? char: " ")
}
return out.split(whereSeparator: { $0.isWhitespace})
.map(String.init)
.joined(separator: " ")
}

/// Below this length, one name containing another is coincidence.
private static let minContainmentLength = 4

/// Whether the candidate can be the song named by the query: equal
/// once normalised, or one containing the other when the shorter
/// normalised name is long enough for containment to mean something.
static func namesMatch(query: String, candidate: String) -> Bool {
let wanted = normalizeName(query)
let offered = normalizeName(candidate)
if wanted.isEmpty || offered.isEmpty { return false}
if wanted == offered { return true}
let shorter = min(wanted.count, offered.count)
if shorter < minContainmentLength { return false}
return offered.contains(wanted) || wanted.contains(offered)
}

/// Whether the candidate can be the artist named by the query: equal
/// or containing once normalised, or agreeing on the primary artist —
/// the first name before a separator.
static func artistMatches(query: String, candidate: String) -> Bool {
let wanted = normalizeName(query)
let offered = normalizeName(candidate)
if wanted.isEmpty || offered.isEmpty { return false}
if wanted == offered || offered.contains(wanted) || wanted.contains(offered) {
return true
}
let wantedPrimary = primaryArtist(wanted)
let offeredPrimary = primaryArtist(offered)
return !wantedPrimary.isEmpty && wantedPrimary == offeredPrimary
}

private static let artistSeparatorRegex = try! NSRegularExpression(
pattern: #"\b(?:feat|ft|featuring|with|and)\b|,|&| x "#
)

/// The first artist of an already-normalised credit line.
private static func primaryArtist(_ normalised: String) -> String {
let ns = normalised as NSString
let range = NSRange(location: 0, length: ns.length)
guard let match = artistSeparatorRegex.firstMatch(in: normalised, range: range) else {
return normalised.trimmingCharacters(in:.whitespaces)
}
return ns.substring(to: match.range.location)
.trimmingCharacters(in:.whitespaces)
}

/// The whole judgement in one call: the names must match, the artists
/// must match, and the recording versions must be compatible.
static func identityAccepted(
trackTitle: String,
trackArtist: String,
candidateTitle: String,
candidateArtist: String
) -> Bool {
namesMatch(query: trackTitle, candidate: candidateTitle)
&& artistMatches(query: trackArtist, candidate: candidateArtist)
&& versionsCompatible(trackTitle: trackTitle, candidateTitle: candidateTitle)
}

// MARK: Placeholder markers

/// The longest a line carrying the pure-music card phrase can be and
/// still be the card, not a sentence.
private static let pureMusicMaxChars = 16

/// The longest a line carrying "instrumental" can be and still be a
/// card, not a sentence.
private static let instrumentalMaxChars = 24

/// Brackets and sentence punctuation a marker may be wrapped in.
private static let wrappingCharacters: Set<Character> = [
"[", "]", "(", ")", "（", "）", "【", "】", "〔", "〕",
".", "。", ",", "，", "、", "!", "！", "?", "？",
":", "：", ";", "；", "-", "—", "~", "～", "·", "…",
"\"", "'", "“", "”", "‘", "’", "<", ">", "《", "》",
]

/// The symbols a timed file writes for a wordless stretch. Compared
/// as strings rather than characters: two of the usual notes are
/// surrogate pairs, which no single character literal can hold.
private static let noteSymbols = ["♪", "♫", "♩", "♬", "🎵", "🎶"]

/// Whether one line's text is itself a placeholder marker — the whole
/// line says "there are no words here", in one of the shapes the
/// catalogues serve it in. The comparison is made on a normalised
/// form: lowercased, all whitespace removed, surrounding brackets
/// and sentence punctuation stripped.
static func isMarkerLine(_ text: String) -> Bool {
let normalised = normalizeMarker(text)
if normalised.isEmpty { return false}
if isAllNoteSymbols(normalised) { return true}
if normalised.contains("纯音乐") && normalised.count <= pureMusicMaxChars {
return true
}
if normalised.contains("暂无歌词") { return true}
if normalised == "instrumental" { return true}
if normalised.contains("instrumental")
&& normalised.count <= instrumentalMaxChars {
return true
}
if normalised.contains("nolyrics") || normalised.contains("lyricsnot")
|| normalised.contains("lyricsarenot") {
return true
}
return false
}

/// Whether a whole result, given as its line texts, is a placeholder
/// rather than lyrics: it has no non-blank line, or every non-blank
/// line is a marker. Blank lines are not evidence either way.
static func isPlaceholderOnly(texts: [String]) -> Bool {
let nonBlank = texts.filter {
!$0.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty
}
if nonBlank.isEmpty { return true}
return nonBlank.allSatisfy { isMarkerLine($0)}
}

/// Text reduced to the form markers are compared in.
private static func normalizeMarker(_ text: String) -> String {
var result = text.lowercased().filter {!$0.isWhitespace}
while let first = result.first, wrappingCharacters.contains(first) {
result.removeFirst()
}
while let last = result.last, wrappingCharacters.contains(last) {
result.removeLast()
}
return result
}

/// Whether this string is nothing but note symbols.
private static func isAllNoteSymbols(_ text: String) -> Bool {
var rest = text
for symbol in noteSymbols {
rest = rest.replacingOccurrences(of: symbol, with: "")
}
return rest.isEmpty
}

// MARK: Declared identity in the document itself

/// The title and artist a synced file declares about itself, from
/// its [ti:...] and [ar:...] tags (first occurrence of each,
/// case-insensitive). Either is nil when the tag is absent or empty.
static func declaredTitleArtist(lrc: String) -> (title: String?, artist: String?) {
(title: tagValue("ti", in: lrc), artist: tagValue("ar", in: lrc))
}

private static func tagValue(_ tag: String, in lrc: String) -> String? {
guard let regex = try? NSRegularExpression(
pattern: "\\[" + tag + ":([^\\]]*)\\]",
options: [.caseInsensitive]
) else { return nil}
let ns = lrc as NSString
guard let match = regex.firstMatch(
in: lrc, range: NSRange(location: 0, length: ns.length)
), match.numberOfRanges == 2 else { return nil}
let value = ns.substring(with: match.range(at: 1))
.trimmingCharacters(in:.whitespaces)
return value.isEmpty ? nil: value
}

private static let ttmlTitleRegex = try! NSRegularExpression(
pattern: #"<title[^>]*>(.*?)</title>"#,
options: [.caseInsensitive,.dotMatchesLineSeparators]
)

/// The document metadata title a timed-text document declares about
/// itself: the text of its first title element, or nil when it has
/// none.
static func declaredTitle(ttml: String) -> String? {
let ns = ttml as NSString
guard let match = ttmlTitleRegex.firstMatch(
in: ttml, range: NSRange(location: 0, length: ns.length)
), match.numberOfRanges == 2 else { return nil}
let value = ns.substring(with: match.range(at: 1))
.trimmingCharacters(in:.whitespacesAndNewlines)
return value.isEmpty ? nil: value
}
}
