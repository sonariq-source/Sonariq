package com.music.sonariq.ui.replay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.sonariq.R
import com.music.sonariq.ui.components.Eyebrow
import com.music.sonariq.data.model.ROW_ART_PX
import com.music.sonariq.data.model.artworkAt
import com.music.sonariq.data.spotify.LocalPlaylistStore
import com.music.sonariq.data.stats.ListeningStats
import com.music.sonariq.data.stats.PlaylistRank
import com.music.sonariq.data.stats.ReplayPeriod
import com.music.sonariq.data.stats.ReplaySummary
import com.music.sonariq.data.stats.SoundStatus
import com.music.sonariq.data.stats.SoundStatusResult
import com.music.sonariq.data.stats.StatusMetric
import com.music.sonariq.data.stats.WrappedPlace
import com.music.sonariq.data.stats.YearHighlight
import com.music.sonariq.data.stats.YearStart
import com.music.sonariq.data.stats.listeningPlaceFor
import com.music.sonariq.data.stats.rankPlaylists
import com.music.sonariq.data.stats.soundStatusFor
import com.music.sonariq.data.stats.yearHighlightOf
import com.music.sonariq.ui.player.MeshGradientBackground
import com.music.sonariq.ui.player.rememberArtworkColors
import com.music.sonariq.ui.stats.renderWrappedCard
import com.music.sonariq.ui.stats.shareStatsCard
import com.music.sonariq.ui.theme.AccentRed
import com.music.sonariq.ui.theme.SonariqGreen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Annual Wrapped: the calendar year as a tap-through story — total
 * minutes, top songs, top artists and top genres, all from the real
 * [ListeningStats] year summary.
 *
 * The story grammar is the Replay's (tap right to advance, left to go back,
 * hold to pause, auto-advance, cross to leave) and the last card shares the
 * Wrapped picture rendered by [renderWrappedCard]. A year with no listening
 * gets an honest empty state, never fabricated numbers.
 */
@Composable
fun WrappedScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val year = remember { LocalDate.now().year }
    var summary by remember { mutableStateOf<ReplaySummary?>(null) }
    var discovery by remember {
        mutableStateOf<com.music.sonariq.data.stats.RankedEntry?>(null)
    }
    var loading by remember { mutableStateOf(true) }
    var sharing by remember { mutableStateOf(false) }
    var showParty by remember { mutableStateOf(false) }
    // The newer cards' material, all read from the same year summary.
    var status by remember { mutableStateOf<SoundStatusResult?>(null) }
    var place by remember { mutableStateOf<WrappedPlace?>(null) }
    var playlistRanks by remember { mutableStateOf<List<PlaylistRank>>(emptyList()) }
    var yearStart by remember { mutableStateOf<YearStart?>(null) }
    var streak by remember { mutableStateOf(0) }
    var artistLastPlayed by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var pastYears by remember { mutableStateOf<List<YearHighlight>>(emptyList()) }

    // Everything beyond the original cards, loaded off the year summary in
    // one pass so the story never waits on a second spinner.
    val loadExtras: suspend (ReplaySummary) -> Unit = { yearSummary ->
        status = soundStatusFor(yearSummary)
        place = listeningPlaceFor(yearSummary.genres, yearSummary.peakHour)
        playlistRanks = rankPlaylists(
            LocalPlaylistStore.playlists.value.map { playlist ->
                playlist.title to playlist.songs.map { song -> song.videoId }
            },
            yearSummary.songs.associate { ranked -> ranked.song.videoId to ranked.plays },
        )
        yearStart = ListeningStats.yearStart(year)
        streak = ListeningStats.longestStreak()
        artistLastPlayed = ListeningStats.artistLastPlayed()
        val earlier = ListeningStats.months().map { it.year }.distinct()
            .filter { it < year }.sortedDescending().take(3)
        pastYears = earlier.mapNotNull { past ->
            ListeningStats.summaryForYear(past)?.let { yearHighlightOf(past, it) }
        }
    }

    LaunchedEffect(Unit) {
        summary = withContext(Dispatchers.IO) { ListeningStats.summary(ReplayPeriod.THIS_YEAR) }
        // The discovery page reads the year against all time: an artist
        // whose plays all landed this year was found this year.
        discovery = withContext(Dispatchers.IO) {
            val yearSummary = ListeningStats.summary(ReplayPeriod.THIS_YEAR)
            val allTime = ListeningStats.summary(ReplayPeriod.ALL_TIME)
            com.music.sonariq.data.stats.biggestDiscovery(yearSummary, allTime)
        }
        summary?.takeIf { !it.isEmpty }?.let { current ->
            withContext(Dispatchers.IO) { loadExtras(current) }
        }
        loading = false
        // The history can be wiped while the story is open — reload rather
        // than keep showing numbers that no longer exist.
        ListeningStats.cleared.drop(1).collect {
            summary = withContext(Dispatchers.IO) { ListeningStats.summary(ReplayPeriod.THIS_YEAR) }
            discovery = withContext(Dispatchers.IO) {
                val yearSummary = ListeningStats.summary(ReplayPeriod.THIS_YEAR)
                val allTime = ListeningStats.summary(ReplayPeriod.ALL_TIME)
                com.music.sonariq.data.stats.biggestDiscovery(yearSummary, allTime)
            }
            summary?.takeIf { !it.isEmpty }?.let { current ->
                withContext(Dispatchers.IO) { loadExtras(current) }
            }
        }
    }

    fun share() {
        if (sharing) return
        sharing = true
        scope.launch {
            runCatching {
                val bitmap = renderWrappedCard(context, year)
                shareStatsCard(context, bitmap)
            }
            sharing = false
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1511)),
    ) {
        when {
            // The party is its own screen, not a story card: while it is up
            // the story (and its auto-advance) simply is not composed.
            showParty -> WrappedPartyScreen(onClose = { showParty = false })
            loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
            }
            summary == null || summary!!.isEmpty -> WrappedEmpty(year, onClose)
            else -> WrappedStory(
                summary = summary!!,
                year = year,
                sharing = sharing,
                discovery = discovery,
                status = status,
                place = place,
                playlistRanks = playlistRanks,
                yearStart = yearStart,
                streak = streak,
                artistLastPlayed = artistLastPlayed,
                pastYears = pastYears,
                onClose = onClose,
                onShare = ::share,
                onOpenParty = { showParty = true },
            )
        }
    }
}

