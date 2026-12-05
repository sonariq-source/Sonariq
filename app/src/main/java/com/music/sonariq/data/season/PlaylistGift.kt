package com.music.sonariq.data.season

import com.music.sonariq.data.model.Song
import java.util.Base64

/**
 * A playlist wrapped as a gift: its title, a short note from the giver, and
 * its songs, encoded into one copyable code.
 *
 * The shape follows the app's other shareable codes — a versioned prefix
 * over a base64url payload, so the code survives any chat or note it is
 * pasted into. Inside, the payload is length-prefixed fields rather than a
 * delimiter format, because playlist titles and notes may contain any
 * punctuation a listener types; lengths cannot be spoofed by content.
 * Decoding is strict the way the equalizer link's is: any damage — a
 * truncated paste, a code from a different feature, a field that overruns
 * the payload — reads as "not a gift code", never as a half-import.
 * Redeeming is the caller's job (the local playlist store); this only ever
 * wraps and unwraps.
 */
object PlaylistGift {

    const val PREFIX = "SQG1."

    /** A gift code pasted into a chat should stay pasteable: cap the payload. */
    const val MAX_CODE_CHARS = 12_000
    const val MAX_SONGS = 200

    data class Gift(
        val title: String,
        val note: String,
        val songs: List<Song>,
    )

    /**
     * Wrap [songs] under [title] with [note]. Songs are trimmed from the end
     * only if the code would outgrow [MAX_CODE_CHARS] — the giver's screen
     * shows the wrapped count, so what the code carries is never a surprise.
     */
    fun encode(title: String, note: String, songs: List<Song>): String {
        var kept = songs.take(MAX_SONGS)
        while (true) {
            val code = encodeRaw(title, note, kept)
            if (code.length <= MAX_CODE_CHARS || kept.isEmpty()) return code
            kept = kept.dropLast(1)
        }
    }

    /** How many of [songs] the wrapped code will actually carry. */
    fun wrappedCount(title: String, note: String, songs: List<Song>): Int {
        var kept = songs.take(MAX_SONGS)
        while (kept.isNotEmpty() && encodeRaw(title, note, kept).length > MAX_CODE_CHARS) {
            kept = kept.dropLast(1)
        }
        return kept.size
    }

    private fun encodeRaw(title: String, note: String, songs: List<Song>): String {
        val builder = StringBuilder()
        builder.append("1")
        builder.appendField(title)
        builder.appendField(note)
        builder.append(songs.size).append(';')
        songs.forEach { song ->
            builder.appendField(song.videoId)
            builder.appendField(song.title)
            builder.appendField(song.artist)
            builder.appendField(song.thumbnailUrl.orEmpty())
            builder.appendField(song.durationText.orEmpty())
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(builder.toString().toByteArray(Charsets.UTF_8))
    }

    /** Unwrap a code, or null when it is not an intact gift code. */
    fun decode(code: String): Gift? {
        val trimmed = code.trim()
        if (!trimmed.startsWith(PREFIX)) return null
        val raw = runCatching {
            String(
                Base64.getUrlDecoder().decode(trimmed.removePrefix(PREFIX)),
                Charsets.UTF_8,
            )
        }.getOrNull() ?: return null
        return runCatching { parse(raw) }.getOrNull()
    }

    private fun parse(raw: String): Gift? {
        val reader = Reader(raw)
        if (reader.readVersion() != 1) return null
        val title = reader.readField()?.trim().orEmpty()
        if (title.isEmpty()) return null
        val note = reader.readField() ?: return null
        val count = reader.readCount() ?: return null
        if (count <= 0 || count > MAX_SONGS) return null
        val songs = mutableListOf<Song>()
        repeat(count) {
            val videoId = reader.readField() ?: return null
            val songTitle = reader.readField() ?: return null
            val artist = reader.readField() ?: return null
            val thumbnail = reader.readField() ?: return null
            val duration = reader.readField() ?: return null
            if (videoId.isBlank()) return null
            songs += Song(
                videoId = videoId,
                title = songTitle.ifBlank { videoId },
                artist = artist,
                thumbnailUrl = thumbnail.takeIf { it.isNotBlank() },
                durationText = duration.takeIf { it.isNotBlank() },
            )
        }
        if (!reader.exhausted()) return null
        return Gift(title = title, note = note, songs = songs)
    }

    private fun StringBuilder.appendField(value: String) {
        append(value.length).append(':').append(value)
    }

    /** A cursor over the payload; every read is bounds-checked, null on damage. */
    private class Reader(private val raw: String) {
        private var index = 0

        fun readVersion(): Int? {
            // The version is a single leading digit, written by encodeRaw
            // immediately before the title's length prefix.
            if (index >= raw.length) return null
            val digit = raw[index]
            if (!digit.isDigit()) return null
            index += 1
            return digit.digitToInt()
        }

        fun readField(): String? {
            val colon = raw.indexOf(':', index)
            if (colon < 0) return null
            val length = raw.substring(index, colon).toIntOrNull() ?: return null
            val start = colon + 1
            val end = start + length
            if (length < 0 || end > raw.length) return null
            index = end
            return raw.substring(start, end)
        }

        fun readCount(): Int? {
            val semi = raw.indexOf(';', index)
            if (semi < 0) return null
            val count = raw.substring(index, semi).toIntOrNull() ?: return null
            index = semi + 1
            return count
        }

        fun exhausted(): Boolean = index == raw.length
    }
}
