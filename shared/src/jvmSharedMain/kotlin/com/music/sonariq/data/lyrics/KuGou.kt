package com.music.sonariq.data.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.util.Base64
import kotlin.math.abs
import kotlin.math.min

/**
 * Word-timed karaoke lyrics (KRC) with a line-synced LRC fallback, from
 * KuGou's public mobile/lyrics endpoints — a Chinese catalogue, but one that
 * also carries a great many English and Hindi tracks that the other four
 * sources simply don't have.
 *
 * Three unauthenticated calls, chained: search the song to get its audio
 * fingerprint (`hash`), search lyrics candidates against that hash, then
 * download the winning candidate. A search by keyword alone (skipping the
 * hash) is kept as the fallback that catches everything the first two miss.
 */
object KuGou {

    private const val DURATION_TOLERANCE_SECONDS = 8

    suspend fun lyrics(
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
    ): List<LyricLine>? = withContext(Dispatchers.IO) {
        val keyword = keyword(title, artist, album)
        val seconds = (durationMs / 1000).toInt()

        val candidate = searchSongs(keyword, seconds, title, artist)?.firstNotNullOfOrNull { hash ->
            searchLyrics(hash = hash)?.firstOrNull()
        } ?: searchLyrics(keyword = keyword, seconds = seconds)?.firstOrNull()
            ?: return@withContext null

        // The downloaded document is judged on the identity it declares
        // for itself before its words are parsed: a candidate whose own
        // header names a different song is a miss, not a fallback — its
        // LRC would only be the same wrong song at line level.
        val krcText = downloadKrc(candidate.id, candidate.accesskey)
        if (krcText != null) {
            if (!DocumentIdentity.accepts(krcText, title, artist)) return@withContext null
            // KuGou's karaoke catalogue carries genuine word timings in KRC.
            // Prefer them outright; the line-level LRC stays as the fallback.
            KrcLyrics.parse(krcText)
                .takeIf { lines -> lines.any { it.isWordSynced } }
                ?.let { return@withContext it }
        }

        val rawLrc = download(candidate.id, candidate.accesskey) ?: return@withContext null
        if (!DocumentIdentity.accepts(rawLrc, title, artist)) return@withContext null
        LrcLib.parseLrc(rawLrc.stripCredits()).takeIf { it.isNotEmpty() }
    }

    /**
     * Song hashes worth trying, restricted to cuts within
     * [DURATION_TOLERANCE_SECONDS] of the track being played — otherwise the
     * first result for a common title is as likely to be a cover or a remix
     * as the right recording — and ordered closest match first.
     */
    private fun searchSongs(
        keyword: Keyword,
        seconds: Int,
        title: String,
        artist: String,
    ): List<String>? {
        val url = "https://mobileservice.kugou.com/api/v3/search/song".toHttpUrl().newBuilder()
            .addQueryParameter("version", "9108")
            .addQueryParameter("plat", "0")
            .addQueryParameter("pagesize", "8")
            .addQueryParameter("showtype", "0")
            .addQueryParameter("keyword", keyword.query)
            .build()
        val body = lyricsGet(url.toString()) ?: return null
        val response = runCatching { lyricsJson.decodeFromString<SearchSongResponse>(body) }.getOrNull()
        return response?.data?.info.orEmpty()
            .filter { seconds <= 0 || abs(it.duration - seconds) <= DURATION_TOLERANCE_SECONDS }
            .filter { declaresThisTrack(it, title, artist) }
            .sortedBy { abs(it.duration - seconds) }
            .map { it.hash }
    }

    /**
     * Whether a search hit may be this track, judged on the identity the
     * hit itself declares. A hit that names a song or a singer at odds
     * with the request is dropped here, before its hash is ever followed:
     * length alone cannot tell one artist's song from another's with the
     * same title and a similar cut. A hit declaring nothing passes — the
     * downloaded document is judged again on its own header, which is
     * the second door.
     */
    private fun declaresThisTrack(info: SearchSongResponse.Info, title: String, artist: String): Boolean {
        val song = info.songname?.takeIf { it.isNotBlank() }
        val singer = info.singername?.takeIf { it.isNotBlank() }
        if (song != null || singer != null) {
            // Each declared half must agree; an undeclared half passes.
            if (song != null &&
                !(RecordingMatch.namesMatch(title, song) &&
                    RecordingMatch.versionsCompatible(title, song))
            ) {
                return false
            }
            if (singer != null && !RecordingMatch.artistMatches(artist, singer)) return false
            return true
        }
        val filename = info.filename?.takeIf { it.isNotBlank() } ?: return true
        return if (" - " in filename) {
            val fileArtist = filename.substringBefore(" - ")
            val fileTitle = filename.substringAfter(" - ")
            RecordingMatch.artistMatches(artist, fileArtist) &&
                RecordingMatch.namesMatch(title, fileTitle) &&
                RecordingMatch.versionsCompatible(title, fileTitle)
        } else {
            RecordingMatch.namesMatch(title, filename) &&
                RecordingMatch.versionsCompatible(title, filename)
        }
    }

