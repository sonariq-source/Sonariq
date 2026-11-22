package com.music.sonariq.data.lyrics

/**
 * The identity a lyric document declares for itself, in its own header.
 *
 * Some sources answer a search with a document rather than with a
 * candidate the caller can judge first — the words arrive, and the only
 * say about whose words they are is the document's own title and artist
 * tags, written at its head by whoever filed it. Those tags are worth
 * reading before the words are believed: a document that names a
 * different song is a different song's lyrics, however it was found, and
 * the tag lines are exactly the lines the credit-stripping passes throw
 * away — so the judgement has to happen on the raw text, before any
 * stripping or parsing.
 *
 * A document that declares nothing contradicts nothing, and is accepted:
 * most documents carry no tags at all, and refusing them would refuse
 * nearly everything. Only a claim that disagrees with the track is a
 * refusal — the same discipline as [RecordingMatch], applied to the one
 * witness the other checks never get to see.
 */
object DocumentIdentity {

    /** What a document says it is: either field null when undeclared. */
    data class Claim(val title: String?, val artist: String?)

    /**
     * The identity [raw] declares, or null when it declares neither a
     * title nor an artist. Read from the LRC-style tags (`[ti:...]`,
     * `[ar:...]`, anywhere in the text, in any case) and from the TTML
     * metadata title where one is present.
     */
    fun claimOf(raw: String): Claim? {
        val title = LRC_TAG.findAll(raw)
            .firstOrNull { it.groupValues[1].equals("ti", ignoreCase = true) }
            ?.groupValues?.get(2)?.trim()?.takeIf { it.isNotEmpty() }
            ?: TTML_TITLE.find(raw)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        val artist = LRC_TAG.findAll(raw)
            .firstOrNull { it.groupValues[1].equals("ar", ignoreCase = true) }
            ?.groupValues?.get(2)?.trim()?.takeIf { it.isNotEmpty() }
        if (title == null && artist == null) return null
        return Claim(title, artist)
    }

    /**
     * Whether the document [raw] may be the track named [trackTitle] by
     * [trackArtist]: true when it declares nothing, and otherwise only
     * when every field it does declare agrees — the title by name and by
     * recording version, the artist by [RecordingMatch.artistMatches].
     * One contradicting field is enough to refuse the whole document.
     */
    fun accepts(raw: String, trackTitle: String, trackArtist: String): Boolean {
        val claim = claimOf(raw) ?: return true
        val claimedTitle = claim.title
        if (claimedTitle != null &&
            !(RecordingMatch.namesMatch(trackTitle, claimedTitle) &&
                RecordingMatch.versionsCompatible(trackTitle, claimedTitle))
        ) {
            return false
        }
        val claimedArtist = claim.artist
        if (claimedArtist != null &&
            !RecordingMatch.artistMatches(trackArtist, claimedArtist)
        ) {
            return false
        }
        return true
    }

    private val LRC_TAG = Regex("""\[(ti|ar)\s*:\s*([^\]]*)\]""", RegexOption.IGNORE_CASE)

    private val TTML_TITLE = Regex(
        """<ttm:title>(.*?)</ttm:title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
}
