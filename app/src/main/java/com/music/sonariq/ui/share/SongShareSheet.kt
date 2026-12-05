package com.music.sonariq.ui.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.sonariq.R
import com.music.sonariq.data.model.Song
import com.music.sonariq.ui.haptics.Haptic
import com.music.sonariq.ui.haptics.rememberHaptics
import com.music.sonariq.ui.player.LyricsShareLine
import com.music.sonariq.ui.player.LyricsShareRequest
import com.music.sonariq.ui.player.renderLyricsShareCard
import com.music.sonariq.ui.replay.MIME_JPEG
import com.music.sonariq.ui.replay.cacheForSharing
import com.music.sonariq.ui.replay.saveToGallery
import com.music.sonariq.ui.replay.sendIntent
import kotlinx.coroutines.launch

/**
 * What to do with the song: share it as a picture card.
 *
 * The card itself stands at the top of the sheet — the real render, code
 * and all, at a thumbnail scale — so what the user sees before they
 * send is the picture the share target gets. The full-size card is
 * rendered again on demand when a row is tapped; artwork is already warm
 * in Coil's cache from the player, so both renders answer instantly and
 * the share target gets a real 1080×1920 picture, never a placeholder.
 * The card can also be kept rather than sent: Save card writes the same
 * render to the gallery as a JPEG, a picture the user owns — and one the
 * scanner can read back through Choose image.
 *
 * @param lyricLines 2–3 real lines around the current position, or null when
 * the track has no lyrics — the "Share with lyrics" row is then hidden rather
 * than offered with nothing to put on the card.
 * @param allLyricLines every lyric line of the track, in order, blanks
 * removed — when present, "Share with lyrics" opens the line picker instead
 * of auto-sharing the snippet. Null falls back to the snippet.
 * @param trackUrl the shareable link, or null for local files with no link —
 * the "Copy link" row is then hidden.
 * @param videoId the song's id, drawn on the plain card as its code;
 * null (or a local file's id) leaves the card without a code.
 */
@Composable
fun SongShareSheet(
    title: String,
    artist: String,
    artworkUrl: String?,
    lyricLines: List<String>?,
    allLyricLines: List<String>? = null,
    trackUrl: String?,
    videoId: String? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var busy by remember { mutableStateOf(false) }
    var showSelector by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var previewFailed by remember { mutableStateOf(false) }

    // The preview is the plain card exactly as sendCard renders it —
    // same call, same code on it — downscaled for the sheet. A failed
    // render hides the box quietly; the rows below never depended on it.
    LaunchedEffect(title, artist, artworkUrl, videoId) {
        val scaled = runCatching {
            val full = renderSongShareCard(
                context, title, artist, artworkUrl,
                lyricLines = null,
                videoId = videoId,
            )
            Bitmap.createScaledBitmap(full, 270, 480, true).also { full.recycle() }
        }.getOrNull()
        if (scaled == null) previewFailed = true else preview = scaled
    }

    /** Renders the card and hands the picture to the app of the user's choice. */
    fun sendCard(lines: List<String>?, text: String? = null) {
        if (busy) return
        busy = true
        haptics.play(Haptic.Tap)
        scope.launch {
            val bitmap = runCatching {
                if (lines.isNullOrEmpty()) {
                    // No lyrics: a plain card with the sleeve and title.
                    renderSongShareCard(
                        context, title, artist, artworkUrl,
                        lyricLines = null,
                        videoId = videoId,
                    )
                } else {
                    // The lyrics card theme — the same one the lyrics screen
                    // uses, so every share looks like one family.
                    val song = Song(
                        videoId = "",
                        title = title,
                        artist = artist,
                        thumbnailUrl = artworkUrl,
                    )
                    val shareLines = lines.map { LyricsShareLine(text = it, subText = null) }
                    val request = LyricsShareRequest(
                        song = song,
                        artworkUrl = artworkUrl,
                        lines = shareLines,
                        videoId = videoId,
                    )
                    renderLyricsShareCard(context, request, story = true)
                }
            }.getOrNull()
            busy = false
            if (bitmap == null) {
                return@launch
            }
            // A JPEG, not a PNG: the card is a photograph-shaped picture,
            // and it goes out in a photograph's format under its own name.
            val uri = cacheForSharing(
                context, bitmap, "song-card.jpg", Bitmap.CompressFormat.JPEG,
            )
            if (uri == null) {
                return@launch
            }
            val send = sendIntent(uri, MIME_JPEG).apply {
                text?.let { putExtra(Intent.EXTRA_TEXT, it) }
            }
            onDismiss()
            context.startActivity(Intent.createChooser(send, title))
        }
    }

    /** Renders the plain card and keeps it: a JPEG in the device's pictures. */
    fun saveCard() {
        if (busy) return
        busy = true
        haptics.play(Haptic.Tap)
        scope.launch {
            val bitmap = runCatching {
                renderSongShareCard(
                    context, title, artist, artworkUrl,
                    lyricLines = null,
                    videoId = videoId,
                )
            }.getOrNull()
            val saved = bitmap != null && saveToGallery(
                context, bitmap, title,
                prefix = "sonariq-card",
                format = Bitmap.CompressFormat.JPEG,
                mimeType = MIME_JPEG,
            )
            busy = false
            if (saved) {
                Toast.makeText(
                    context, context.getString(R.string.card_saved), Toast.LENGTH_SHORT,
                ).show()
                onDismiss()
            } else {
                Toast.makeText(
                    context, context.getString(R.string.failed), Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun copyLink(url: String) {
        haptics.play(Haptic.Tap)
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("link", url))
        Toast.makeText(context, context.getString(R.string.link_copied), Toast.LENGTH_SHORT).show()
        onDismiss()
    }

    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        when {
            showSelector -> {
                val all = allLyricLines
                if (all != null) {
                    LyricSelectorSheet(
                        lines = all,
                        onContinue = { lines ->
                            showSelector = false
                            // Straight to the card — one theme, the lyrics
                            // screen's, no style picker in between.
                            sendCard(lines)
                        },
                        onDismiss = { showSelector = false },
                    )
                    return@Column
                }
                showSelector = false
            }
        }
        if (!previewFailed) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .height(320.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = preview
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    CircularProgressIndicator()
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.W800,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = artist,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (busy) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    text = stringResource(R.string.preparing_share),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            ShareRow(
                icon = Icons.Rounded.IosShare,
                label = stringResource(R.string.share_to_story),
                onClick = { sendCard(null) },
            )
            if (!lyricLines.isNullOrEmpty()) {
                ShareRow(
                    icon = Icons.Rounded.FormatQuote,
                    label = stringResource(R.string.share_with_lyrics),
                    onClick = {
                        // Let the user pick the lines when the full lyrics
                        // are on hand; otherwise share the snippet the old
                        // way.
                        if (!allLyricLines.isNullOrEmpty()) {
                            haptics.play(Haptic.Tap)
                            showSelector = true
                        } else {
                            sendCard(lyricLines)
                        }
                    },
                )
            }
            ShareRow(
                icon = Icons.Rounded.Send,
                label = stringResource(R.string.share_song),
                onClick = {
                    sendCard(
                        null,
                        context.getString(R.string.share_song_text, title, artist),
                    )
                },
            )
            ShareRow(
                icon = Icons.Rounded.Download,
                label = stringResource(R.string.save_card),
                onClick = { saveCard() },
            )
            trackUrl?.let { url ->
                ShareRow(
                    icon = Icons.Rounded.Link,
                    label = stringResource(R.string.copy_link),
                    onClick = { copyLink(url) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ShareRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