    private fun searchLyrics(hash: String? = null, keyword: Keyword? = null, seconds: Int = -1): List<Candidate>? {
        val builder = "https://lyrics.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "pc")
        when {
            hash != null -> builder.addQueryParameter("hash", hash)
            keyword != null -> {
                builder.addQueryParameter("keyword", keyword.query)
                if (seconds > 0) builder.addQueryParameter("duration", (seconds * 1000).toString())
            }
            else -> return null
        }
        val body = lyricsGet(builder.build().toString()) ?: return null
        val response = runCatching { lyricsJson.decodeFromString<SearchLyricsResponse>(body) }.getOrNull()
        return response?.candidates
    }

    private fun download(id: String, accessKey: String): String? {
        val url = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("fmt", "lrc")
            .addQueryParameter("charset", "utf8")
            .addQueryParameter("client", "pc")
            .addQueryParameter("ver", "1")
            .addQueryParameter("id", id)
            .addQueryParameter("accesskey", accessKey)
            .build()
        val body = lyricsGet(url.toString()) ?: return null
        val response = runCatching { lyricsJson.decodeFromString<DownloadResponse>(body) }.getOrNull()
            ?: return null
        // Returned raw, tags and all: the caller judges the document's
        // declared identity (see [DocumentIdentity]) before the credit
        // stripping below takes the tag lines away.
        return runCatching {
            Base64.getDecoder().decode(response.content).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    /**
     * The same candidate as KRC — KuGou's word-timed karaoke format — or null
     * when the catalogue has none for it. The payload decrypts through
     * [KrcLyrics]; a candidate with no KRC simply yields null here and the
     * caller falls back to LRC.
     */
    private fun downloadKrc(id: String, accessKey: String): String? {
        val url = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("fmt", "krc")
            .addQueryParameter("charset", "utf8")
            .addQueryParameter("client", "pc")
            .addQueryParameter("ver", "1")
            .addQueryParameter("id", id)
            .addQueryParameter("accesskey", accessKey)
            .build()
        val body = lyricsGet(url.toString()) ?: return null
        val response = runCatching { lyricsJson.decodeFromString<DownloadResponse>(body) }.getOrNull()
            ?: return null
        return KrcLyrics.decrypt(response.content)
    }

    private fun keyword(title: String, artist: String, album: String?) = Keyword(
        buildString {
            append(title.stripParenthetical())
            append(" - ")
            append(artist.stripParenthetical())
            if (!album.isNullOrBlank()) {
                append(' ')
                append(album)
            }
        },
    )

    private fun String.stripParenthetical(): String =
        replace(Regex("""[(（].*?[)）]"""), "").trim().ifBlank { this }

    /**
     * KuGou's lyric files open and close with uncredited lines — songwriter,
     * composer, arranger — that carry a real timestamp and would otherwise be
     * sung as the first and last lines of the song. Cut the same way the
     * source client does: from either end, up to the first/last line matching
     * "label: value", and only within the first and last 30 lines so a legit
     * lyric that happens to contain a colon deep in the song is left alone.
     */
    fun String.stripCredits(): String {
        val lines = lineSequence().filter { STAMPED.matches(it) }.toList()
        if (lines.isEmpty()) return ""
        val headLimit = min(30, lines.lastIndex)
        val headCut = (headLimit downTo 0).firstOrNull { CREDIT.matches(lines[it]) }?.let { it + 1 } ?: 0
        val body = lines.drop(headCut)
        val tailLimit = min(30, body.lastIndex)
        val tailCut = (0..tailLimit).firstOrNull { CREDIT.matches(body[body.lastIndex - it]) }?.let { it + 1 } ?: 0
        return body.dropLast(tailCut).joinToString("\n")
    }

    private val STAMPED = Regex("""\[\d{2}:\d{2}\.\d{2,3}].*""")
    private val CREDIT = Regex(""".+][^\[]+[:：].+""")

    private class Keyword(val query: String)

    @Serializable
    private data class SearchSongResponse(val data: Data? = null) {
        @Serializable
        data class Data(val info: List<Info> = emptyList())

        @Serializable
        data class Info(
            val hash: String,
            val duration: Int = -1,
            @SerialName("songname") val songname: String? = null,
            @SerialName("singername") val singername: String? = null,
            @SerialName("filename") val filename: String? = null,
        )
    }

    @Serializable
    private data class SearchLyricsResponse(val candidates: List<Candidate> = emptyList())

    @Serializable
    private data class Candidate(val id: String, val accesskey: String)

    @Serializable
    private data class DownloadResponse(val content: String = "")
}
