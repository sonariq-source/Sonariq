package com.music.sonariq.ui.season

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.sonariq.data.model.SearchFilter
import com.music.sonariq.data.model.SearchResult
import com.music.sonariq.data.model.Song
import com.music.sonariq.data.YtMusicRepository
import com.music.sonariq.data.season.AdventDayState
import com.music.sonariq.data.season.AdventReward
import com.music.sonariq.data.season.CountdownPlan
import com.music.sonariq.data.season.DecemberStore
import com.music.sonariq.data.season.PlaylistGift
import com.music.sonariq.data.season.WinterSeason
import com.music.sonariq.data.settings.AppSettings
import com.music.sonariq.data.spotify.LocalPlaylistStore
import com.music.sonariq.ui.theme.AccentColor
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The December room: everything the season adds that is not a shelf or a
 * surface treatment, gathered on one page the Home card opens.
 *
 * Advent surprises, gift-a-playlist, the door into the Year-End Wrapped,
 * and the New Year countdown. Every section works from real state — the
 * Advent calendar from the season helper and the local claim store, gifts
 * from the listener's own playlists, the countdown from the pure plan
 * arithmetic — and says so plainly where a thing cannot be done (a closed
 * app cannot start a song by itself, and the countdown page does not
 * pretend otherwise).
 */