/** The honest state: a year with no listening has no Wrapped to show. */
@Composable
private fun WrappedEmpty(year: Int, onClose: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Eyebrow(text = stringResource(R.string.wrapped))
        Spacer(Modifier.height(8.dp))
        Text(
            text = year.toString(),
            style = MaterialTheme.typography.displayLarge,
            fontSize = 64.sp,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.wrapped_empty_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.wrapped_empty_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onClose,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentRed,
                contentColor = Color.White,
            ),
        ) {
            Text(stringResource(R.string.close_wrapped))
        }
    }
}

private enum class WrappedPage {
    INTRO, MINUTES, SONGS, ARTISTS, TRADING_CARDS, GENRES, ALBUM_CRATE, PLAYLISTS,
    SOUND_STATUS, LISTENING_PLACE, RECEIPTS, INTRO_TRACK, TIME_MACHINE, DISCOVERY, SHARE,
}

@Composable
private fun WrappedStory(
    summary: ReplaySummary,
    year: Int,
    sharing: Boolean,
    discovery: com.music.sonariq.data.stats.RankedEntry?,
    status: SoundStatusResult?,
    place: WrappedPlace?,
    playlistRanks: List<PlaylistRank>,
    yearStart: YearStart?,
    streak: Int,
    artistLastPlayed: Map<String, Long>,
    pastYears: List<YearHighlight>,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenParty: () -> Unit,
) {
    val pages = remember(summary, discovery, status, place, playlistRanks, yearStart, pastYears) {
        WrappedPage.entries.filter { page ->
            when (page) {
                WrappedPage.TRADING_CARDS -> summary.artists.isNotEmpty()
                WrappedPage.GENRES -> summary.genres.isNotEmpty()
                WrappedPage.ALBUM_CRATE -> summary.albums.isNotEmpty()
                WrappedPage.PLAYLISTS -> playlistRanks.isNotEmpty()
                WrappedPage.SOUND_STATUS -> status != null
                WrappedPage.LISTENING_PLACE -> place != null
                WrappedPage.INTRO_TRACK -> yearStart != null
                WrappedPage.TIME_MACHINE -> pastYears.isNotEmpty()
                WrappedPage.DISCOVERY -> discovery != null
                else -> true
            }
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    var held by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val current by remember { derivedStateOf { pagerState.settledPage } }

    fun goTo(target: Int, animate: Boolean) {
        val next = target.coerceIn(0, pages.lastIndex)
        scope.launch {
            progress.snapTo(0f)
            if (animate) pagerState.animateScrollToPage(next) else pagerState.scrollToPage(next)
        }
    }

    fun step(forward: Boolean) {
        val settled = pagerState.settledPage
        // On the last card, forward tap closes rather than staying put — the
        // same reading the Replay stories make.
        if (forward && settled == pages.lastIndex) {
            scope.launch { onClose() }
            return
        }
        goTo(settled + if (forward) 1 else -1, animate = false)
    }

    LaunchedEffect(current) { progress.snapTo(0f) }
    LaunchedEffect(current, held, sharing) {
        if (held || sharing) return@LaunchedEffect
        if (current == pages.lastIndex) {
            progress.animateTo(1f, tween(PAGE_MILLIS.toInt(), easing = LinearEasing))
            scope.launch { onClose() }
            return@LaunchedEffect
        }
        val remaining = ((1f - progress.value) * PAGE_MILLIS).toInt().coerceAtLeast(0)
        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
        goTo(current + 1, animate = true)
    }

    val page = pages.getOrElse(current) { WrappedPage.INTRO }
    // The year's own colours: the mesh is drawn from the top song's artwork,
    // the way the Replay page is washed in its lead track.
    val palette = rememberArtworkColors(summary.songs.firstOrNull()?.song?.thumbnailUrl)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1511))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        held = true
                        tryAwaitRelease()
                        held = false
                    },
                    // Deliberately empty: without it every press-and-release
                    // reports as a tap, so holding to pause would turn the page
                    // the moment the finger came off.
                    onLongPress = {},
                    onTap = { offset -> step(offset.x >= size.width * BACK_ZONE) },
                )
            },
    ) {
        MeshGradientBackground(palette = palette, trackKey = page.name, animated = false)
        // Ink for the white type, weighted to the headline and the controls.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.45f),
                        0.35f to Color.Black.copy(alpha = 0.10f),
                        1.0f to Color.Black.copy(alpha = 0.34f),
                    ),
                ),
        )

        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { index ->
            WrappedStoryPage(
                page = pages[index],
                summary = summary,
                year = year,
                sharing = sharing,
                discovery = discovery,
                status = status,
                place = place,
                playlistRanks = playlistRanks,
                yearStart = yearStart,
                streak = streak,
                artistLastPlayed = artistLastPlayed,
                pastYears = pastYears,
                onShare = onShare,
                onOpenParty = onOpenParty,
            )
        }

        WrappedChrome(
            year = year,
            count = pages.size,
            current = current,
            progress = progress.value,
            onClose = onClose,
        )
    }
}

