package com.music.sonariq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.sonariq.BuildConfig
import com.music.sonariq.R
import com.music.sonariq.data.aifix.AiChatClient
import com.music.sonariq.data.aifix.AiChatMessage
import com.music.sonariq.data.aifix.AiChatResult
import com.music.sonariq.data.aifix.AiFixDiagnostics
import com.music.sonariq.data.aifix.AiFixPrompt
import com.music.sonariq.data.aifix.AiFixToolsExecutor
import com.music.sonariq.data.aifix.DiagnosticsInput
import com.music.sonariq.data.aifix.DiagnosticsSnapshot
import com.music.sonariq.data.aifix.FixAction
import com.music.sonariq.data.aifix.FixPlanParser
import com.music.sonariq.data.aifix.FixPlanValidator
import com.music.sonariq.data.aifix.FixTools
import com.music.sonariq.data.aifix.PendingOrphanRemoval
import com.music.sonariq.data.aifix.PlanParseResult
import com.music.sonariq.data.aifix.PlanValidation
import com.music.sonariq.data.aifix.PlanValidationContext
import com.music.sonariq.data.aifix.formatBytesForDisplay
import com.music.sonariq.ui.components.Eyebrow
import com.music.sonariq.ui.player.GlassTokens
import com.music.sonariq.ui.player.glassEdge
import kotlinx.coroutines.launch

/** One line in the fixer conversation. */
private sealed interface FixChatItem {
    val id: Int

    data class User(override val id: Int, val text: String) : FixChatItem
    data class Ai(override val id: Int, val text: String) : FixChatItem
    data class ResultLine(override val id: Int, val text: String) : FixChatItem

    /** A settings reset waiting for the user's explicit confirmation. */
    data class ConfirmReset(
        override val id: Int,
        val group: String,
        val resolved: Boolean = false,
    ) : FixChatItem

    /** Orphan download records waiting for explicit confirmation. */
    data class ConfirmOrphans(
        override val id: Int,
        val pending: PendingOrphanRemoval,
        val resolved: Boolean = false,
    ) : FixChatItem
}

/** Plain-words names for the settings groups a reset can target. */
private fun settingsGroupLabel(group: String): String = when (group) {
    "account" -> "account & services"
    "playback" -> "playback"
    "lyrics" -> "lyrics"
    "appearance" -> "appearance"
    "library" -> "library & downloads"
    "privacy" -> "your data & privacy"
    "updates" -> "app & updates"
    else -> group
}