@Composable
fun DecemberScreen(
    onClose: () -> Unit,
    onOpenWrapped: () -> Unit,
    onPlayCountdownSong: (Song, Long) -> Unit,
) {
    val today = remember { LocalDate.now() }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.padding(start = 4.dp)) {
                Text(
                    text = "December in Sonariq",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.W800,
                )
                Text(
                    text = "Advent surprises, gifts and your year in music",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            item { AdventSection(today) }
            item { GiftSection() }
            item {
                Column {
                    SectionTitle("Year-End Wrapped")
                    Text(
                        text = "Your ${today.year} in music — top songs, top artists, " +
                            "minutes listened and your biggest discovery.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onOpenWrapped,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) { Text("Open your Wrapped") }
                }
            }
            item { CountdownSection(today, onPlayCountdownSong) }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.W800,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

// ---------------------------------------------------------------------------
// Advent
// ---------------------------------------------------------------------------

@Composable
private fun AdventSection(today: LocalDate) {
    val scope = rememberCoroutineScope()
    val claimed by DecemberStore.claimedDays.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var claiming by remember { mutableStateOf(false) }

    fun claim(day: Int) {
        if (claiming) return
        when (val reward = WinterSeason.adventReward(day)) {
            AdventReward.ACCENT_PINE -> {
                AppSettings.setAccentColor(AccentColor.PINE)
                DecemberStore.claim(day)
                message = "Day $day: the Pine accent is yours — it is already applied."
            }
            AdventReward.ACCENT_CRANBERRY -> {
                AppSettings.setAccentColor(AccentColor.CRANBERRY)
                DecemberStore.claim(day)
                message = "Day $day: the Cranberry accent is yours — it is already applied."
            }
            AdventReward.ACCENT_GOLD -> {
                AppSettings.setAccentColor(AccentColor.GOLD)
                DecemberStore.claim(day)
                message = "Day $day: the Gold accent is yours — it is already applied."
            }
            AdventReward.TINT_FROST -> {
                AppSettings.setCustomAccentArgb(0xFF9FD8E8.toInt())
                DecemberStore.claim(day)
                message = "Day $day: a frost tint is yours — it is already applied."
            }
            AdventReward.TINT_EMBER -> {
                AppSettings.setCustomAccentArgb(0xFFFF9E57.toInt())
                DecemberStore.claim(day)
                message = "Day $day: an ember tint is yours — it is already applied."
            }
            AdventReward.PLAYLIST -> {
                claiming = true
                scope.launch {
                    val songs = runCatching {
                        YtMusicRepository.search("christmas classics", SearchFilter.SONGS)
                            .getOrNull()
                            .orEmpty()
                            .mapNotNull { result ->
                                when (result) {
                                    is SearchResult.TopTrack -> result.song
                                    is SearchResult.Track -> result.song
                                    else -> null
                                }
                            }
                            .distinctBy { it.videoId }
                            .take(15)
                    }.getOrDefault(emptyList())
                    claiming = false
                    if (songs.isEmpty()) {
                        message = "Day $day could not fetch its playlist — " +
                            "check your connection and tap the day again."
                    } else {
                        LocalPlaylistStore.savePlaylist("Advent Day $day", songs)
                        DecemberStore.claim(day)
                        message = "Day $day: a seasonal playlist was added " +
                            "to your library playlists."
                    }
                }
            }
        }
    }

    Column {
        SectionTitle("Advent surprises")
        val seasonState = WinterSeason.adventDayState(1, today)
        Text(
            text = when (seasonState) {
                AdventDayState.BEFORE_SEASON ->
                    "Advent starts on December 1 — one surprise a day until Christmas."
                AdventDayState.AFTER_SEASON ->
                    "This year's Advent has ended. Everything you claimed stays yours."
                else ->
                    "One surprise a day, December 1 to 25. Missed days stay " +
                        "claimable — nothing is lost by being late."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        // A plain grid of rows rather than a lazy grid: the calendar is a
        // fixed 25 cells, and a lazy container inside the page's own lazy
        // column would need a guessed height that clips on wide screens.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (WinterSeason.ADVENT_FIRST_DAY..WinterSeason.ADVENT_LAST_DAY)
                .chunked(5)
                .forEach { week ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        week.forEach { day ->
                val state = WinterSeason.adventDayState(day, today)
                val isClaimed = day in claimed
                val available = state == AdventDayState.AVAILABLE && !isClaimed
                Box(
                    Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isClaimed -> MaterialTheme.colorScheme.primary
                                available -> MaterialTheme.colorScheme.surfaceVariant
                                else -> MaterialTheme.colorScheme.surfaceVariant
                                    .copy(alpha = 0.45f)
                            },
                        )
                        .then(
                            if (available) {
                                Modifier.clickable { claim(day) }
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = day.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.W800,
                            color = when {
                                isClaimed -> MaterialTheme.colorScheme.onPrimary
                                available -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Icon(
                            imageVector = when {
                                isClaimed -> Icons.Rounded.Check
                                available -> Icons.Rounded.CardGiftcard
                                else -> Icons.Rounded.Lock
                            },
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = when {
                                isClaimed -> MaterialTheme.colorScheme.onPrimary
                                available -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        }
                    }
                    }
                }
            }
        }
        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Gift a playlist
// ---------------------------------------------------------------------------

@Composable
private fun GiftSection() {
    val playlists by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var selectedId by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var giftCode by remember { mutableStateOf<String?>(null) }
    var redeemCode by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val selected = playlists.firstOrNull { it.id == selectedId } ?: playlists.firstOrNull()

    Column {
        SectionTitle("Gift a playlist")
        Text(
            text = "Wrap one of your playlists with a short note into a code. " +
                "Whoever enters the code gets the playlist, with your note shown.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        if (playlists.isEmpty()) {
            Text(
                text = "You have no playlists on this device yet — " +
                    "save one and it can be wrapped here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            playlists.take(6).forEach { playlist ->
                val chosen = selected?.id == playlist.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (chosen) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                        )
                        .clickable {
                            selectedId = playlist.id
                            giftCode = null
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(
                            text = playlist.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.W600,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${playlist.songs.size} songs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it.take(140)
                    giftCode = null
                },
                label = { Text("Add a note") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                maxLines = 3,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    selected?.let { playlist ->
                        giftCode = PlaylistGift.encode(playlist.title, note.trim(), playlist.songs)
                    }
                },
                enabled = selected != null && selected.songs.isNotEmpty(),
            ) { Text("Make gift code") }
            giftCode?.let { code ->
                val wrapped = selected?.let {
                    PlaylistGift.wrappedCount(it.title, note.trim(), it.songs)
                } ?: 0
                Spacer(Modifier.height(10.dp))
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(code)) }) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("  Copy code")
                    }
                    Text(
                        text = "  Carries $wrapped songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Have a gift code?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.W700,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = redeemCode,
            onValueChange = { redeemCode = it },
            label = { Text("Gift code") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            maxLines = 3,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                val gift = PlaylistGift.decode(redeemCode)
                if (gift == null) {
                    message = "That gift code could not be read — " +
                        "check it was copied in full."
                } else {
                    LocalPlaylistStore.savePlaylist(gift.title, gift.songs)
                    message = buildString {
                        append("Playlist added: ${gift.title} (${gift.songs.size} songs).")
                        if (gift.note.isNotBlank()) append(" Note: ${gift.note}")
                    }
                    redeemCode = ""
                }
            },
            enabled = redeemCode.isNotBlank(),
        ) { Text("Add playlist") }
        message?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// New Year countdown
// ---------------------------------------------------------------------------

@Composable
private fun CountdownSection(
    today: LocalDate,
    onPlayCountdownSong: (Song, Long) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Song>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Song?>(null) }
    var momentSec by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    val targetYear = if (today.monthValue == 1) today.year - 1 else today.year
    val target = remember(targetYear) { WinterSeason.newYearMidnight(targetYear) }
    val durationMs = picked?.durationText?.let { parseDurationText(it) }?.times(1000L)
    val momentMs = (momentSec * 1000f).toLong()
    val plan = WinterSeason.countdownPlan(now, target, momentMs, durationMs)

    LaunchedEffect(armed, picked?.videoId) {
        while (armed) {
            now = LocalDateTime.now()
            val current = WinterSeason.countdownPlan(now, target, momentMs, durationMs)
            val song = picked
            if (song != null) {
                when (current) {
                    is CountdownPlan.InWindow -> {
                        armed = false
                        onPlayCountdownSong(song, current.playFromMs)
                    }
                    is CountdownPlan.Ready -> Unit
                    else -> armed = false
                }
            }
            delay(250)
        }
    }
    LaunchedEffect(picked?.videoId) {
        // A picked song re-reads the plan against a fresh clock, and keeps
        // re-reading it slowly so the plan text follows the evening on its
        // own (the armed loop above ticks faster when it matters).
        now = LocalDateTime.now()
        while (picked != null && !armed) {
            delay(5_000)
            now = LocalDateTime.now()
        }
    }

    Column {
        SectionTitle("New Year countdown")
        Text(
            text = "Pick a song and the moment in it that should land exactly " +
                "at midnight on December 31. The app works out when to press play.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search for a song") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                if (query.isBlank() || searching) return@OutlinedButton
                searching = true
                scope.launch {
                    results = runCatching {
                        YtMusicRepository.search(query, SearchFilter.SONGS)
                            .getOrNull()
                            .orEmpty()
                            .mapNotNull { result ->
                                when (result) {
                                    is SearchResult.TopTrack -> result.song
                                    is SearchResult.Track -> result.song
                                    else -> null
                                }
                            }
                            .distinctBy { it.videoId }
                            .take(8)
                    }.getOrDefault(emptyList())
                    searching = false
                }
            },
            enabled = query.isNotBlank() && !searching,
        ) { Text(if (searching) "Searching" else "Search") }
        results.forEach { song ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        picked = song
                        results = emptyList()
                        momentSec = 0f
                        armed = false
                    }
                    .padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.padding(start = 10.dp)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.W600,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(song.artist, song.durationText).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        val song = picked
        if (song != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Countdown song: ${song.title}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
            )
            val maxSec = ((durationMs ?: 600_000L) / 1000L).toFloat().coerceIn(30f, 3600f)
            Text(
                text = "The moment: ${formatClock(momentSec.toLong())} into the song",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Slider(
                value = momentSec.coerceIn(0f, maxSec),
                onValueChange = {
                    momentSec = it
                    armed = false
                    now = LocalDateTime.now()
                },
                valueRange = 0f..maxSec,
            )
            val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm:ss") }
            Text(
                text = when (plan) {
                    is CountdownPlan.Invalid ->
                        "That moment is past the end of the song — pick an earlier one."
                    is CountdownPlan.Ready ->
                        "Press play at ${plan.startAt.format(timeFormat)} on December 31 " +
                            "and the moment lands on midnight."
                    is CountdownPlan.InWindow ->
                        "The start time has passed, but starting the song now from " +
                            "${formatClock(plan.playFromMs / 1000)} still lands the " +
                            "moment on midnight."
                    CountdownPlan.Passed ->
                        "Midnight has passed — see you next year."
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (plan) {
                    is CountdownPlan.Ready -> Button(
                        onClick = {
                            armed = true
                            now = LocalDateTime.now()
                        },
                        enabled = !armed,
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(if (armed) "  Countdown armed" else "  Arm the countdown")
                    }
                    is CountdownPlan.InWindow -> Button(
                        onClick = { onPlayCountdownSong(song, plan.playFromMs) },
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("  Start now")
                    }
                    else -> Unit
                }
                if (armed) {
                    OutlinedButton(onClick = { armed = false }) { Text("Cancel") }
                }
            }
            if (armed) {
                Text(
                    text = "Counting down — keep this page open and the song " +
                        "starts by itself at the right second.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Text(
                text = "Keep Sonariq open on this page for an exact start. " +
                    "A closed app cannot start the song by itself.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/** "3:45" or "1:02:33" to whole seconds; null when the text is not a duration. */
private fun parseDurationText(text: String): Long? {
    val parts = text.trim().split(":")
    if (parts.isEmpty() || parts.size > 3) return null
    val numbers = parts.map { it.trim().toLongOrNull() ?: return null }
    return numbers.fold(0L) { acc, value -> acc * 60 + value }
}

private fun formatClock(totalSeconds: Long): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

/**
 * The Home card that opens the December room, shown in the Home page's top
 * row while the season is in force.
 */
@Composable
fun DecemberHomeCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF0E5C36), Color(0xFF123B2A), Color(0xFF3E2A12)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.CardGiftcard,
                        contentDescription = null,
                        tint = Color(0xFFF2C14E),
                        modifier = Modifier.size(19.dp),
                    )
                }
                Text(
                    text = "December is here",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W800,
                    color = Color.White,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            Text(
                text = "Advent surprises, seasonal shelves and your year in music",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = "Open December",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.W700,
                color = Color(0xFFF2C14E),
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}