/** The furniture that doesn't move between cards: the cross, the segments, the title. */
@Composable
private fun WrappedChrome(
    year: Int,
    count: Int,
    current: Int,
    progress: Float,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.close_wrapped),
                tint = Color.White,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(4.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(count) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(
                                when {
                                    index < current -> 1f
                                    index > current -> 0f
                                    else -> progress
                                }.coerceIn(0f, 1f),
                            )
                            .height(2.5.dp)
                            .background(Color.White),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Wrapped '${year % 100}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(width = 26.dp, height = 17.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = "Sonariq",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}

// ── One card ────────────────────────────────────────────────────────────────

@Composable
private fun WrappedStoryPage(
    page: WrappedPage,
    summary: ReplaySummary,
    year: Int,
    sharing: Boolean,
    discovery: com.music.sonariq.data.stats.RankedEntry?,
    status: SoundStatusResult?,
    place: WrappedPlace?,
    playlistRanks: List<PlaylistRank>,
    yearStart: YearStart?,
    streak: Int,
    artistLastPlayed: Map<String, Long>,
    pastYears: List<YearHighlight>,
    onShare: () -> Unit,
    onOpenParty: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = CHROME_HEIGHT, bottom = 18.dp),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize()) {
                when (page) {
                    WrappedPage.INTRO -> WrappedIntro(summary, year)
                    WrappedPage.MINUTES -> WrappedMinutes(summary)
                    WrappedPage.SONGS -> WrappedSongs(summary, year)
                    WrappedPage.ARTISTS -> WrappedArtists(summary, year)
                    WrappedPage.TRADING_CARDS -> WrappedTradingCards(summary, artistLastPlayed)
                    WrappedPage.GENRES -> WrappedGenres(summary, year)
                    WrappedPage.ALBUM_CRATE -> WrappedAlbumCrate(summary)
                    WrappedPage.PLAYLISTS -> WrappedPlaylists(playlistRanks)
                    WrappedPage.SOUND_STATUS -> status?.let { WrappedSoundStatus(summary, it) }
                    WrappedPage.LISTENING_PLACE -> place?.let { WrappedListeningPlace(summary, it) }
                    WrappedPage.RECEIPTS -> WrappedReceipts(summary, streak)
                    WrappedPage.INTRO_TRACK -> yearStart?.let { WrappedIntroTrack(it) }
                    WrappedPage.TIME_MACHINE -> WrappedTimeMachine(summary, pastYears)
                    WrappedPage.DISCOVERY -> discovery?.let { WrappedDiscovery(it) }
                    WrappedPage.SHARE -> WrappedShareCard(summary, sharing, onShare, onOpenParty)
                }
            }
        }
        if (page != WrappedPage.SHARE) {
            // The share button is on every card, not only the last one: the
            // card somebody wants to send is whichever one surprised them.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable(enabled = !sharing, onClick = onShare),
                    contentAlignment = Alignment.Center,
                ) {
                    if (sharing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = stringResource(R.string.share_wrapped),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.height(44.dp))
        }
    }
}

/** The sentence at the top of every card: the number set bold inside dim prose. */
@Composable
private fun WrappedHeadline(parts: List<HeadlineRun>) {
    Text(
        text = buildAnnotatedString {
            parts.forEach { run ->
                withStyle(
                    SpanStyle(
                        fontWeight = if (run.bold) FontWeight.W800 else FontWeight.W600,
                        color = if (run.bold) Color.White else Color.White.copy(alpha = 0.62f),
                    ),
                ) { append(run.text) }
            }
        },
        style = MaterialTheme.typography.displayLarge,
        fontSize = 30.sp,
        lineHeight = 37.sp,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun headline(vararg parts: Pair<String, Boolean>): List<HeadlineRun> =
    parts.map { HeadlineRun(it.first, it.second) }

@Composable
private fun ColumnScope.WrappedIntro(summary: ReplaySummary, year: Int) {
    val context = LocalContext.current
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_intro_start) to false,
            context.getString(R.string.wrapped_intro_title, year % 100) to true,
            context.getString(R.string.wrapped_intro_end) to false,
        ),
    )
    Spacer(Modifier.weight(1f))
    WrappedCollage(summary)
    Spacer(Modifier.weight(1f))
    Text(
        text = stringResource(R.string.replay_private_counting),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.5f),
    )
}

@Composable
private fun ColumnScope.WrappedMinutes(summary: ReplaySummary) {
    val context = LocalContext.current
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_minutes_start) to false,
            grouped(summary.minutes) to true,
            context.getString(R.string.wrapped_minutes_end) to false,
        ),
    )
    Spacer(Modifier.weight(1f))
    WrappedBigStat(grouped(summary.minutes), stringResource(R.string.minutes_listened))
    WrappedBigStat(
        context.resources.getQuantityString(
            R.plurals.replay_play_count,
            summary.totalPlays,
            grouped(summary.totalPlays.toLong()),
        ),
        stringResource(R.string.top_songs),
    )
    summary.peakHour?.let {
        WrappedBigStat(formatHour(context, it), stringResource(R.string.when_you_listen_the_most))
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun WrappedBigStat(value: String, label: String) {
    Column(Modifier.padding(bottom = 22.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.58f),
        )
    }
}

/**
 * A number one with its runners-up: the hero is the answer, the list is the
 * evidence. The same card for songs and artists — only the noun changes.
 */