/**
 * The AI Fix screen: the app's built-in checks up top, and a chat with
 * the AI fixer below.
 *
 * On open it gathers a real diagnostics snapshot (see
 * [AiFixDiagnostics]) and shows the headline facts. Each message the
 * user sends goes to the AI service with that snapshot as its system
 * prompt; the reply must be a plan in the shape [FixPlanParser] reads,
 * and only a plan [FixPlanValidator] accepts is ever acted on. Repairs
 * run one by one and each reports its own result line. Anything that
 * deletes user data — a settings reset, removing download records
 * whose files are gone — is shown as a confirmation card and runs only
 * when the user taps Confirm.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiFixScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chatClient = remember { AiChatClient() }

    var diagnostics by remember { mutableStateOf<DiagnosticsInput?>(null) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val items = remember { mutableStateListOf<FixChatItem>() }
    var nextId by remember { mutableStateOf(0) }
    fun newId(): Int = nextId++

    val welcomeText = stringResource(R.string.aifix_welcome)
    LaunchedEffect(Unit) {
        diagnostics = runCatching { AiFixDiagnostics.gather(context) }.getOrNull()
        if (items.isEmpty()) items += FixChatItem.Ai(newId(), welcomeText)
    }

    fun executeAction(action: FixAction) {
        when (action.tool) {
            FixTools.RESET_SETTINGS -> {
                val group = action.args["group"].orEmpty()
                items += FixChatItem.ConfirmReset(newId(), group)
            }
            FixTools.REFETCH_LYRICS -> scope.launch {
                val result = AiFixToolsExecutor.refetchLyrics(context, action.args["videoId"])
                items += FixChatItem.ResultLine(newId(), result.outcome.line)
            }
            FixTools.CLEAR_LYRICS_CACHE -> scope.launch {
                val result = AiFixToolsExecutor.clearLyricsCache()
                items += FixChatItem.ResultLine(newId(), result.outcome.line)
            }
            FixTools.REPAIR_DOWNLOADS -> scope.launch {
                val result = AiFixToolsExecutor.repairDownloads(context)
                items += FixChatItem.ResultLine(newId(), result.outcome.line)
                result.pendingOrphans?.let { pending ->
                    items += FixChatItem.ConfirmOrphans(newId(), pending)
                }
            }
            FixTools.REBUILD_LIBRARY -> scope.launch {
                val result = AiFixToolsExecutor.rebuildLibrary(context)
                items += FixChatItem.ResultLine(newId(), result.outcome.line)
            }
            FixTools.RESET_PLAYER -> scope.launch {
                val result = AiFixToolsExecutor.resetPlayer(context)
                items += FixChatItem.ResultLine(newId(), result.outcome.line)
            }
            FixTools.CLEAR_APP_CACHE -> scope.launch {
                val result = AiFixToolsExecutor.clearAppCache(context)
                items += FixChatItem.ResultLine(newId(), result.outcome.line)
            }
        }
    }

    val unavailableText = stringResource(R.string.aifix_unavailable)
    val networkErrorText = stringResource(R.string.aifix_error_network)
    val httpErrorTemplate = stringResource(R.string.aifix_error_http)
    val noSafeFixTemplate = stringResource(R.string.aifix_no_safe_fix)

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || busy) return
        input = ""
        items += FixChatItem.User(newId(), text)
        busy = true
        scope.launch {
            try {
                val snapshot = diagnostics
                    ?: runCatching { AiFixDiagnostics.gather(context) }.getOrNull()
                diagnostics = snapshot
                val snapshotText = snapshot?.let { DiagnosticsSnapshot.render(it) }
                    ?: "App state could not be gathered."
                val history = items.filter { it is FixChatItem.User || it is FixChatItem.Ai }
                val messages = ArrayList<AiChatMessage>()
                messages += AiChatMessage("system", AiFixPrompt.systemPrompt(snapshotText))
                for (item in history.dropLast(1)) {
                    when (item) {
                        is FixChatItem.User -> messages += AiChatMessage("user", item.text)
                        is FixChatItem.Ai -> messages += AiChatMessage("assistant", item.text)
                        else -> Unit
                    }
                }
                messages += AiChatMessage("user", text)
                when (val result = chatClient.chat(BuildConfig.GROQ_API_KEY, messages)) {
                    AiChatResult.NoKey -> items += FixChatItem.Ai(newId(), unavailableText)
                    AiChatResult.NetworkError -> items += FixChatItem.Ai(newId(), networkErrorText)
                    is AiChatResult.HttpError ->
                        items += FixChatItem.Ai(newId(), httpErrorTemplate.format(result.code))
                    is AiChatResult.Ok -> {
                        when (val parsed = FixPlanParser.parse(result.content)) {
                            is PlanParseResult.Invalid -> items += FixChatItem.Ai(
                                newId(),
                                noSafeFixTemplate.format(parsed.reason),
                            )
                            is PlanParseResult.Ok -> {
                                val validationContext = PlanValidationContext(
                                    knownTrackIds = setOfNotNull(snapshot?.currentTrackId),
                                    currentTrackId = snapshot?.currentTrackId,
                                )
                                when (val validation = FixPlanValidator.validate(parsed.plan, validationContext)) {
                                    is PlanValidation.Rejected -> items += FixChatItem.Ai(
                                        newId(),
                                        noSafeFixTemplate.format(validation.reasons.joinToString("; ")),
                                    )
                                    is PlanValidation.Ok -> {
                                        val plan = validation.plan
                                        items += FixChatItem.Ai(
                                            newId(),
                                            "${plan.explanation}\n\n${plan.diagnosis}",
                                        )
                                        plan.actions.forEach { executeAction(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.aifix_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            diagnostics?.let { snapshot ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(GlassTokens.panelSurface)
                        .glassEdge(RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Eyebrow(text = stringResource(R.string.aifix_status_title))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.aifix_crashes, snapshot.crashCount),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        stringResource(R.string.aifix_failed_downloads, snapshot.downloadsFailed),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        stringResource(
                            R.string.aifix_free_storage,
                            formatBytesForDisplay(snapshot.freeStorageBytes),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        stringResource(R.string.aifix_lyrics_state, snapshot.currentLyricsState),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    when (item) {
                        is FixChatItem.User -> ChatBubble(text = item.text, fromUser = true)
                        is FixChatItem.Ai -> ChatBubble(text = item.text, fromUser = false)
                        is FixChatItem.ResultLine -> Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        is FixChatItem.ConfirmReset -> ConfirmCard(
                            title = stringResource(R.string.aifix_confirm_title),
                            body = stringResource(
                                R.string.aifix_confirm_reset_settings,
                                settingsGroupLabel(item.group),
                            ),
                            resolved = item.resolved,
                            onConfirm = {
                                val index = items.indexOf(item)
                                if (index >= 0) items[index] = item.copy(resolved = true)
                                scope.launch {
                                    val result = AiFixToolsExecutor.resetSettings(item.group)
                                    items += FixChatItem.ResultLine(newId(), result.outcome.line)
                                }
                            },
                            onCancel = {
                                val index = items.indexOf(item)
                                if (index >= 0) items[index] = item.copy(resolved = true)
                            },
                        )
                        is FixChatItem.ConfirmOrphans -> ConfirmCard(
                            title = stringResource(R.string.aifix_confirm_title),
                            body = stringResource(
                                R.string.aifix_confirm_orphans,
                                item.pending.ids.size,
                            ) + "\n" + item.pending.names.joinToString(", "),
                            resolved = item.resolved,
                            onConfirm = {
                                val index = items.indexOf(item)
                                if (index >= 0) items[index] = item.copy(resolved = true)
                                scope.launch {
                                    val outcome = AiFixToolsExecutor.removeOrphanDownloads(
                                        context,
                                        item.pending.ids,
                                    )
                                    items += FixChatItem.ResultLine(newId(), outcome.line)
                                }
                            },
                            onCancel = {
                                val index = items.indexOf(item)
                                if (index >= 0) items[index] = item.copy(resolved = true)
                            },
                        )
                    }
                }
                if (busy) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.padding(4.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.aifix_thinking))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(stringResource(R.string.aifix_input_hint)) },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { send() }, enabled = !busy && input.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.aifix_send))
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(text: String, fromUser: Boolean) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (fromUser) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier
                .align(if (fromUser) Alignment.CenterEnd else Alignment.CenterStart)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (fromUser) MaterialTheme.colorScheme.primary else GlassTokens.panelSurface,
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun ConfirmCard(
    title: String,
    body: String,
    resolved: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(GlassTokens.panelSurface)
            .glassEdge(RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium)
        if (!resolved) {
            Spacer(Modifier.height(8.dp))
            Row {
                Button(onClick = onConfirm) { Text(stringResource(R.string.aifix_confirm)) }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}
