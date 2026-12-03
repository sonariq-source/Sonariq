package com.music.sonariq.ui.replay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.sonariq.R
import com.music.sonariq.data.season.PartyCategory
import com.music.sonariq.data.season.PartyWin
import com.music.sonariq.data.season.WrappedParty
import com.music.sonariq.data.season.WrappedPartyStore
import com.music.sonariq.data.season.partyWinners
import com.music.sonariq.data.stats.ListeningStats
import com.music.sonariq.data.stats.ReplayPeriod
import com.music.sonariq.data.stats.ReplaySummary
import com.music.sonariq.data.stats.SoundStatusResult
import com.music.sonariq.data.stats.soundStatusFor
import com.music.sonariq.ui.theme.SonariqGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

/**
 * The Wrapped party: your year as a card with a code on it, and a table
 * where friends' codes land next to yours.
 *
 * Nothing here leaves the device on its own — a card travels only as a code
 * the listener copies and sends themselves, and a friend's year arrives the
 * same way, pasted in by hand. The comparison is worked out from those
 * summaries alone.
 */
@Composable
fun WrappedPartyScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var summary by remember { mutableStateOf<ReplaySummary?>(null) }
    var status by remember { mutableStateOf<SoundStatusResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var label by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    var friendCode by remember { mutableStateOf("") }
    var addMessage by remember { mutableStateOf<String?>(null) }
    var addFailed by remember { mutableStateOf(false) }
    val imports by WrappedPartyStore.imports.collectAsState()

    LaunchedEffect(Unit) {
        summary = withContext(Dispatchers.IO) { ListeningStats.summary(ReplayPeriod.THIS_YEAR) }
        status = summary?.takeIf { !it.isEmpty }?.let { soundStatusFor(it) }
        loading = false
        ListeningStats.cleared.drop(1).collect {
            summary = withContext(Dispatchers.IO) { ListeningStats.summary(ReplayPeriod.THIS_YEAR) }
            status = summary?.takeIf { !it.isEmpty }?.let { soundStatusFor(it) }
        }
    }

    val own = remember(summary, status, label) {
        summary?.takeIf { !it.isEmpty }?.let { WrappedParty.summaryOf(it, status, label.trim()) }
    }
    val ownCode = remember(own) { own?.let { WrappedParty.encode(it) } }
    val entries = remember(own, imports) { listOfNotNull(own) + imports }
    val winners = remember(entries) {
        if (entries.size >= 2) partyWinners(entries) else emptyList()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1511))
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.wrapped_party_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.W800,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.wrapped_party_close),
                tint = Color.White,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose)
                    .padding(4.dp),
            )
        }
        Spacer(Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.wrapped_party_your_card),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.W700,
            color = Color.White,
        )
        Spacer(Modifier.height(12.dp))
        when {
            loading -> Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
                CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
            }
            own == null -> Text(
                text = stringResource(R.string.wrapped_party_no_card),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
            else -> {
                PartyCard(own, ownLabel = true)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = label,
                    onValueChange = {
                        label = it.take(24)
                        copied = false
                    },
                    label = { Text(stringResource(R.string.wrapped_party_name_label)) },
                    singleLine = true,
                    colors = partyFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.wrapped_party_code_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.55f),
                )
                Spacer(Modifier.height(8.dp))
                ownCode?.let { code ->
                    SelectionContainer {
                        Text(
                            text = code,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(code))
                                copied = true
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.wrapped_party_copy_code))
                        }
                        if (copied) {
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = stringResource(R.string.wrapped_party_copied),
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonariqGreen,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.wrapped_party_add_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.W700,
            color = Color.White,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = friendCode,
            onValueChange = {
                friendCode = it
                addMessage = null
            },
            label = { Text(stringResource(R.string.wrapped_party_code_label)) },
            singleLine = false,
            maxLines = 4,
            colors = partyFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                if (WrappedPartyStore.add(friendCode.trim())) {
                    friendCode = ""
                    addFailed = false
                    addMessage = context.getString(R.string.wrapped_party_added)
                } else {
                    addFailed = true
                    addMessage = context.getString(R.string.wrapped_party_add_error)
                }
            },
            enabled = friendCode.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
                containerColor = SonariqGreen,
                contentColor = Color(0xFF04140B),
            ),
        ) {
            Text(stringResource(R.string.wrapped_party_add_button))
        }
        addMessage?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (addFailed) Color(0xFFFF8A7A) else SonariqGreen,
            )
        }

        Spacer(Modifier.height(28.dp))
        if (imports.isEmpty()) {
            Text(
                text = stringResource(R.string.wrapped_party_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.6f),
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.wrapped_party_compare_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.W700,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { WrappedPartyStore.clear() }) {
                    Text(
                        text = stringResource(R.string.wrapped_party_clear_all),
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            entries.forEachIndexed { index, entry ->
                val isOwn = own != null && index == 0
                PartyCard(
                    entry = entry,
                    ownLabel = isOwn,
                    onRemove = if (isOwn) {
                        null
                    } else {
                        { WrappedPartyStore.remove(entry) }
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
            if (winners.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                winners.forEach { win ->
                    Text(
                        text = winnerLine(context, win, entries, ownFirst = own != null),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.W600,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(vertical = 3.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** One party member's card: who, how long, and what ran their year. */
@Composable
private fun PartyCard(
    entry: WrappedParty.Summary,
    ownLabel: Boolean,
    onRemove: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val name = when {
        entry.label.isNotBlank() -> entry.label
        ownLabel -> stringResource(R.string.wrapped_party_you)
        else -> stringResource(R.string.wrapped_party_friend)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W800,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = entry.year.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = SonariqGreen,
            )
            if (onRemove != null) {
                Spacer(Modifier.size(8.dp))
                TextButton(onClick = onRemove) {
                    Text(
                        text = stringResource(R.string.wrapped_party_remove),
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = context.getString(
                R.string.wrapped_party_stats_line,
                grouped(entry.minutes),
                grouped(entry.plays.toLong()),
            ),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.W600,
            color = Color.White.copy(alpha = 0.85f),
        )
        if (entry.topArtist.isNotBlank()) {
            Text(
                text = context.getString(R.string.wrapped_party_top_artist_line, entry.topArtist),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.topGenre.isNotBlank()) {
            Text(
                text = context.getString(R.string.wrapped_party_top_genre_line, entry.topGenre),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Most minutes — You · 1,234 minutes", with the value said in its own unit. */
private fun winnerLine(
    context: android.content.Context,
    win: PartyWin,
    entries: List<WrappedParty.Summary>,
    ownFirst: Boolean,
): String {
    val winner = entries.getOrNull(win.winnerIndex)
    val name = when {
        winner == null -> ""
        winner.label.isNotBlank() -> winner.label
        ownFirst && win.winnerIndex == 0 -> context.getString(R.string.wrapped_party_you)
        else -> context.getString(R.string.wrapped_party_friend)
    }
    val category = context.getString(
        when (win.category) {
            PartyCategory.MINUTES -> R.string.wrapped_party_cat_minutes
            PartyCategory.PLAYS -> R.string.wrapped_party_cat_plays
            PartyCategory.ARTISTS -> R.string.wrapped_party_cat_artists
            PartyCategory.DEVOTION -> R.string.wrapped_party_cat_devotion
            PartyCategory.TOP_ARTIST_PLAYS -> R.string.wrapped_party_cat_top_artist_plays
        },
    )
    val value = when (win.category) {
        PartyCategory.MINUTES ->
            context.getString(R.string.wrapped_party_value_minutes, grouped(win.value))
        PartyCategory.DEVOTION ->
            context.getString(R.string.wrapped_party_value_pct, win.value.toInt())
        else -> grouped(win.value)
    }
    return context.getString(R.string.wrapped_party_winner_line, category, name, value)
}

@Composable
private fun partyFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = SonariqGreen,
    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
    focusedLabelColor = SonariqGreen,
    unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
    cursorColor = SonariqGreen,
)