@Composable
private fun ColumnScope.WrappedLeaderboard(
    parts: List<HeadlineRun>,
    rows: List<ReplayRow>,
    circular: Boolean,
) {
    val context = LocalContext.current
    val lead = rows.firstOrNull() ?: return
    val shape = if (circular) CircleShape else RoundedCornerShape(10.dp)
    WrappedHeadline(parts)
    Spacer(Modifier.height(18.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        WrappedCover(lead.artworkUrl, 108.dp, shape)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = lead.title,
                style = MaterialTheme.typography.headlineMedium,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.W800,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            lead.subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${formatListening(context, lead.ms)} · " + context.resources.getQuantityString(
                    R.plurals.replay_play_count,
                    lead.plays,
                    grouped(lead.plays.toLong()),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.55f),
            )
        }
    }
    Spacer(Modifier.weight(1f))
    rows.drop(1).forEach { row ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WrappedRankBadge(row.rank)
            if (circular || row.artworkUrl != null) {
                WrappedCover(row.artworkUrl, 36.dp, shape)
                Spacer(Modifier.width(12.dp))
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Text(
                text = row.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.W600,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatListening(context, row.ms),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun ColumnScope.WrappedSongs(summary: ReplaySummary, year: Int) {
    val context = LocalContext.current
    WrappedLeaderboard(
        parts = headline(
            context.getString(R.string.wrapped_songs_start) to false,
            context.getString(R.string.wrapped_songs_mid) to true,
            context.getString(R.string.wrapped_songs_end, year) to false,
        ),
        rows = summary.songRows(5),
        circular = false,
    )
}

@Composable
private fun ColumnScope.WrappedArtists(summary: ReplaySummary, year: Int) {
    val context = LocalContext.current
    WrappedLeaderboard(
        parts = headline(
            context.getString(R.string.wrapped_artists_start) to false,
            context.getString(R.string.wrapped_artists_mid) to true,
            context.getString(R.string.wrapped_artists_end, year) to false,
        ),
        rows = summary.artistRows(5),
        circular = true,
    )
}

/**
 * The discovery card: the artist the year genuinely introduced — every play
 * on record landed this year (see biggestDiscovery in the stats layer).
 * The page only exists when such an artist does; a year of old favourites
 * skips it entirely.
 */
@Composable
private fun ColumnScope.WrappedDiscovery(
    discovery: com.music.sonariq.data.stats.RankedEntry,
) {
    val context = LocalContext.current
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_discovery_start) to false,
            discovery.title to true,
        ),
    )
    Spacer(Modifier.weight(1f))
    WrappedBigStat(
        context.resources.getQuantityString(
            R.plurals.replay_play_count,
            discovery.plays,
            grouped(discovery.plays.toLong()),
        ),
        stringResource(R.string.wrapped_discovery_first_heard),
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ColumnScope.WrappedGenres(summary: ReplaySummary, year: Int) {
    val context = LocalContext.current
    val rows = summary.genreRows(5)
    val lead = rows.firstOrNull() ?: return
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_genres_start) to false,
            context.getString(R.string.wrapped_genres_mid) to true,
            context.getString(R.string.wrapped_genres_end, year) to false,
        ),
    )
    Spacer(Modifier.weight(1f))
    Text(
        text = lead.title,
        style = MaterialTheme.typography.displayLarge,
        fontSize = 56.sp,
        lineHeight = 58.sp,
        fontWeight = FontWeight.W800,
        color = Color.White,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        text = formatListening(context, lead.ms),
        style = MaterialTheme.typography.titleMedium,
        color = Color.White.copy(alpha = 0.6f),
    )
    Spacer(Modifier.height(22.dp))
    rows.drop(1).forEach { row ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WrappedRankBadge(row.rank)
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W600,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatListening(context, row.ms),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.45f),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ColumnScope.WrappedShareCard(
    summary: ReplaySummary,
    sharing: Boolean,
    onShare: () -> Unit,
    onOpenParty: () -> Unit,
) {
    val context = LocalContext.current
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_share_start) to false,
            context.getString(R.string.wrapped_share_mid) to true,
            context.getString(R.string.wrapped_share_end) to false,
        ),
    )
    Spacer(Modifier.height(20.dp))
    WrappedRecapLine(stringResource(R.string.minutes), formatMinutes(summary.totalMs))
    summary.songs.firstOrNull()?.let { WrappedRecapLine(stringResource(R.string.top_song), it.song.title) }
    summary.artists.firstOrNull()?.let { WrappedRecapLine(stringResource(R.string.top_artist), it.title) }
    summary.genres.firstOrNull()?.let { WrappedRecapLine(stringResource(R.string.top_genre), it.title) }
    Spacer(Modifier.weight(1f))
    Text(
        text = stringResource(R.string.wrapped_share_hint),
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.55f),
    )
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = onShare,
        enabled = !sharing,
        colors = ButtonDefaults.buttonColors(
            containerColor = AccentRed,
            contentColor = Color.White,
        ),
        modifier = Modifier.fillMaxWidth().height(54.dp),
    ) {
        if (sharing) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = Color.White,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.IosShare,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.share_wrapped),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    // The quieter second door: comparing years with friends, in the same
    // story rather than off in a settings page.
    OutlinedButton(
        onClick = onOpenParty,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) {
        Text(
            text = stringResource(R.string.wrapped_party_button),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.W600,
        )
    }
}

@Composable
private fun WrappedRecapLine(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.W700,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

// ── The newer cards ─────────────────────────────────────────────────────────

/** A short date for a last-played stamp: "14 Aug". */
private fun formatShortDate(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

/** A [LocalDate] said in full: "14 August". */
private fun formatFullDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))

/**
 * The trading cards: the year's top artist dealt as a collectible — artwork
 * full-bleed, an emerald foil edge, the numbers that make it rare — with the
 * next two artists as smaller cards in the same hand.
 */
@Composable
private fun ColumnScope.WrappedTradingCards(
    summary: ReplaySummary,
    artistLastPlayed: Map<String, Long>,
) {
    val context = LocalContext.current
    val artists = summary.artistRows(3)
    val hero = artists.firstOrNull() ?: return
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_cards_start) to false,
            context.getString(R.string.wrapped_cards_mid) to true,
            context.getString(R.string.wrapped_cards_end) to false,
        ),
    )
    Spacer(Modifier.height(18.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.08f)),
    ) {
        if (hero.artworkUrl != null) {
            AsyncImage(
                model = hero.artworkUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.35f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = 0.82f),
                ),
            ),
        )
        // The foil edge: a single emerald line across the top of the card.
        Box(
            Modifier.fillMaxWidth().height(3.dp)
                .background(SonariqGreen),
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(18.dp),
        ) {
            Text(
                text = hero.title,
                style = MaterialTheme.typography.displayLarge,
                fontSize = 38.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.W800,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            val sharePct = if (summary.totalMs > 0) {
                (hero.ms * 100 / summary.totalMs).toInt()
            } else {
                0
            }
            Text(
                text = listOf(
                    context.resources.getQuantityString(
                        R.plurals.replay_play_count,
                        hero.plays,
                        grouped(hero.plays.toLong()),
                    ),
                    formatListening(context, hero.ms),
                    context.getString(R.string.wrapped_share_of_listening, sharePct),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.W600,
                color = SonariqGreen,
            )
            artistLastPlayed[hero.title.lowercase(Locale.ROOT)]?.let { last ->
                Text(
                    text = context.getString(R.string.wrapped_last_played, formatShortDate(last)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    artists.drop(1).forEach { artist ->
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, SonariqGreen.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WrappedCover(artist.artworkUrl, 52.dp, CircleShape)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = artist.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W700,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatListening(context, artist.ms)} · " +
                        context.resources.getQuantityString(
                            R.plurals.replay_play_count,
                            artist.plays,
                            grouped(artist.plays.toLong()),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
            artistLastPlayed[artist.title.lowercase(Locale.ROOT)]?.let { last ->
                Text(
                    text = formatShortDate(last),
                    style = MaterialTheme.typography.labelMedium,
                    color = SonariqGreen,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    Spacer(Modifier.weight(1f))
}

/**
 * The album crate: sleeves in a row, each with its record peeking out from
 * behind the top edge — the way a crate actually looks when you flip through.
 */
@Composable
private fun ColumnScope.WrappedAlbumCrate(summary: ReplaySummary) {
    val context = LocalContext.current
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_crate_start) to false,
            context.getString(R.string.wrapped_crate_mid) to true,
            context.getString(R.string.wrapped_crate_end) to false,
        ),
    )
    Spacer(Modifier.weight(1f))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        items(summary.albumRows(10)) { album ->
            Column(Modifier.width(150.dp)) {
                Box(Modifier.width(150.dp).height(176.dp)) {
                    // The disc, peeking about a fifth of itself above the sleeve.
                    Box(
                        Modifier
                            .size(126.dp)
                            .align(Alignment.TopCenter)
                            .clip(CircleShape)
                            .background(Color(0xFF101010))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(SonariqGreen.copy(alpha = 0.85f)),
                        )
                    }
                    Box(Modifier.align(Alignment.BottomCenter)) {
                        WrappedCover(album.artworkUrl, 150.dp, RoundedCornerShape(8.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W700,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                album.subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${formatListening(context, album.ms)} · " +
                        context.resources.getQuantityString(
                            R.plurals.replay_play_count,
                            album.plays,
                            grouped(album.plays.toLong()),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.5f),
                )
            }
        }
    }
    Spacer(Modifier.weight(1f))
}

/**
 * The playlist chart. The figure is plays of the playlist's own songs this
 * year — the headline says so, because a playlist itself is never played.
 */
@Composable
private fun ColumnScope.WrappedPlaylists(ranks: List<PlaylistRank>) {
    val context = LocalContext.current
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_playlists_start) to false,
            context.getString(R.string.wrapped_playlists_mid) to true,
            context.getString(R.string.wrapped_playlists_end) to false,
        ),
    )
    Spacer(Modifier.height(22.dp))
    ranks.forEachIndexed { index, rank ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WrappedRankBadge(index + 1)
            Column(Modifier.weight(1f)) {
                Text(
                    text = rank.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W700,
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = context.getString(
                        R.string.wrapped_playlist_songs_heard,
                        rank.songsHeard,
                        rank.songCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                )
            }
            Text(
                text = grouped(rank.plays.toLong()),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.W800,
                color = Color.White,
            )
        }
    }
    Spacer(Modifier.weight(1f))
}

/** The status name's string, by status. */
private fun statusNameRes(status: SoundStatus): Int = when (status) {
    SoundStatus.DEVOTED -> R.string.wrapped_status_devoted
    SoundStatus.ON_REPEAT -> R.string.wrapped_status_on_repeat
    SoundStatus.WANDERER -> R.string.wrapped_status_wanderer
    SoundStatus.EXPLORER -> R.string.wrapped_status_explorer
    SoundStatus.DEEP_DIVER -> R.string.wrapped_status_deep_diver
    SoundStatus.ALL_ROUNDER -> R.string.wrapped_status_all_rounder
}

/** The one line that says what the status means, by status. */
private fun statusExplainerRes(status: SoundStatus): Int = when (status) {
    SoundStatus.DEVOTED -> R.string.wrapped_status_devoted_explainer
    SoundStatus.ON_REPEAT -> R.string.wrapped_status_on_repeat_explainer
    SoundStatus.WANDERER -> R.string.wrapped_status_wanderer_explainer
    SoundStatus.EXPLORER -> R.string.wrapped_status_explorer_explainer
    SoundStatus.DEEP_DIVER -> R.string.wrapped_status_deep_diver_explainer
    SoundStatus.ALL_ROUNDER -> R.string.wrapped_status_all_rounder_explainer
}

/** The earned sentence for a status, and the part of it that is the number. */
private fun statusMetricSentence(
    context: android.content.Context,
    summary: ReplaySummary,
    result: SoundStatusResult,
): Pair<String, String> = when (result.metric) {
    StatusMetric.TOP_ARTIST_SHARE_PCT -> {
        val pct = result.metricValue.toInt()
        val artist = summary.artists.firstOrNull()?.title.orEmpty()
        context.getString(R.string.wrapped_status_metric_top_artist_share, pct, artist) to
            context.getString(R.string.wrapped_party_value_pct, pct)
    }
    StatusMetric.AVG_PLAYS_PER_SONG_X10 -> {
        val whole = result.metricValue % 10L == 0L
        val times = if (whole) {
            (result.metricValue / 10).toString()
        } else {
            String.format(Locale.US, "%.1f", result.metricValue / 10.0)
        }
        context.getString(R.string.wrapped_status_metric_avg_plays, times) to times
    }
    StatusMetric.DISTINCT_ARTISTS ->
        context.getString(R.string.wrapped_status_metric_distinct_artists, grouped(result.metricValue)) to
            grouped(result.metricValue)
    StatusMetric.DISTINCT_GENRES ->
        context.getString(R.string.wrapped_status_metric_distinct_genres, grouped(result.metricValue)) to
            grouped(result.metricValue)
    StatusMetric.PLAYS_PER_ARTIST ->
        context.getString(R.string.wrapped_status_metric_plays_per_artist, grouped(result.metricValue)) to
            grouped(result.metricValue)
    StatusMetric.TOTAL_PLAYS ->
        context.getString(R.string.wrapped_status_metric_total_plays, grouped(result.metricValue)) to
            grouped(result.metricValue)
}

/** A headline whose bold run is [bold] wherever it lands inside [sentence]. */
private fun boldInside(sentence: String, bold: String): List<HeadlineRun> {
    val at = sentence.indexOf(bold)
    if (at < 0 || bold.isEmpty()) return headline(sentence to false)
    return buildList {
        if (at > 0) add(HeadlineRun(sentence.substring(0, at), false))
        add(HeadlineRun(bold, true))
        val rest = sentence.substring(at + bold.length)
        if (rest.isNotEmpty()) add(HeadlineRun(rest, false))
    }
}

/**
 * The sound status: the year's listening habit given a name, worn large,
 * with the number that earned it underneath.
 */
@Composable
private fun ColumnScope.WrappedSoundStatus(summary: ReplaySummary, result: SoundStatusResult) {
    val context = LocalContext.current
    Text(
        text = stringResource(R.string.wrapped_status_intro),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.W600,
        color = Color.White.copy(alpha = 0.6f),
    )
    Spacer(Modifier.weight(1f))
    Box(
        Modifier
            .size(132.dp)
            .clip(CircleShape)
            .border(3.dp, SonariqGreen, CircleShape)
            .background(SonariqGreen.copy(alpha = 0.12f))
            .align(Alignment.CenterHorizontally),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(96.dp).clip(CircleShape)
                .border(1.5.dp, SonariqGreen.copy(alpha = 0.5f), CircleShape),
        )
    }
    Spacer(Modifier.height(26.dp))
    Text(
        text = stringResource(statusNameRes(result.status)),
        style = MaterialTheme.typography.displayLarge,
        fontSize = 52.sp,
        lineHeight = 54.sp,
        fontWeight = FontWeight.W800,
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(20.dp))
    val (sentence, number) = statusMetricSentence(context, summary, result)
    WrappedHeadline(boldInside(sentence, number))
    Spacer(Modifier.height(14.dp))
    Text(
        text = stringResource(statusExplainerRes(result.status)),
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White.copy(alpha = 0.6f),
    )
    Spacer(Modifier.weight(1f))
}

/** The place's name string, by place. */
private fun placeNameRes(place: WrappedPlace): Int = when (place) {
    WrappedPlace.GARAGE_STUDIO -> R.string.wrapped_place_garage_studio_name
    WrappedPlace.ROOFTOP_PARTY -> R.string.wrapped_place_rooftop_party_name
    WrappedPlace.NEON_CORNER -> R.string.wrapped_place_neon_corner_name
    WrappedPlace.WAREHOUSE_FLOOR -> R.string.wrapped_place_warehouse_floor_name
    WrappedPlace.BASEMENT_CLUB -> R.string.wrapped_place_basement_club_name
    WrappedPlace.CONCERT_HALL -> R.string.wrapped_place_concert_hall_name
    WrappedPlace.PORCH_FIELD -> R.string.wrapped_place_porch_field_name
    WrappedPlace.DINER_BOOTH -> R.string.wrapped_place_diner_booth_name
    WrappedPlace.STORM_HIGHWAY -> R.string.wrapped_place_storm_highway_name
    WrappedPlace.TRAIN_WINDOW -> R.string.wrapped_place_train_window_name
    WrappedPlace.STREET_FESTIVAL -> R.string.wrapped_place_street_festival_name
    WrappedPlace.ARCADE -> R.string.wrapped_place_arcade_name
    WrappedPlace.CHAPEL_DAWN -> R.string.wrapped_place_chapel_dawn_name
    WrappedPlace.NIGHT_BUS -> R.string.wrapped_place_night_bus_name
    WrappedPlace.SUNRISE_KITCHEN -> R.string.wrapped_place_sunrise_kitchen_name
    WrappedPlace.PARK_BENCH -> R.string.wrapped_place_park_bench_name
    WrappedPlace.BALCONY_STREET -> R.string.wrapped_place_balcony_street_name
}

/** The place's one-line description, by place. */
private fun placeDescRes(place: WrappedPlace): Int = when (place) {
    WrappedPlace.GARAGE_STUDIO -> R.string.wrapped_place_garage_studio_desc
    WrappedPlace.ROOFTOP_PARTY -> R.string.wrapped_place_rooftop_party_desc
    WrappedPlace.NEON_CORNER -> R.string.wrapped_place_neon_corner_desc
    WrappedPlace.WAREHOUSE_FLOOR -> R.string.wrapped_place_warehouse_floor_desc
    WrappedPlace.BASEMENT_CLUB -> R.string.wrapped_place_basement_club_desc
    WrappedPlace.CONCERT_HALL -> R.string.wrapped_place_concert_hall_desc
    WrappedPlace.PORCH_FIELD -> R.string.wrapped_place_porch_field_desc
    WrappedPlace.DINER_BOOTH -> R.string.wrapped_place_diner_booth_desc
    WrappedPlace.STORM_HIGHWAY -> R.string.wrapped_place_storm_highway_desc
    WrappedPlace.TRAIN_WINDOW -> R.string.wrapped_place_train_window_desc
    WrappedPlace.STREET_FESTIVAL -> R.string.wrapped_place_street_festival_desc
    WrappedPlace.ARCADE -> R.string.wrapped_place_arcade_desc
    WrappedPlace.CHAPEL_DAWN -> R.string.wrapped_place_chapel_dawn_desc
    WrappedPlace.NIGHT_BUS -> R.string.wrapped_place_night_bus_desc
    WrappedPlace.SUNRISE_KITCHEN -> R.string.wrapped_place_sunrise_kitchen_desc
    WrappedPlace.PARK_BENCH -> R.string.wrapped_place_park_bench_desc
    WrappedPlace.BALCONY_STREET -> R.string.wrapped_place_balcony_street_desc
}

/**
 * The listening place: where this year's music would live if it had an
 * address — named from the genres that ran it and the hour it keeps.
 */
@Composable
private fun ColumnScope.WrappedListeningPlace(summary: ReplaySummary, place: WrappedPlace) {
    val context = LocalContext.current
    Text(
        text = stringResource(R.string.wrapped_place_intro),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.W600,
        color = Color.White.copy(alpha = 0.6f),
    )
    Spacer(Modifier.weight(1f))
    Text(
        text = stringResource(placeNameRes(place)),
        style = MaterialTheme.typography.displayLarge,
        fontSize = 50.sp,
        lineHeight = 54.sp,
        fontWeight = FontWeight.W800,
        color = Color.White,
    )
    Spacer(Modifier.height(16.dp))
    Text(
        text = stringResource(placeDescRes(place)),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.W600,
        color = SonariqGreen,
    )
    Spacer(Modifier.height(22.dp))
    val topGenre = summary.genres.firstOrNull()?.title
    val because = when {
        topGenre != null -> context.getString(R.string.wrapped_place_because_genre, topGenre)
        summary.peakHour != null ->
            context.getString(R.string.wrapped_place_because_hour, formatHour(context, summary.peakHour!!))
        else -> null
    }
    because?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.6f),
        )
    }
    Spacer(Modifier.weight(1f))
}

/** One dashed rule across the receipt, drawn rather than typed. */
@Composable
private fun ReceiptDivider() {
    Canvas(Modifier.fillMaxWidth().height(1.5.dp)) {
        drawLine(
            color = Color(0xFF9A938A),
            start = androidx.compose.ui.geometry.Offset(0f, 0f),
            end = androidx.compose.ui.geometry.Offset(size.width, 0f),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                floatArrayOf(8f, 6f),
            ),
        )
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF5A554E),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.W700,
            color = Color(0xFF1C1A17),
        )
    }
}

/**
 * The receipts: the whole year itemised on one paper card, the way a till
 * would print it — cream stock, dark ink, dashed rules.
 */
@Composable
private fun ColumnScope.WrappedReceipts(summary: ReplaySummary, streak: Int) {
    val context = LocalContext.current
    Spacer(Modifier.weight(1f))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFFFFFBF1))
            .padding(horizontal = 22.dp, vertical = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.wrapped_receipt_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.W800,
            color = Color(0xFF1C1A17),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        ReceiptDivider()
        Spacer(Modifier.height(10.dp))
        ReceiptRow(
            stringResource(R.string.wrapped_receipt_total_minutes),
            grouped(summary.minutes),
        )
        ReceiptRow(
            stringResource(R.string.wrapped_receipt_total_plays),
            grouped(summary.totalPlays.toLong()),
        )
        ReceiptRow(
            stringResource(R.string.wrapped_receipt_songs_heard),
            grouped(summary.distinctSongs.toLong()),
        )
        ReceiptRow(
            stringResource(R.string.wrapped_receipt_artists),
            grouped(summary.distinctArtists.toLong()),
        )
        ReceiptRow(
            stringResource(R.string.wrapped_receipt_albums),
            grouped(summary.distinctAlbums.toLong()),
        )
        summary.busiestDay?.let { day ->
            ReceiptRow(
                stringResource(R.string.wrapped_receipt_busiest_day),
                context.getString(
                    R.string.wrapped_receipt_day_value,
                    formatDay(context, day),
                    formatListening(context, summary.busiestDayMs),
                ),
            )
        }
        summary.peakHour?.let { hour ->
            ReceiptRow(
                stringResource(R.string.wrapped_receipt_peak_hour),
                formatHour(context, hour),
            )
        }
        if (streak > 1) {
            ReceiptRow(
                stringResource(R.string.wrapped_receipt_longest_streak),
                context.getString(R.string.wrapped_receipt_days, grouped(streak.toLong())),
            )
        }
        summary.since?.let { since ->
            val month = runCatching { java.time.YearMonth.parse(since) }.getOrNull()
            if (month != null) {
                ReceiptRow(
                    stringResource(R.string.wrapped_receipt_since),
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        ReceiptDivider()
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.wrapped_receipt_thanks),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF5A554E),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Spacer(Modifier.weight(1f))
}

/**
 * The first thing the year sounded like. One track gets the hero treatment;
 * a busy first day gets its shortlist — and when the recording itself only
 * starts mid-year, the card says so rather than pretending January happened.
 */
@Composable
private fun ColumnScope.WrappedIntroTrack(yearStart: YearStart) {
    val context = LocalContext.current
    val dateText = formatFullDate(yearStart.date)
    if (yearStart.tracks.size == 1) {
        val track = yearStart.tracks.first()
        WrappedHeadline(
            headline(
                context.getString(
                    if (yearStart.isYearStart) {
                        R.string.wrapped_intro_track_year_start
                    } else {
                        R.string.wrapped_intro_track_recorded
                    },
                    dateText,
                ) to false,
            ),
        )
        Spacer(Modifier.weight(1f))
        WrappedCover(track.song.thumbnailUrl, 190.dp, RoundedCornerShape(14.dp))
        Spacer(Modifier.height(20.dp))
        Text(
            text = track.song.title,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.W800,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.song.artist,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = dateText,
            style = MaterialTheme.typography.bodyMedium,
            color = SonariqGreen,
        )
        Spacer(Modifier.weight(1f))
    } else {
        WrappedHeadline(
            headline(
                context.getString(
                    if (yearStart.isYearStart) {
                        R.string.wrapped_intro_track_year_start
                    } else {
                        R.string.wrapped_intro_track_recorded
                    },
                    dateText,
                ) to false,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = dateText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.W700,
            color = SonariqGreen,
        )
        Spacer(Modifier.height(18.dp))
        yearStart.tracks.take(3).forEach { track ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WrappedCover(track.song.thumbnailUrl, 48.dp, RoundedCornerShape(8.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.song.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.W600,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = context.resources.getQuantityString(
                        R.plurals.replay_play_count,
                        track.playsThatDay,
                        grouped(track.playsThatDay.toLong()),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.5f),
                )
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * The time machine: the years before this one, one line each, with the
 * current year lit at the bottom as where the ride ends.
 */
@Composable
private fun ColumnScope.WrappedTimeMachine(summary: ReplaySummary, pastYears: List<YearHighlight>) {
    val context = LocalContext.current
    WrappedHeadline(
        headline(
            context.getString(R.string.wrapped_time_machine_start) to false,
            context.getString(R.string.wrapped_time_machine_mid) to true,
            context.getString(R.string.wrapped_time_machine_end) to false,
        ),
    )
    Spacer(Modifier.height(24.dp))
    pastYears.forEach { past ->
        TimeMachineRow(
            year = past.year.toString(),
            artist = past.topArtist,
            genre = past.topGenre,
            minutes = past.minutes,
            highlighted = false,
            nowLabel = null,
        )
    }
    TimeMachineRow(
        year = LocalDate.now().year.toString(),
        artist = summary.artists.firstOrNull()?.title,
        genre = summary.genres.firstOrNull()?.title,
        minutes = summary.minutes,
        highlighted = true,
        nowLabel = stringResource(R.string.wrapped_time_machine_now),
    )
    Spacer(Modifier.weight(1f))
}

@Composable
private fun TimeMachineRow(
    year: String,
    artist: String?,
    genre: String?,
    minutes: Long,
    highlighted: Boolean,
    nowLabel: String?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (highlighted) SonariqGreen.copy(alpha = 0.16f) else Color.Transparent,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = year,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = if (highlighted) SonariqGreen else Color.White,
            modifier = Modifier.width(76.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = artist ?: "—",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.W600,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            genre?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = grouped(minutes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
                color = Color.White,
            )
            nowLabel?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.W700,
                    color = SonariqGreen,
                )
            }
        }
    }
}

// ── Pieces ──────────────────────────────────────────────────────────────────

@Composable
private fun WrappedRankBadge(rank: Int) {
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(AccentRed.copy(alpha = 0.9f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
    }
    Spacer(Modifier.width(12.dp))
}

@Composable
private fun WrappedCover(url: String?, size: Dp, shape: Shape, modifier: Modifier = Modifier) {
    val base = modifier
        .size(size)
        .clip(shape)
    if (url != null) {
        AsyncImage(
            model = url.artworkAt(ROW_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = base,
        )
    } else {
        Box(base.background(Color.White.copy(alpha = 0.10f)))
    }
}

/**
 * The scatter of covers and faces the intro card is built around — a pile of
 * records, hand-placed. The anchors are the Replay intro's, which are already
 * proven to land inside the frame on the narrowest phone.
 */
@Composable
private fun WrappedCollage(summary: ReplaySummary) {
    val covers = remember(summary) {
        summary.songs.mapNotNull { it.song.thumbnailUrl }.distinct().take(3)
    }
    val faces = remember(summary) {
        summary.artists.mapNotNull { it.artworkUrl }.distinct()
            .filterNot { it in covers }
            .take(3)
    }
    if (covers.isEmpty() && faces.isEmpty()) return

    BoxWithConstraints(Modifier.fillMaxWidth().height(280.dp)) {
        val w = maxWidth
        val h = maxHeight
        val squares = listOf(
            Triple(0.26f to 0.34f, 168.dp, -3f),
            Triple(0.05f to 0.10f, 88.dp, -9f),
            Triple(0.62f to 0.04f, 72.dp, 7f),
        )
        val circles = listOf(
            Triple(0.02f to 0.62f, 62.dp, 0f),
            Triple(0.70f to 0.34f, 76.dp, 0f),
            Triple(0.44f to 0.78f, 66.dp, 0f),
        )
        covers.forEachIndexed { index, url ->
            val (position, size, angle) = squares[index]
            WrappedCover(
                url = url,
                size = size,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .offset(x = w * position.first, y = h * position.second)
                    .rotate(angle),
            )
        }
        faces.forEachIndexed { index, url ->
            val (position, size, _) = circles[index]
            WrappedCover(
                url = url,
                size = size,
                shape = CircleShape,
                modifier = Modifier.offset(x = w * position.first, y = h * position.second),
            )
        }
    }
}

/** How much room [WrappedChrome] takes above a card's content. */
private val CHROME_HEIGHT = 96.dp

/** How long a card holds before moving on, unless a finger is on the screen. */
private const val PAGE_MILLIS = 14_000f

/** The share of the width that means "back" — the left edge, as everywhere else. */
private const val BACK_ZONE = 0.32f
