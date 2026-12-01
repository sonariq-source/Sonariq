package com.music.sonariq.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.TrendingUp
import org.json.JSONObject
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import com.music.sonariq.data.lyrics.translationLanguageName
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import com.music.sonariq.ui.components.isGlassSupported
import com.music.sonariq.ui.components.Eyebrow
import com.music.sonariq.ui.player.GlassMode
import com.music.sonariq.ui.player.GlassTokens
import com.music.sonariq.ui.player.glassEdge
import com.music.sonariq.ui.player.glassModeFor
import com.music.sonariq.ui.player.glassSurface
import com.music.sonariq.ui.theme.LocalArtworkGlassTint
import com.music.sonariq.ui.components.languageDisplayNameRes
import com.music.sonariq.ui.components.MessageState
import com.music.sonariq.ui.components.SearchField
import com.music.sonariq.ui.components.thumbnailBorder
import com.music.sonariq.ui.MainViewModel
import com.music.sonariq.ui.player.LyricsBackground
import com.music.sonariq.ui.home.SectionReorderSheet
import com.music.sonariq.ui.library.AutoDownloadSettings
import com.music.sonariq.ui.library.LibraryBackupScreen
import com.music.sonariq.ui.library.LibraryCleanupScreen
import com.music.sonariq.ui.library.StorageManagerScreen
import com.music.sonariq.ui.icons.SonariqIcons
import com.music.sonariq.ui.performance.resolvePerformanceRefreshRate
import com.music.sonariq.ui.performance.supportedPerformanceRefreshRates
import com.music.sonariq.data.model.Account
import com.music.sonariq.data.model.UiState
import com.music.sonariq.data.LocalMediaRepository
import com.music.sonariq.data.NerdStats
import com.music.sonariq.data.scrobbling.LastFM
import com.music.sonariq.data.listentogether.ListenTogether
import com.music.sonariq.data.spotify.LocalPlaylistStore
import com.music.sonariq.BuildConfig
import com.music.sonariq.data.AppUpdateChecker
import com.music.sonariq.data.settings.AppSettings
import com.music.sonariq.data.settings.OutputPcmMode
import com.music.sonariq.playback.AudioOutputStatus
import com.music.sonariq.data.settings.AutomixPerformanceMode
import com.music.sonariq.R
import com.music.sonariq.data.sources.DeviceCodecs
import com.music.sonariq.data.settings.AudioQuality
import com.music.sonariq.data.settings.DownloadQuality
import com.music.sonariq.data.settings.ThemeMode
import com.music.sonariq.data.stats.Backup
import com.music.sonariq.data.stats.ListeningStats
import com.music.sonariq.playback.AudioCache
import com.music.sonariq.ui.player.VisualizerStyle
import com.music.sonariq.ui.theme.AccentColor
import com.music.sonariq.ui.theme.AccentRed
import com.music.sonariq.ui.theme.localizedLabel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.util.Locale
import com.music.sonariq.util.DeviceInfo

/**
 * Grouped settings, in the shape phones have taught people to expect: inset
 * cards of rows, a leading glyph per row, the current value on the right, and a
 * plain-language footer under any group whose effect isn't obvious from its
 * title. Anything with more than two choices opens a sheet rather than pushing
 * a row of chips into the layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    /** The window's width, for the gates that depend on it. */
    windowWidth: Dp,
    signedIn: Boolean,
    account: Account?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onAccountScrobbling: () -> Unit,
    onEqualizer: () -> Unit,
    onOpenReplay: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onSources: () -> Unit,
    onListenTogether: () -> Unit,
    onSpotifyCanvasAuth: () -> Unit,
    onAppLanguage: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val cellularQuality by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val metered by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val crossfade by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val autoplaySetting by AppSettings.autoplay.collectAsStateWithLifecycle()
    val vibeAutoplay by AppSettings.vibeAutoplay.collectAsStateWithLifecycle()
    val vibeForgottenFavorites by AppSettings.vibeForgottenFavorites.collectAsStateWithLifecycle()
    val vibeStrictness by AppSettings.vibeStrictness.collectAsStateWithLifecycle()
    val autoplayMixLibrary by AppSettings.autoplayMixLibrary.collectAsStateWithLifecycle()
    val autoplayMixDownloads by AppSettings.autoplayMixDownloads.collectAsStateWithLifecycle()
    val autoplayMixDiscovery by AppSettings.autoplayMixDiscovery.collectAsStateWithLifecycle()
    val autoplayExploration by AppSettings.autoplayExploration.collectAsStateWithLifecycle()
    val autoplayDiscoveryMode by AppSettings.autoplayDiscoveryMode.collectAsStateWithLifecycle()
    val autoplayBannedSongIds by AppSettings.autoplayBannedSongIds.collectAsStateWithLifecycle()
    val autoplayBannedArtists by AppSettings.autoplayBannedArtists.collectAsStateWithLifecycle()
    val autoplayDownloadsOnly by AppSettings.autoplayDownloadsOnly.collectAsStateWithLifecycle()
    val activityAutoplay by AppSettings.activityAutoplay.collectAsStateWithLifecycle()
    val windDownEnabled by AppSettings.windDownEnabled.collectAsStateWithLifecycle()
    val windDownBedtimeMinutes by AppSettings.windDownBedtimeMinutes.collectAsStateWithLifecycle()
    val windDownLeadMinutes by AppSettings.windDownLeadMinutes.collectAsStateWithLifecycle()
    val workoutMode by AppSettings.workoutMode.collectAsStateWithLifecycle()
    val workoutLengthMinutes by AppSettings.workoutLengthMinutes.collectAsStateWithLifecycle()
    val energyCurve by AppSettings.energyCurve.collectAsStateWithLifecycle()
    val smartFade by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val djMix by AppSettings.djMixEnabled.collectAsStateWithLifecycle()
    val automixPerformance by AppSettings.automixPerformanceMode.collectAsStateWithLifecycle()
    val aiDjEnabled by AppSettings.aiDjEnabled.collectAsStateWithLifecycle()
    val skipSilence by AppSettings.skipSilence.collectAsStateWithLifecycle()
    val dolbyAtmos by AppSettings.dolbyAtmos.collectAsStateWithLifecycle()
    // A property of the hardware, so it is read once rather than remembered
    // against a key that can never change — see [DeviceCodecs.playsDolbyAtmos],
    // which caches the codec-list walk for the life of the process.
    val dolbyAtmosSupported = DeviceCodecs.playsDolbyAtmos
    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val nerdStats by AppSettings.showNerdStats.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlass by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val lyricsBlur by AppSettings.lyricsBlur.collectAsStateWithLifecycle()
    val lyricsFontSizeSp by AppSettings.lyricsFontSizeSp.collectAsStateWithLifecycle()
    val lyricsAutoScroll by AppSettings.lyricsAutoScroll.collectAsStateWithLifecycle()
    val lyricsKaraokeEffects by AppSettings.lyricsKaraokeEffects.collectAsStateWithLifecycle()
    val lyricsHighlightIntensity by AppSettings.lyricsHighlightIntensity.collectAsStateWithLifecycle()
    val lyricsBackground by AppSettings.lyricsBackground.collectAsStateWithLifecycle()
    val lyricsReducedMotion by AppSettings.lyricsReducedMotion.collectAsStateWithLifecycle()
    val visualizerStyle by AppSettings.visualizerStyle.collectAsStateWithLifecycle()
    val visualizerIntensity by AppSettings.visualizerIntensity.collectAsStateWithLifecycle()
    val visualizerBatterySaver by AppSettings.visualizerBatterySaver.collectAsStateWithLifecycle()
    val animatedCanvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val canvasOverCellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    val fullBleedArtwork by AppSettings.fullBleedArtwork.collectAsStateWithLifecycle()
    val legacyMeshGradient by AppSettings.legacyMeshGradient.collectAsStateWithLifecycle()
    val syncedLyrics by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricsPrefetch by AppSettings.lyricsPrefetch.collectAsStateWithLifecycle()
    val lockscreenLyrics by AppSettings.lockscreenLyrics.collectAsStateWithLifecycle()
    val translationLanguage by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    val lyricsTranslationOverlay by AppSettings.lyricsTranslationOverlay.collectAsStateWithLifecycle()
    val aiWifiOnly by AppSettings.aiWifiOnly.collectAsStateWithLifecycle()
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val accent by AppSettings.accentColor.collectAsStateWithLifecycle()
    val winterThemeMode by AppSettings.winterThemeMode.collectAsStateWithLifecycle()
    val snowfallHome by AppSettings.snowfallHome.collectAsStateWithLifecycle()
    val snowfallPlayer by AppSettings.snowfallPlayer.collectAsStateWithLifecycle()
    val playerStyle by AppSettings.playerStyle.collectAsStateWithLifecycle()
    val liveTheme by AppSettings.liveTheme.collectAsStateWithLifecycle()
    val winterActive = com.music.sonariq.data.season.WinterSeason.isWinterActive(
        winterThemeMode,
        java.time.LocalDate.now(),
    )
    val customAccentArgb by AppSettings.customAccentArgb.collectAsStateWithLifecycle()
    val dynamicTheme by AppSettings.dynamicTheme.collectAsStateWithLifecycle()
    val sessionId by AppSettings.audioSessionId.collectAsStateWithLifecycle()
    val outputPcmMode by AppSettings.outputPcmMode.collectAsStateWithLifecycle()
    val preferUsbDac by AppSettings.preferUsbDac.collectAsStateWithLifecycle()
    val loudnessNormalization by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val loudnessOffOnSpeaker by AppSettings.loudnessOffOnSpeaker.collectAsStateWithLifecycle()
    val outputStatus by AudioOutputStatus.current.collectAsStateWithLifecycle()
    val playingFormat by NerdStats.current.collectAsStateWithLifecycle()
    val playingDolbyAtmos = playingFormat?.isDolbyAtmos == true
    val cacheLimitBytes by AppSettings.audioCacheLimitBytes.collectAsStateWithLifecycle()
    val showCacheFolder by AppSettings.showCacheFolder.collectAsStateWithLifecycle()
    val downloadQuality by AppSettings.downloadQuality.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by AppSettings.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val exportDownloads by AppSettings.exportDownloads.collectAsStateWithLifecycle()
    val smartDownloadsEnabled by AppSettings.smartDownloadsEnabled.collectAsStateWithLifecycle()
    val smartDownloadsCount by AppSettings.smartDownloadsCount.collectAsStateWithLifecycle()
    val offlineMode by AppSettings.offlineMode.collectAsStateWithLifecycle()
    val concertAlertsEnabled by AppSettings.concertAlertsEnabled.collectAsStateWithLifecycle()
    val ticketmasterApiKey by AppSettings.ticketmasterApiKey.collectAsStateWithLifecycle()
    val smartDownloadsWifiOnly by AppSettings.smartDownloadsWifiOnly.collectAsStateWithLifecycle()
    val stopOnTaskRemoved by AppSettings.stopOnTaskRemoved.collectAsStateWithLifecycle()
    val hideVolumeBar by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()
    val hideSongStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val swipeToPlayNext by AppSettings.swipeToPlayNext.collectAsStateWithLifecycle()
    val dontRepeatSuggestions by AppSettings.dontRepeatSuggestions.collectAsStateWithLifecycle()
    val preferMusicOnly by AppSettings.preferMusicOnly.collectAsStateWithLifecycle()
    val smartVersionAlignment by AppSettings.smartVersionAlignment.collectAsStateWithLifecycle()
    val filterNonMusicAudio by AppSettings.filterNonMusicAudio.collectAsStateWithLifecycle()
    val localMusicFolderUri by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val highPerformanceMode by AppSettings.highPerformanceMode.collectAsStateWithLifecycle()
    val performanceRefreshRate by AppSettings.performanceRefreshRate.collectAsStateWithLifecycle()
    val currentDisplay = LocalView.current.display
    val supportedRefreshRates = remember(currentDisplay) {
        currentDisplay.supportedPerformanceRefreshRates()
    }
    val selectedPerformanceRefreshRate = remember(currentDisplay, performanceRefreshRate) {
        currentDisplay.resolvePerformanceRefreshRate(performanceRefreshRate)
    }

    LaunchedEffect(selectedPerformanceRefreshRate, performanceRefreshRate) {
        if (selectedPerformanceRefreshRate != performanceRefreshRate) {
            AppSettings.setPerformanceRefreshRate(selectedPerformanceRefreshRate)
        }
    }

    // Scrobbling states
    val lastfmEnabled by AppSettings.lastfmEnabled.collectAsStateWithLifecycle()
    val lastfmUsername by AppSettings.lastfmUsername.collectAsStateWithLifecycle()
    val lastfmSessionKey by AppSettings.lastfmSessionKey.collectAsStateWithLifecycle()
    val lastfmScrobbleEnabled by AppSettings.lastfmScrobbleEnabled.collectAsStateWithLifecycle()
    val lastfmNowPlayingEnabled by AppSettings.lastfmNowPlaying.collectAsStateWithLifecycle()
    val scrobbleMinDuration by AppSettings.scrobbleMinDuration.collectAsStateWithLifecycle()
    val scrobbleDelayPercent by AppSettings.scrobbleDelayPercent.collectAsStateWithLifecycle()
    val scrobbleDelaySeconds by AppSettings.scrobbleDelaySeconds.collectAsStateWithLifecycle()
    val listenBrainzEnabled by AppSettings.listenBrainzEnabled.collectAsStateWithLifecycle()
    val listenBrainzToken by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()
    val castTvLyricsEnabled by AppSettings.castTvLyricsEnabled.collectAsStateWithLifecycle()
    val castReceiverAppId by AppSettings.castReceiverAppId.collectAsStateWithLifecycle()

    // Phase-2 rows below read these: home-section learning, artwork gestures,
    // the TV ambient style, and the local playlists the auto-download picker
    // offers.
    val homeSectionLearningEnabled by AppSettings.homeSectionLearningEnabled.collectAsStateWithLifecycle()
    val artworkGesturesEnabled by AppSettings.artworkGesturesEnabled.collectAsStateWithLifecycle()
    val tvAmbient2Enabled by AppSettings.tvAmbient2Enabled.collectAsStateWithLifecycle()
    val localPlaylists by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    // The home feed's sections, for the Appearance → "Reorder home sections"
    // sheet. Resolved from the activity-scoped MainViewModel — the same
    // viewModel() lookup MainActivity's own content uses — so the row works
    // with no new parameter on this screen.
    val mainViewModel: MainViewModel = viewModel()
    val homeFeed by mainViewModel.home.collectAsStateWithLifecycle()
    val homeShelves = (homeFeed as? UiState.Success)?.data.orEmpty()

    val replayGenres by AppSettings.replayGenres.collectAsStateWithLifecycle()

    // Read here so the row can say "In a party · ABC123" rather than making
    // somebody open the screen to find out whether they are still in one.
    val party by ListenTogether.state.collectAsStateWithLifecycle()

    // Filters the rows below — see [SettingsSearch]. Blank shows everything,
    // exactly as if the field weren't there.
    var searchQuery by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf<QualityTarget?>(null) }
    var pickingDownloadQuality by remember { mutableStateOf(false) }
    var pickingAutomixPerformance by remember { mutableStateOf(false) }
    // What the last export or import did, shown on the row that did it rather
    // than as a toast: a backup is the one action here whose outcome nobody can
    // check by looking at the app afterwards. Held per direction, or an import's
    // result reports itself under the word "Export".
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmClearSongCache by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showPerformanceWarning by remember { mutableStateOf(false) }
    var showPerformanceConfirmation by remember { mutableStateOf(false) }
    val backupScope = rememberCoroutineScope()
    val smartDownloadScope = rememberCoroutineScope()
    var smartRefreshing by remember { mutableStateOf(false) }
    var smartRefreshResult by remember { mutableStateOf<String?>(null) }

    val batterySettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        showPerformanceConfirmation = true
    }
    val localMusicFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { folder ->
        if (folder == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                folder,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        AppSettings.setLocalMusicFolderUri(folder.toString())
    }

    /**
     * Both halves go through the system document picker rather than a path of
     * this app's own choosing. That is what puts the file somewhere the user can
     * actually find it — Drive, Files, a folder they already back up — and it
     * means neither direction needs a storage permission, since the grant
     * arrives with the document they picked.
     */
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            exportStatus = Backup.exportTo(context, target).fold(
                onSuccess = { months ->
                    context.getString(R.string.export_succeeded, context.countOfMonths(months))
                },
                onFailure = {
                    context.getString(R.string.export_failed, it.message ?: context.getString(R.string.unknown_error))
                },
            )
        }
    }
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { source ->
        if (source == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            importStatus = Backup.importFrom(context, source).fold(
                onSuccess = {
                    context.getString(R.string.import_succeeded, context.countOfMonths(it.months), it.from)
                },
                onFailure = {
                    context.getString(R.string.import_failed, it.message ?: context.getString(R.string.unknown_error))
                },
            )
        }
    }
    var showListenBrainzTokenDialog by remember { mutableStateOf(false) }
    var showCastAppIdDialog by remember { mutableStateOf(false) }
    var showNeverAutoplay by remember { mutableStateOf(false) }
    // Full-screen sub-screens opened from the rows below. Each renders as an
    // overlay at the bottom of this composable and dismisses itself, so the
    // rows stay self-contained with no MainActivity navigation changes.
    var showSoundAndData by rememberSaveable { mutableStateOf(false) }
    var showStorageManager by rememberSaveable { mutableStateOf(false) }
    var showLibraryBackup by rememberSaveable { mutableStateOf(false) }
    var showLibraryCleanup by rememberSaveable { mutableStateOf(false) }
    var showAdmin by rememberSaveable { mutableStateOf(false) }
    var showAiFix by rememberSaveable { mutableStateOf(false) }
    var showAppLog by rememberSaveable { mutableStateOf(false) }
    // The settings reorganisation: the fifteen-odd groups below now sit
    // under seven categories, each with its own detail page. Null is the
    // category index; a typed search query bypasses the categories entirely
    // and shows every matching group, exactly as search behaved before.
    var activeSettingsCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showSectionReorder by rememberSaveable { mutableStateOf(false) }
    var showTicketmasterKeyDialog by remember { mutableStateOf(false) }
    var concertsRefreshing by remember { mutableStateOf(false) }
    var concertsRefreshResult by remember { mutableStateOf<String?>(null) }
    val concertsScope = rememberCoroutineScope()
    var showLastfmLoginDialog by remember { mutableStateOf(false) }
    val scrobbleScope = rememberCoroutineScope()

    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    // Titles for banned songs, resolved from the SmartAutoplay song cache in
    // this device's preferences — the one place the app keeps id -> title and
    // artist for tracks it learned transitions for. A cache hit shows the
    // real title; a miss falls back to a shortened id rather than a guess.
    val bannedSongTitles: Map<String, String> = remember(context, autoplayBannedSongIds) {
        runCatching {
            val store = context.getSharedPreferences("smart_autoplay", Context.MODE_PRIVATE)
            val songs = JSONObject(store.getString("songs", null) ?: "{}")
            autoplayBannedSongIds.associateWith { id ->
                val entry = songs.optJSONObject(id)
                val title = entry?.optString("title")?.takeIf { it.isNotBlank() }
                val artist = entry?.optString("artist")?.takeIf { it.isNotBlank() }
                when {
                    title != null && artist != null -> "$title · $artist"
                    title != null -> title
                    else -> id.take(8)
                }
            }
        }.getOrDefault(autoplayBannedSongIds.associateWith { it.take(8) })
    }

    // Made fresh on every pass rather than remembered: it tallies the rows
    // that answered to the query, and that tally has to start from zero each
    // time the query changes.
    val search = SettingsSearch(searchQuery)
    val settingsSearching = searchQuery.isNotBlank()
    // A group is composed on its category's detail page, or whenever a
    // search is running (search stays global across every category).
    fun settingsCategoryVisible(category: String): Boolean =
        settingsSearching || activeSettingsCategory == category
    BackHandler(enabled = activeSettingsCategory != null && !settingsSearching) {
        activeSettingsCategory = null
    }

    // What is left after a keystroke is a different list, and the offset the
    // last one was scrolled to means nothing in it.
    val scrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    var isFirstSearchComposition by remember { mutableStateOf(true) }
    LaunchedEffect(activeSettingsCategory) {
        if (activeSettingsCategory != null) scrollState.scrollTo(0)
    }
    LaunchedEffect(searchQuery) {
        if (isFirstSearchComposition && searchQuery.isEmpty()) {
            // Skip the initial composition during Activity recreation:
            // rememberSaveable already restored the scroll position.
            isFirstSearchComposition = false
        } else {
            isFirstSearchComposition = false
            scrollState.scrollTo(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        if (!settingsSearching && activeSettingsCategory != null) {
            // Detail page header: back to the category index, with the
            // category as the page title.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 4.dp, bottom = 10.dp),
            ) {
                IconButton(onClick = { activeSettingsCategory = null }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.settings),
                    )
                }
                Column {
                    Eyebrow(text = "Settings")
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = settingsCategoryTitle(activeSettingsCategory),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp)) {
                Eyebrow(text = "Settings")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            // Profile header: the account this installation is signed in as,
            // drawn with the same [AccountCard] the account screen uses and fed
            // by the account state this sheet already receives. Tapping it opens
            // the account & scrobbling screen, exactly like the account row in
            // the first group below; signed out, the card itself is the sign-in.
            AccountCard(
                signedIn = signedIn,
                account = account,
                onSignIn = onSignIn,
                onClick = onAccountScrobbling,
            )
            Spacer(Modifier.height(14.dp))
        }
        SearchField(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            onSubmit = {},
            placeholder = stringResource(R.string.settings_search_hint),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
        )

        if (!settingsSearching && activeSettingsCategory == null) {
            SettingsCategoryIndex(
                onOpen = { activeSettingsCategory = it },
                onOpenAiFix = { showAiFix = true },
                onOpenAppLog = { showAppLog = true },
            )
        }

        if (settingsCategoryVisible("accounts")) SearchableSettingsGroup(search) {
            val accountTitle = stringResource(R.string.account_integrations)
            // What the row opens is the scrobbling screen, so the services it
            // signs into are worth typing at this field even though none of
            // them is named on the row itself.
            row(accountTitle, "scrobbling", "last.fm", "listenbrainz") {
                SettingsRow(
                    icon = Icons.Rounded.Person,
                    title = accountTitle,
                    subtitle = account?.email?.takeIf { it.isNotBlank() }
                        ?: stringResource(if (signedIn) R.string.signed_in else R.string.not_signed_in),
                    onClick = onAccountScrobbling,
                )
            }
            // Sits with the account rather than with Playback: a party is up to
            // five signed-in people, and being signed in is the whole of what
            // the row needs before it will do anything.
            val listenTogetherTitle = stringResource(R.string.listen_together)
            row(listenTogetherTitle, "jam", "party", "sync", "friends") {
                SettingsRow(
                    icon = Icons.Rounded.Groups,
                    title = listenTogetherTitle,
                    subtitle = party.code?.let {
                        stringResource(R.string.listen_together_in_party, it)
                    } ?: stringResource(R.string.listen_together_subtitle),
                    badge = party.members.size.takeIf { party.inParty && it > 1 }?.toString(),
                    onClick = onListenTogether,
                )
            }
        }

        // The row that used to sit at the top of this group was called
        // "Lossless / HQ Audio" and toggled `SourceRegistry.setModuleEnabled` —
        // it switched the *module source* on and off, not lossless. Sources
        // above lists that as the module's own row now. Lossless itself is no
        // longer a setting at all — see
        // [SourceResolver.requestForNow][com.music.sonariq.data.sources.SourceResolver.requestForNow].
        if (settingsCategoryVisible("playback")) SearchableSettingsGroup(search, header = stringResource(R.string.audio_quality), headerIcon = Icons.Rounded.GraphicEq) {
            val sourceTitle = stringResource(R.string.source)
            val sourceSubtitle = stringResource(R.string.sources_subtitle)
            row(sourceTitle, sourceSubtitle, "addon", "lossless") {
                SettingsRow(
                    icon = Icons.Rounded.Extension,
                    title = sourceTitle,
                    subtitle = sourceSubtitle,
                    onClick = onSources,
                )
            }
            val onWifiTitle = stringResource(R.string.on_wifi)
            row(onWifiTitle, "wi-fi", "streaming quality") {
                SettingsRow(
                    icon = Icons.Rounded.Wifi,
                    title = onWifiTitle,
                    badge = stringResource(R.string.in_use).takeIf { metered == false },
                    value = wifiQuality.localizedLabel(),
                    onClick = { picking = QualityTarget.WIFI },
                )
            }
            val onMobileDataTitle = stringResource(R.string.on_mobile_data)
            row(onMobileDataTitle, "cellular", "streaming quality") {
                SettingsRow(
                    icon = Icons.Rounded.SignalCellularAlt,
                    title = onMobileDataTitle,
                    badge = stringResource(R.string.in_use).takeIf { metered == true },
                    value = cellularQuality.localizedLabel(),
                    onClick = { picking = QualityTarget.CELLULAR },
                )
            }
            // Sits with the quality ceilings rather than with Playback: it
            // decides which version of a track gets fetched, the same question
            // the two rows above answer, and not how one is played back.
            //
            // Greyed rather than hidden where the device can't decode E-AC-3.
            // A missing row reads as a feature the app doesn't have; a disabled
            // one with a reason under it is the difference between "Sonariq
            // has no Atmos" and "this phone has no Dolby decoder", and only the
            // second is true. The stored preference is left untouched either
            // way — see [AppSettings.dolbyAtmos].
            val dolbyAtmosTitle = stringResource(R.string.dolby_atmos)
            row(dolbyAtmosTitle, "surround", "e-ac-3") {
                SettingsRow(
                    iconPainter = painterResource(R.drawable.ic_dolby_atmos),
                    title = dolbyAtmosTitle,
                    subtitle = stringResource(
                        if (dolbyAtmosSupported) {
                            R.string.dolby_atmos_subtitle
                        } else {
                            R.string.dolby_atmos_unavailable
                        },
                    ),
                    enabled = dolbyAtmosSupported,
                    trailing = {
                        Switch(
                            checked = dolbyAtmos && dolbyAtmosSupported,
                            onCheckedChange = AppSettings::setDolbyAtmos,
                            enabled = dolbyAtmosSupported,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setDolbyAtmos(!dolbyAtmos) },
                )
            }
            // The overflow for everything audio that isn't a quality ceiling:
            // per-device EQ, mono + balance, the animated canvas, and data
            // saver. One row in, so the audio group keeps its shape.
            val soundAndDataTitle = stringResource(R.string.sound_and_data)
            row(soundAndDataTitle, "sound", "data", "equalizer", "mono", "canvas", "data saver") {
                SettingsRow(
                    icon = Icons.Rounded.Tune,
                    title = soundAndDataTitle,
                    subtitle = stringResource(R.string.sound_and_data_subtitle),
                    trailing = { Chevron() },
                    onClick = { showSoundAndData = true },
                )
            }
        }

        // Its own group rather than rows bolted onto the two above, because a
        // download is not a third kind of connection. The ceilings answer "what
        // does this minute cost"; these answer "what am I keeping, and when may
        // it be fetched" — and those two questions only make sense read
        // together, which is what puts them side by side here.
        if (settingsCategoryVisible("library")) SearchableSettingsGroup(search, header = stringResource(R.string.downloads), headerIcon = Icons.Rounded.Download) {
            val downloadQualityTitle = stringResource(R.string.download_quality)
            row(downloadQualityTitle, "offline", "lossless") {
                SettingsRow(
                    icon = Icons.Rounded.Download,
                    title = downloadQualityTitle,
                    subtitle = stringResource(R.string.download_quality_subtitle, downloadQuality.perTrack),
                    value = downloadQuality.localizedLabel(),
                    onClick = { pickingDownloadQuality = true },
                )
            }
            // Reads as part of Download quality above it, not as a setting
            // of its own — same treatment as Play animated cover over
            // cellular gets under Animated cover art.
            val downloadWifiOnlyTitle = stringResource(R.string.download_wifi_only)
            row(downloadWifiOnlyTitle, "wi-fi", "cellular", divided = false) {
                SettingsSubRow(
                    title = downloadWifiOnlyTitle,
                    checked = wifiOnlyDownloads,
                    onCheckedChange = AppSettings::setWifiOnlyDownloads,
                    badge = stringResource(R.string.blocking).takeIf { wifiOnlyDownloads && metered == true },
                )
            }
            val exportDownloadsTitle = stringResource(R.string.export_compatible_downloads)
            row(exportDownloadsTitle, "music folder", divided = false) {
                SettingsSubRow(
                    title = exportDownloadsTitle,
                    checked = exportDownloads,
                    onCheckedChange = AppSettings::setExportDownloads,
                    subtitle = "Music/Sonariq".takeIf { exportDownloads },
                )
            }
            val smartDownloadsTitle = stringResource(R.string.smart_downloads)
            row(smartDownloadsTitle, "smart", "automatic", "most played") {
                SettingsSubRow(
                    title = smartDownloadsTitle,
                    subtitle = stringResource(R.string.smart_downloads_subtitle),
                    checked = smartDownloadsEnabled,
                    onCheckedChange = AppSettings::setSmartDownloadsEnabled,
                )
            }
            if (smartDownloadsEnabled) {
                val smartCountTitle = stringResource(R.string.smart_downloads_count)
                row(smartCountTitle, "smart", "songs", "25", "50", "100", divided = false) {
                    SmartDownloadsCountRow(
                        selected = smartDownloadsCount,
                        onSelect = AppSettings::setSmartDownloadsCount,
                    )
                }
                val smartWifiTitle = stringResource(R.string.smart_downloads_wifi_only)
                row(smartWifiTitle, "smart", "wi-fi", "cellular", divided = false) {
                    SettingsSubRow(
                        title = smartWifiTitle,
                        checked = smartDownloadsWifiOnly,
                        onCheckedChange = AppSettings::setSmartDownloadsWifiOnly,
                    )
                }
                val smartRefreshTitle = stringResource(R.string.smart_downloads_refresh_now)
                row(smartRefreshTitle, "smart", "refresh", "update", divided = false) {
                    val estimateText = stringResource(
                        R.string.smart_downloads_estimate,
                        com.music.sonariq.download.SmartDownloads.formatBytes(
                            com.music.sonariq.download.SmartDownloads.estimatedBytes(),
                        ),
                    )
                    SmartDownloadsRefreshRow(
                        estimate = estimateText,
                        refreshing = smartRefreshing,
                        result = smartRefreshResult,
                        onRefresh = {
                            smartRefreshing = true
                            smartRefreshResult = null
                            smartDownloadScope.launch {
                                val queued = runCatching {
                                    com.music.sonariq.download.SmartDownloads.refresh(context)
                                }.getOrDefault(0)
                                smartRefreshResult = context.resources.getQuantityString(
                                    R.plurals.smart_downloads_queued, queued, queued,
                                )
                                smartRefreshing = false
                            }
                        },
                    )
                }
            }
            // The master switch: only downloaded tracks play, and the
            // streaming-only tabs are hidden. Lives with the other download
            // answers because it is one: "what may I play with no network".
            val offlineModeTitle = stringResource(R.string.offline_mode)
            row(offlineModeTitle, "offline", "no network", "airplane") {
                SettingsRow(
                    icon = Icons.Rounded.CloudOff,
                    title = offlineModeTitle,
                    subtitle = stringResource(R.string.offline_mode_subtitle),
                    trailing = {
                        Switch(
                            checked = offlineMode,
                            onCheckedChange = AppSettings::setOfflineMode,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setOfflineMode(!offlineMode) },
                )
            }
            // Auto-downloads and scheduled downloads. The composable emits its
            // own rows and manages its own dialogs; it reads and writes
            // AppSettings directly and schedules its workers, so the group
            // only hands it the local playlists for the picker. One entry so
            // the block filters and divides as a unit.
            val autoDownloadsTitle = stringResource(R.string.library_auto_downloads)
            row(autoDownloadsTitle, "auto", "download", "schedule", "scheduled", "liked", "playlist", "wi-fi", "overnight") {
                AutoDownloadSettings(playlists = localPlaylists.map { it.id to it.title })
            }
        }

        // Concert alerts: upcoming shows by the listener's top artists, via
        // Ticketmaster's Discovery API. The API is free but keyed, and the key
        // is the user's to bring — see the dialog below.
        if (settingsCategoryVisible("accounts")) SearchableSettingsGroup(search, header = stringResource(R.string.concerts), headerIcon = Icons.Rounded.ConfirmationNumber) {
            val concertAlertsTitle = stringResource(R.string.concert_alerts)
            row(concertAlertsTitle, "concerts", "shows", "gigs", "tour", "live") {
                SettingsRow(
                    icon = Icons.Rounded.ConfirmationNumber,
                    title = concertAlertsTitle,
                    subtitle = stringResource(R.string.concert_alerts_subtitle),
                    trailing = {
                        Switch(
                            checked = concertAlertsEnabled,
                            onCheckedChange = AppSettings::setConcertAlertsEnabled,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setConcertAlertsEnabled(!concertAlertsEnabled) },
                )
            }
            if (concertAlertsEnabled) {
                val apiKeyTitle = stringResource(R.string.ticketmaster_api_key)
                row(apiKeyTitle, "ticketmaster", "api key", "key", divided = false) {
                    SettingsRow(
                        icon = Icons.Rounded.Key,
                        title = apiKeyTitle,
                        subtitle = if (ticketmasterApiKey.isBlank()) {
                            stringResource(R.string.ticketmaster_api_key_subtitle)
                        } else {
                            ticketmasterApiKey
                        },
                        trailing = {},
                        onClick = { showTicketmasterKeyDialog = true },
                    )
                }
                val checkNowTitle = stringResource(R.string.concerts_check_now)
                row(checkNowTitle, "concerts", "check", "refresh", "update", divided = false) {
                    SettingsRow(
                        icon = Icons.Rounded.Refresh,
                        title = checkNowTitle,
                        subtitle = concertsRefreshResult,
                        enabled = !concertsRefreshing && ticketmasterApiKey.isNotBlank(),
                        trailing = {
                            if (concertsRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        },
                        onClick = {
                            concertsRefreshing = true
                            concertsRefreshResult = null
                            concertsScope.launch {
                                val fresh = runCatching {
                                    com.music.sonariq.data.concerts.ConcertsRepository.refresh(context)
                                }.getOrDefault(0)
                                concertsRefreshResult = context.resources.getQuantityString(
                                    R.plurals.concerts_check_result,
                                    fresh,
                                    fresh,
                                )
                                concertsRefreshing = false
                            }
                        },
                    )
                }
            }
        }
        if (settingsCategoryVisible("playback")) SearchableSettingsGroup(search, header = stringResource(R.string.playback), headerIcon = Icons.Rounded.PlayArrow) {
            // Autoplay: the master switch, then the vibe engine's own rows.
            // The vibe rows only act while vibe autoplay is on, so they dim
            // when it is off.
            val autoplayTitle = stringResource(R.string.autoplay)
            row(autoplayTitle, "autoplay", "radio", "similar", "queue") {
                SettingsRow(
                    icon = Icons.Rounded.Repeat,
                    title = autoplayTitle,
                    subtitle = stringResource(R.string.autoplay_subtitle),
                    trailing = {
                        Switch(
                            checked = autoplaySetting,
                            onCheckedChange = AppSettings::setAutoplay,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setAutoplay(!autoplaySetting) },
                )
            }
            val vibeAutoplayTitle = stringResource(R.string.vibe_autoplay)
            row(vibeAutoplayTitle, "autoplay", "vibe", "mood") {
                SettingsRow(
                    icon = Icons.Rounded.SentimentSatisfied,
                    title = vibeAutoplayTitle,
                    subtitle = stringResource(R.string.vibe_autoplay_subtitle),
                    trailing = {
                        Switch(
                            checked = vibeAutoplay,
                            onCheckedChange = AppSettings::setVibeAutoplay,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setVibeAutoplay(!vibeAutoplay) },
                )
            }
            val vibeForgottenFavoritesTitle = stringResource(R.string.vibe_forgotten_favorites)
            row(vibeForgottenFavoritesTitle, "autoplay", "vibe", "favorites", "rediscover") {
                SettingsRow(
                    icon = Icons.Rounded.Favorite,
                    title = vibeForgottenFavoritesTitle,
                    subtitle = stringResource(R.string.vibe_forgotten_favorites_subtitle),
                    enabled = vibeAutoplay,
                    trailing = {
                        Switch(
                            checked = vibeForgottenFavorites,
                            onCheckedChange = AppSettings::setVibeForgottenFavorites,
                            enabled = vibeAutoplay,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = {
                        if (vibeAutoplay) AppSettings.setVibeForgottenFavorites(!vibeForgottenFavorites)
                    },
                )
            }
            val vibeStrictnessTitle = stringResource(R.string.vibe_strictness)
            row(vibeStrictnessTitle, "autoplay", "vibe", "strictness", "adventurous") {
                val strictnessLabel = when {
                    vibeStrictness < 0.5f -> stringResource(R.string.vibe_pure)
                    vibeStrictness < 0.7f -> stringResource(R.string.vibe_balanced)
                    else -> stringResource(R.string.vibe_adventurous)
                }
                SliderRow(
                    icon = Icons.Rounded.Tune,
                    title = vibeStrictnessTitle,
                    subtitle = stringResource(R.string.vibe_strictness_subtitle),
                    value = strictnessLabel,
                    sliderValue = vibeStrictness,
                    onSliderValue = AppSettings::setVibeStrictness,
                    valueRange = AppSettings.MIN_VIBE_STRICTNESS..AppSettings.MAX_VIBE_STRICTNESS,
                    steps = 5,
                    enabled = vibeAutoplay,
                )
            }
            val preferMusicOnlyTitle = stringResource(R.string.prefer_music_only)
            row(preferMusicOnlyTitle, "video", "audio", "music video") {
                SettingsRow(
                    icon = Icons.Rounded.SmartDisplay,
                    title = preferMusicOnlyTitle,
                    subtitle = stringResource(R.string.prefer_music_only_subtitle),
                    trailing = {
                        Switch(
                            checked = preferMusicOnly,
                            onCheckedChange = AppSettings::setPreferMusicOnly,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setPreferMusicOnly(!preferMusicOnly) },
                )
            }
            val outputPrecisionTitle = stringResource(R.string.output_precision)
            row(outputPrecisionTitle, "pcm", "bit depth", "sample rate", "dac") {
                SettingsRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = outputPrecisionTitle,
                    subtitle = buildString {
                        append(outputStatus.sink)
                        append(" · ")
                        append(outputStatus.deviceName)
                        (outputStatus.actualSampleRateHz ?: outputStatus.sampleRatesHz.firstOrNull())
                            ?.let { append(" · ${it / 1000.0} kHz") }
                        append(" · ")
                        append(AudioOutputStatus.encodingLabel(outputStatus))
                    },
                )
                SegmentedControl(
                    options = OutputPcmMode.entries.map(OutputPcmMode::label),
                    selectedIndex = OutputPcmMode.entries.indexOf(outputPcmMode),
                    onSelect = { AppSettings.setOutputPcmMode(OutputPcmMode.entries[it]) },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val preferUsbDacTitle = stringResource(R.string.prefer_usb_dac)
            row(preferUsbDacTitle, "headphone", "output") {
                SettingsSubRow(
                    title = preferUsbDacTitle,
                    checked = preferUsbDac,
                    onCheckedChange = AppSettings::setPreferUsbDac,
                    badge = stringResource(R.string.connected).takeIf { outputStatus.isUsb },
                )
            }
            val loudnessTitle = stringResource(R.string.loudness_normalization)
            row(loudnessTitle, "loudness", "volume", "normalize", "replaygain", "lufs") {
                SettingsRow(
                    icon = Icons.Rounded.VolumeUp,
                    title = loudnessTitle,
                    subtitle = stringResource(R.string.loudness_normalization_subtitle),
                    trailing = {
                        Switch(
                            checked = loudnessNormalization,
                            onCheckedChange = AppSettings::setLoudnessNormalization,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setLoudnessNormalization(!loudnessNormalization) },
                )
            }
            val loudnessSpeakerTitle = stringResource(R.string.loudness_off_on_speaker)
            row(loudnessSpeakerTitle, "loudness", "speaker", "normalize") {
                SettingsSubRow(
                    title = loudnessSpeakerTitle,
                    checked = loudnessOffOnSpeaker,
                    onCheckedChange = AppSettings::setLoudnessOffOnSpeaker,
                )
            }
            // Automix decides its own length from each pair of tracks —
            // tempo, key, structure — so it replaces the manual slider rather
            // than needing it set to anything first.
            if (!smartFade) {
                val crossfadeTitle = stringResource(R.string.crossfade)
                row(crossfadeTitle, "fade", "gapless") {
                    SliderRow(
                        icon = Icons.Rounded.Waves,
                        title = crossfadeTitle,
                        subtitle = stringResource(R.string.crossfade_subtitle),
                        value = if (crossfade == 0) stringResource(R.string.off) else "${crossfade}s",
                        sliderValue = crossfade.toFloat(),
                        onSliderValue = { AppSettings.setCrossfadeSeconds(it.roundToInt()) },
                        valueRange = 0f..12f,
                        steps = 11,
                    )
                }
                // DJ mix is its own toggle, distinct from the fixed-length
                // slider above: when on, each transition's length is decided
                // from the two tracks' measured tempo and energy — long
                // blends for matching songs, quick cuts for clashing ones —
                // with the slider setting only the maximum.
                val djMixTitle = stringResource(R.string.dj_mix)
                row(djMixTitle, "dj", "mix", "tempo", "energy", "blend") {
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = djMixTitle,
                        subtitle = stringResource(R.string.dj_mix_subtitle),
                        trailing = {
                            Switch(
                                checked = djMix,
                                onCheckedChange = AppSettings::setDjMixEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setDjMixEnabled(!djMix) },
                    )
                }
            }
            val automixTitle = stringResource(R.string.automix)
            row(automixTitle, "crossfade", "smart fade", "mix") {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = automixTitle,
                    subtitle = if (smartFade) {
                        stringResource(R.string.automix_enabled_subtitle)
                    } else {
                        stringResource(R.string.automix_disabled_subtitle)
                    },
                    trailing = {
                        Switch(
                            checked = smartFade,
                            onCheckedChange = AppSettings::setSmartFadeEnabled,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setSmartFadeEnabled(!smartFade) },
                )
            }
            val automixPerformanceTitle = stringResource(R.string.automix_performance)
            row(automixPerformanceTitle, "cpu", "battery") {
                SettingsRow(
                    icon = Icons.Rounded.Tune,
                    title = automixPerformanceTitle,
                    subtitle = stringResource(R.string.automix_performance_subtitle),
                    value = automixPerformance.localizedLabel(),
                    onClick = { pickingAutomixPerformance = true },
                )
            }
            val aiDjTitle = stringResource(R.string.ai_dj_title)
            row(aiDjTitle, "ai", "dj", "transition") {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = aiDjTitle,
                    subtitle = stringResource(R.string.ai_dj_subtitle),
                    trailing = {
                        Switch(
                            checked = aiDjEnabled,
                            onCheckedChange = { AppSettings.setAiDjEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setAiDjEnabled(!aiDjEnabled) },
                )
            }
            val skipSilenceTitle = stringResource(R.string.skip_silence)
            row(skipSilenceTitle, "silence") {
                SettingsRow(
                    icon = Icons.AutoMirrored.Rounded.VolumeOff,
                    title = skipSilenceTitle,
                    // Silence skipping is Media3's own processor, and
                    // `DefaultAudioSink.configure` appends that processor list
                    // only on its 16-bit branch — the float branch gets the
                    // format converter and nothing else. So on a float track
                    // this switch really does nothing, and the row says so
                    // rather than letting someone toggle it and wonder. The
                    // equaliser is unaffected: it runs upstream of that sink.
                    subtitle = if (outputStatus.actualEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                        stringResource(R.string.skip_silence_float_subtitle)
                    } else {
                        stringResource(R.string.skip_silence_subtitle)
                    },
                    trailing = {
                        Switch(
                            checked = skipSilence,
                            onCheckedChange = AppSettings::setSkipSilence,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setSkipSilence(!skipSilence) },
                )
            }
            val spatialAudioTitle = stringResource(R.string.spatial_audio)
            row(spatialAudioTitle, "surround", "3d") {
                SettingsRow(
                    icon = Icons.Rounded.SurroundSound,
                    title = spatialAudioTitle,
                    // Widening a JOC stream would fight the object-based mix
                    // Dolby has already spatialized, so the service holds this
                    // off for the duration of an Atmos track — see
                    // `PlaybackService.applySpatialAudioEnabled`. Said on the
                    // row because the switch stays where the listener left it,
                    // and a switch reading "on" over an effect that is not
                    // running is the same silent lie the equaliser screen used
                    // to tell.
                    subtitle = if (playingDolbyAtmos) {
                        stringResource(R.string.spatial_audio_atmos_subtitle)
                    } else {
                        stringResource(R.string.spatial_audio_subtitle)
                    },
                    trailing = {
                        Switch(
                            checked = spatialAudio,
                            onCheckedChange = AppSettings::setSpatialAudio,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setSpatialAudio(!spatialAudio) },
                )
            }
            // The system panel is not listed here as well. A device with a
            // Dolby or Dirac panel has something Sonariq cannot reproduce and
            // keeps its row — but one level in, at the foot of the equaliser
            // screen, rather than as a second equaliser entry alongside ours.
            val equalizerTitle = stringResource(R.string.equalizer)
            row(equalizerTitle, "eq", "bass", "treble") {
                SettingsRow(
                    icon = Icons.Rounded.Tune,
                    title = equalizerTitle,
                    subtitle = stringResource(R.string.equalizer_subtitle),
                    onClick = onEqualizer,
                )
            }
            // Double-tap the artwork's left/right halves to seek -/+10s. The
            // gesture layer reads this itself; the row is only the switch.
            val artworkGesturesTitle = stringResource(R.string.ux_gestures_title)
            row(artworkGesturesTitle, "artwork", "gesture", "double-tap", "seek", "double tap") {
                SettingsRow(
                    icon = Icons.Rounded.TouchApp,
                    title = artworkGesturesTitle,
                    subtitle = stringResource(R.string.ux_gestures_subtitle),
                    trailing = {
                        Switch(
                            checked = artworkGesturesEnabled,
                            onCheckedChange = AppSettings::setArtworkGesturesEnabled,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setArtworkGesturesEnabled(!artworkGesturesEnabled) },
                )
            }
        }


        // Autoplay 2.21: where the continuation comes from and the shapes it
        // may take — source weights, exploration, bans, activity, wind-down
        // and workout sessions. Its own group rather than more rows on
        // Playback, which is where the master switch and the vibe engine stay.
        if (settingsCategoryVisible("playback")) SearchableSettingsGroup(search, header = stringResource(R.string.autoplay_section), headerIcon = Icons.Rounded.AutoAwesome) {
            val mixLibraryTitle = stringResource(R.string.autoplay_mix_library)
            row(mixLibraryTitle, "autoplay", "mix", "weight", "source", "library") {
                SliderRow(
                    icon = Icons.Rounded.LibraryMusic,
                    title = mixLibraryTitle,
                    value = autoplayMixLibrary.toString(),
                    sliderValue = autoplayMixLibrary.toFloat(),
                    onSliderValue = { AppSettings.setAutoplayMixLibrary(it.roundToInt()) },
                    valueRange = 0f..100f,
                    steps = 99,
                )
            }
            val mixDownloadsTitle = stringResource(R.string.autoplay_mix_downloads)
            row(mixDownloadsTitle, "autoplay", "mix", "weight", "source", "download", divided = false) {
                SliderRow(
                    icon = Icons.Rounded.Download,
                    title = mixDownloadsTitle,
                    value = autoplayMixDownloads.toString(),
                    sliderValue = autoplayMixDownloads.toFloat(),
                    onSliderValue = { AppSettings.setAutoplayMixDownloads(it.roundToInt()) },
                    valueRange = 0f..100f,
                    steps = 99,
                )
            }
            val mixDiscoveryTitle = stringResource(R.string.autoplay_mix_discovery)
            row(mixDiscoveryTitle, "autoplay", "mix", "weight", "source", "discovery", "new", divided = false) {
                SliderRow(
                    icon = Icons.Rounded.Star,
                    title = mixDiscoveryTitle,
                    value = autoplayMixDiscovery.toString(),
                    sliderValue = autoplayMixDiscovery.toFloat(),
                    onSliderValue = { AppSettings.setAutoplayMixDiscovery(it.roundToInt()) },
                    valueRange = 0f..100f,
                    steps = 99,
                )
            }
            val mixCaption = stringResource(R.string.autoplay_mix_caption)
            row(mixCaption, "autoplay", "weights", divided = false) {
                Text(
                    text = mixCaption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = TEXT_INSET, end = ROW_INSET, bottom = 12.dp),
                )
            }
            val explorationTitle = stringResource(R.string.autoplay_exploration)
            row(explorationTitle, "autoplay", "exploration", "safe", "adventurous") {
                SettingsRow(
                    icon = Icons.Rounded.Tune,
                    title = explorationTitle,
                    subtitle = stringResource(R.string.autoplay_exploration_subtitle),
                )
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.autoplay_exploration_safe),
                        stringResource(R.string.autoplay_exploration_balanced),
                        stringResource(R.string.autoplay_exploration_adventurous),
                    ),
                    selectedIndex = autoplayExploration,
                    onSelect = AppSettings::setAutoplayExploration,
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val discoveryModeTitle = stringResource(R.string.autoplay_discovery_mode)
            row(discoveryModeTitle, "autoplay", "discovery", "new", "unplayed") {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = discoveryModeTitle,
                    subtitle = stringResource(R.string.autoplay_discovery_mode_subtitle),
                    trailing = {
                        Switch(
                            checked = autoplayDiscoveryMode,
                            onCheckedChange = AppSettings::setAutoplayDiscoveryMode,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setAutoplayDiscoveryMode(!autoplayDiscoveryMode) },
                )
            }
            val downloadsOnlyTitle = stringResource(R.string.autoplay_downloads_only)
            row(downloadsOnlyTitle, "autoplay", "downloads", "offline", "downloaded only") {
                SettingsRow(
                    icon = Icons.Rounded.Download,
                    title = downloadsOnlyTitle,
                    subtitle = stringResource(R.string.autoplay_downloads_only_subtitle),
                    trailing = {
                        Switch(
                            checked = autoplayDownloadsOnly,
                            onCheckedChange = AppSettings::setAutoplayDownloadsOnly,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setAutoplayDownloadsOnly(!autoplayDownloadsOnly) },
                )
            }
            val activityAutoplayTitle = stringResource(R.string.activity_autoplay)
            row(activityAutoplayTitle, "autoplay", "activity", "steps", "motion", "sensors") {
                SettingsRow(
                    icon = Icons.Rounded.Sensors,
                    title = activityAutoplayTitle,
                    subtitle = stringResource(R.string.activity_autoplay_subtitle),
                    trailing = {
                        Switch(
                            checked = activityAutoplay,
                            onCheckedChange = AppSettings::setActivityAutoplay,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setActivityAutoplay(!activityAutoplay) },
                )
            }
            // The never-play list: bans are added from a song's or artist's
            // menu, so this row manages and clears them rather than creating
            // new ones. Empty, it explains where bans come from instead.
            val neverTitle = stringResource(R.string.autoplay_never_title)
            val neverCount = buildString {
                if (autoplayBannedArtists.isNotEmpty()) {
                    append(
                        context.resources.getQuantityString(
                            R.plurals.autoplay_banned_artists_count,
                            autoplayBannedArtists.size,
                            autoplayBannedArtists.size,
                        ),
                    )
                }
                if (autoplayBannedArtists.isNotEmpty() && autoplayBannedSongIds.isNotEmpty()) {
                    append(" · ")
                }
                if (autoplayBannedSongIds.isNotEmpty()) {
                    append(
                        context.resources.getQuantityString(
                            R.plurals.autoplay_banned_songs_count,
                            autoplayBannedSongIds.size,
                            autoplayBannedSongIds.size,
                        ),
                    )
                }
            }
            row(neverTitle, "autoplay", "never", "ban", "banned", "block", *autoplayBannedArtists.toTypedArray()) {
                SettingsRow(
                    icon = Icons.Rounded.Block,
                    title = neverTitle,
                    subtitle = stringResource(R.string.autoplay_never_empty)
                        .takeIf { autoplayBannedArtists.isEmpty() && autoplayBannedSongIds.isEmpty() },
                    value = neverCount.takeIf { it.isNotEmpty() },
                    onClick = { showNeverAutoplay = !showNeverAutoplay },
                )
            }
            if (showNeverAutoplay && autoplayBannedArtists.isNotEmpty()) {
                row(stringResource(R.string.autoplay_never_artists), "autoplay", "banned", "artists", divided = false) {
                    Text(
                        text = stringResource(R.string.autoplay_never_artists),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = TEXT_INSET, end = ROW_INSET, top = 4.dp, bottom = 2.dp),
                    )
                }
                autoplayBannedArtists.sorted().forEach { artist ->
                    row(artist, "autoplay", "banned", "artist", divided = false) {
                        BannedItemRow(
                            icon = Icons.Rounded.Person,
                            label = artist.replaceFirstChar { char ->
                                if (char.isLowerCase()) char.titlecase(Locale.ROOT) else char.toString()
                            },
                            onRemove = { AppSettings.unbanArtist(artist) },
                        )
                    }
                }
            }
            if (showNeverAutoplay && autoplayBannedSongIds.isNotEmpty()) {
                row(stringResource(R.string.autoplay_never_songs), "autoplay", "banned", "songs", divided = false) {
                    Text(
                        text = stringResource(R.string.autoplay_never_songs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = TEXT_INSET, end = ROW_INSET, top = 4.dp, bottom = 2.dp),
                    )
                }
                autoplayBannedSongIds.sorted().forEach { id ->
                    row(bannedSongTitles[id] ?: id, "autoplay", "banned", "song", divided = false) {
                        BannedItemRow(
                            icon = Icons.Rounded.LibraryMusic,
                            label = bannedSongTitles[id] ?: id.take(8),
                            onRemove = { AppSettings.unbanSong(id) },
                        )
                    }
                }
            }
            val windDownTitle = stringResource(R.string.autoplay_wind_down)
            row(windDownTitle, "wind down", "bedtime", "sleep", "evening") {
                SettingsRow(
                    icon = Icons.Rounded.Bedtime,
                    title = windDownTitle,
                    subtitle = stringResource(R.string.autoplay_wind_down_subtitle),
                    trailing = {
                        Switch(
                            checked = windDownEnabled,
                            onCheckedChange = AppSettings::setWindDownEnabled,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setWindDownEnabled(!windDownEnabled) },
                )
            }
            if (windDownEnabled) {
                val bedtimeTitle = stringResource(R.string.autoplay_wind_down_bedtime)
                row(bedtimeTitle, "wind down", "bedtime", divided = false) {
                    StepperRow(
                        title = bedtimeTitle,
                        value = "%02d:%02d".format(windDownBedtimeMinutes / 60, windDownBedtimeMinutes % 60),
                        onMinus = {
                            AppSettings.setWindDownBedtimeMinutes(
                                (windDownBedtimeMinutes - 15 + 1440) % 1440,
                            )
                        },
                        onPlus = {
                            AppSettings.setWindDownBedtimeMinutes(
                                (windDownBedtimeMinutes + 15) % 1440,
                            )
                        },
                    )
                }
                val leadTitle = stringResource(R.string.autoplay_wind_down_lead)
                row(leadTitle, "wind down", "lead", "before bed", divided = false) {
                    val leadOptions = listOf(30, 60, 90, 120)
                    val leadIndex = leadOptions.indexOf(windDownLeadMinutes).takeIf { it >= 0 } ?: 1
                    StepperRow(
                        title = leadTitle,
                        value = stringResource(R.string.autoplay_lead_minutes, windDownLeadMinutes),
                        onMinus = {
                            if (leadIndex > 0) AppSettings.setWindDownLeadMinutes(leadOptions[leadIndex - 1])
                        },
                        onPlus = {
                            if (leadIndex < leadOptions.lastIndex) {
                                AppSettings.setWindDownLeadMinutes(leadOptions[leadIndex + 1])
                            }
                        },
                        minusEnabled = leadIndex > 0,
                        plusEnabled = leadIndex < leadOptions.lastIndex,
                    )
                }
            }
            val workoutTitle = stringResource(R.string.autoplay_workout)
            row(workoutTitle, "workout", "exercise", "gym", "session") {
                SettingsRow(
                    icon = Icons.Rounded.FitnessCenter,
                    title = workoutTitle,
                    subtitle = stringResource(R.string.autoplay_workout_subtitle),
                    trailing = {
                        Switch(
                            checked = workoutMode,
                            onCheckedChange = AppSettings::setWorkoutMode,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setWorkoutMode(!workoutMode) },
                )
            }
            if (workoutMode) {
                val workoutLengthTitle = stringResource(R.string.autoplay_workout_length)
                row(workoutLengthTitle, "workout", "length", "duration", divided = false) {
                    StepperRow(
                        title = workoutLengthTitle,
                        value = stringResource(R.string.autoplay_minutes, workoutLengthMinutes),
                        onMinus = {
                            AppSettings.setWorkoutLengthMinutes(
                                (workoutLengthMinutes - 15).coerceAtLeast(15),
                            )
                        },
                        onPlus = {
                            AppSettings.setWorkoutLengthMinutes(
                                (workoutLengthMinutes + 15).coerceAtMost(120),
                            )
                        },
                        minusEnabled = workoutLengthMinutes > 15,
                        plusEnabled = workoutLengthMinutes < 120,
                    )
                }
            }
            val energyCurveTitle = stringResource(R.string.autoplay_energy_curve)
            row(energyCurveTitle, "energy", "curve", "workout", "peak", "steady") {
                SettingsRow(
                    icon = Icons.Rounded.TrendingUp,
                    title = energyCurveTitle,
                )
                EnergyCurvePills(
                    selected = energyCurve,
                    onSelect = AppSettings::setEnergyCurve,
                )
            }
        }

        if (settingsCategoryVisible("appearance")) SearchableSettingsGroup(search, header = stringResource(R.string.appearance), headerIcon = Icons.Rounded.Palette) {
            val themeTitle = stringResource(R.string.theme)
            row(themeTitle, "dark mode", "light mode") {
                SettingsRow(icon = Icons.Rounded.Brightness4, title = themeTitle)
                SegmentedControl(
                    options = ThemeMode.entries.map { it.localizedLabel() },
                    selectedIndex = ThemeMode.entries.indexOf(theme),
                    onSelect = { AppSettings.setThemeMode(ThemeMode.entries[it]) },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val playerStyleTitle = stringResource(R.string.player_style)
            row(playerStyleTitle, "player", "vinyl", "record", "now playing") {
                SettingsRow(
                    icon = Icons.Rounded.MusicNote,
                    title = playerStyleTitle,
                    subtitle = stringResource(R.string.player_style_subtitle),
                )
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.player_style_ambient),
                        stringResource(R.string.player_style_vinyl),
                    ),
                    selectedIndex = com.music.sonariq.data.settings.PlayerStyle.entries.indexOf(playerStyle),
                    onSelect = {
                        AppSettings.setPlayerStyle(
                            com.music.sonariq.data.settings.PlayerStyle.entries[it],
                        )
                    },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            val liveThemeTitle = stringResource(R.string.live_theme)
            row(liveThemeTitle, "live theme", "animated", "background", "smoke", "snow", "sakura", "aurora", "rain", "neon", "starry") {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = liveThemeTitle,
                    subtitle = stringResource(R.string.live_theme_subtitle),
                )
                LiveThemePills(
                    selected = liveTheme,
                    onSelect = AppSettings::setLiveTheme,
                )
            }
            val accentColorTitle = stringResource(R.string.accent_color)
            row(accentColorTitle, "accent", "color", "colour", "tint") {
                SettingsRow(
                    icon = Icons.Rounded.Palette,
                    title = accentColorTitle,
                    subtitle = customAccentArgb?.let {
                        stringResource(R.string.custom) + " · #" + "%06X".format(0xFFFFFF and it)
                    } ?: accent.localizedLabel(),
                )
                AccentPicker(
                    selected = accent,
                    onSelect = AppSettings::setAccentColor,
                    darkTheme = when (theme) {
                        ThemeMode.SYSTEM -> isSystemInDarkTheme()
                        ThemeMode.LIGHT -> false
                        ThemeMode.DARK -> true
                    },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                    showHoliday = winterActive,
                )
            }
            val winterThemeTitle = "Winter theme"
            row(winterThemeTitle, "winter", "december", "season", "snow") {
                SettingsRow(
                    icon = Icons.Rounded.AcUnit,
                    title = winterThemeTitle,
                    subtitle = "Frosted emerald, falling snow and seasonal shelves. " +
                        "Auto follows December and switches off in January.",
                )
                SegmentedControl(
                    options = listOf("Auto", "On", stringResource(R.string.off)),
                    selectedIndex = com.music.sonariq.data.season.WinterThemeMode.entries
                        .indexOf(winterThemeMode),
                    onSelect = {
                        AppSettings.setWinterThemeMode(
                            com.music.sonariq.data.season.WinterThemeMode.entries[it],
                        )
                    },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            if (winterActive) {
                val snowfallTitle = "Snowfall"
                row(snowfallTitle, "snow", "snowfall") {
                    SettingsRow(
                        icon = Icons.Rounded.AcUnit,
                        title = snowfallTitle,
                        subtitle = "Snow over the Home page",
                        trailing = {
                            Switch(
                                checked = snowfallHome,
                                onCheckedChange = AppSettings::setSnowfallHome,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setSnowfallHome(!snowfallHome) },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.MusicNote,
                        title = snowfallTitle,
                        subtitle = "Snow over the player artwork",
                        trailing = {
                            Switch(
                                checked = snowfallPlayer,
                                onCheckedChange = AppSettings::setSnowfallPlayer,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setSnowfallPlayer(!snowfallPlayer) },
                    )
                }
            }
            row(stringResource(R.string.custom_color), "custom", "picker", "hex", "any color") {
                val darkForPicker = when (theme) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                SettingsRow(
                    icon = Icons.Rounded.Palette,
                    title = stringResource(R.string.custom_color),
                    subtitle = customAccentArgb?.let {
                        "#" + "%06X".format(0xFFFFFF and it)
                    } ?: stringResource(R.string.custom_color_subtitle),
                    trailing = {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    customAccentArgb?.let { Color(it) }
                                        ?: Color(
                                            if (darkForPicker) accent.darkArgb else accent.lightArgb,
                                        ),
                                )
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    CircleShape,
                                ),
                        )
                    },
                    onClick = { showColorPicker = true },
                )
            }
            if (showColorPicker) {
                val darkForPicker = when (theme) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                ColorPickerDialog(
                    initialArgb = customAccentArgb
                        ?: if (darkForPicker) accent.darkArgb.toInt() else accent.lightArgb.toInt(),
                    onDismiss = { showColorPicker = false },
                )
            }
            val dynamicThemeTitle = stringResource(R.string.dynamic_theme)
            row(dynamicThemeTitle, "dynamic", "artwork", "adaptive") {
                SettingsRow(
                    icon = Icons.Rounded.Gradient,
                    title = dynamicThemeTitle,
                    subtitle = stringResource(R.string.dynamic_theme_subtitle),
                    trailing = {
                        Switch(
                            checked = dynamicTheme,
                            onCheckedChange = AppSettings::setDynamicTheme,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setDynamicTheme(!dynamicTheme) },
                )
            }
            val reduceAnimationTitle = stringResource(R.string.reduce_animation)
            row(reduceAnimationTitle, "motion") {
                SettingsRow(
                    icon = Icons.Rounded.MotionPhotosOff,
                    title = reduceAnimationTitle,
                    subtitle = stringResource(R.string.reduce_animation_subtitle),
                    trailing = {
                        Switch(
                            checked = reduceAnimation,
                            onCheckedChange = AppSettings::setReduceAnimation,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setReduceAnimation(!reduceAnimation) },
                )
            }
            val reduceDynamicBlurTitle = stringResource(R.string.reduce_dynamic_blur)
            row(reduceDynamicBlurTitle, "blur", "performance") {
                SettingsRow(
                    icon = Icons.Rounded.BlurOff,
                    title = reduceDynamicBlurTitle,
                    subtitle = stringResource(R.string.reduce_dynamic_blur_subtitle),
                    trailing = {
                        Switch(
                            checked = reduceDynamicBlur,
                            onCheckedChange = AppSettings::setReduceDynamicBlur,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setReduceDynamicBlur(!reduceDynamicBlur) },
                )
            }
            val liquidGlassTitle = stringResource(R.string.liquid_glass)
            row(liquidGlassTitle, "glass", "blur") {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = liquidGlassTitle,
                    subtitle = stringResource(R.string.liquid_glass_subtitle),
                    trailing = {
                        Switch(
                            checked = liquidGlass,
                            onCheckedChange = AppSettings::setLiquidGlass,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setLiquidGlass(!liquidGlass) },
                )
            }
            // Shown at every window size: the full-cover look applies wherever
            // the player runs, in portrait and landscape alike.
            val fullScreenCoverArtTitle = stringResource(R.string.full_screen_cover_art)
            row(fullScreenCoverArtTitle, "artwork", "player") {
                SettingsRow(
                    icon = Icons.Rounded.Fullscreen,
                    title = fullScreenCoverArtTitle,
                    subtitle = stringResource(R.string.full_screen_cover_art_subtitle),
                    trailing = {
                        Switch(
                            checked = fullBleedArtwork,
                            onCheckedChange = AppSettings::setFullBleedArtwork,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setFullBleedArtwork(!fullBleedArtwork) },
                )
            }
            val legacyMeshGradientTitle = stringResource(R.string.legacy_mesh_gradient)
            row(legacyMeshGradientTitle, "background", "player") {
                SettingsRow(
                    icon = Icons.Rounded.Gradient,
                    title = legacyMeshGradientTitle,
                    subtitle = stringResource(R.string.legacy_mesh_gradient_subtitle),
                    trailing = {
                        Switch(
                            checked = legacyMeshGradient,
                            onCheckedChange = AppSettings::setLegacyMeshGradient,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setLegacyMeshGradient(!legacyMeshGradient) },
                )
            }
            val animatedCoverArtTitle = stringResource(R.string.animated_cover_art)
            // Carries the keywords of the rows that only appear once it is on,
            // so searching "spotify" with animated covers switched off turns up
            // the switch that brings the Spotify row back rather than nothing.
            row(animatedCoverArtTitle, "canvas", "video", "spotify") {
                SettingsRow(
                    icon = Icons.Rounded.Animation,
                    title = animatedCoverArtTitle,
                    subtitle = stringResource(R.string.animated_cover_art_subtitle),
                    trailing = {
                        Switch(
                            checked = animatedCanvas,
                            onCheckedChange = AppSettings::setAnimatedCanvas,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setAnimatedCanvas(!animatedCanvas) },
                )
            }
            // Reads as part of the Animated cover art option above it, not
            // as a separate setting. Nothing to narrow while the clip itself
            // is off. Defaults to off: a clip loops for as long as its track
            // plays, so on cellular this is not a one-time video cost but
            // that cost repeated on every loop — see AppSettings.canvasOverCellular.
            if (animatedCanvas) {
                val coverCellularTitle = stringResource(R.string.animated_cover_cellular)
                row(coverCellularTitle, "canvas", "cellular", divided = false) {
                    SettingsSubRow(
                        title = coverCellularTitle,
                        checked = canvasOverCellular,
                        onCheckedChange = AppSettings::setCanvasOverCellular,
                    )
                }
                val spotifyCanvasTitle = stringResource(R.string.integrate_spotify_canvas)
                row(spotifyCanvasTitle, "spotify", "canvas", divided = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSpotifyCanvasAuth)
                            .padding(start = ROW_INSET, end = ROW_INSET, top = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = spotifyCanvasTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Chevron()
                    }
                }
            }
            val visualizerStyleTitle = stringResource(R.string.visualizer_style)
            row(visualizerStyleTitle, "visualizer", "spectrum", "waveform", "audio", "animation") {
                SettingsRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = visualizerStyleTitle,
                    subtitle = stringResource(R.string.visualizer_style_subtitle),
                )
                SegmentedControl(
                    options = VisualizerStyle.entries.map { it.localizedLabel() },
                    selectedIndex = VisualizerStyle.entries.indexOf(visualizerStyle),
                    onSelect = { AppSettings.setVisualizerStyle(VisualizerStyle.entries[it]) },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
            }
            // The sensitivity and battery rows belong to the strip: with the
            // style off there is nothing for them to tune.
            if (visualizerStyle != VisualizerStyle.OFF) {
                val visualizerIntensityTitle = stringResource(R.string.visualizer_intensity)
                row(visualizerIntensityTitle, "visualizer", "sensitivity", divided = false) {
                    SliderRow(
                        icon = Icons.Rounded.Tune,
                        title = visualizerIntensityTitle,
                        subtitle = stringResource(R.string.visualizer_intensity_subtitle),
                        value = "${(visualizerIntensity * 100).roundToInt()}%",
                        sliderValue = visualizerIntensity,
                        onSliderValue = AppSettings::setVisualizerIntensity,
                        valueRange = AppSettings.MIN_VISUALIZER_INTENSITY..
                            AppSettings.MAX_VISUALIZER_INTENSITY,
                        steps = 6,
                    )
                }
                val visualizerBatterySaverTitle = stringResource(R.string.visualizer_battery_saver)
                row(visualizerBatterySaverTitle, "visualizer", "battery", divided = false) {
                    SettingsRow(
                        icon = Icons.Rounded.Bolt,
                        title = visualizerBatterySaverTitle,
                        subtitle = stringResource(R.string.visualizer_battery_saver_subtitle),
                        trailing = {
                            Switch(
                                checked = visualizerBatterySaver,
                                onCheckedChange = AppSettings::setVisualizerBatterySaver,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setVisualizerBatterySaver(!visualizerBatterySaver) },
                    )
                }
            }
        }

        // The lyrics rows that used to sit inside the Appearance group are
        // their own group now, on the Lyrics category's page. Every row is
        // unchanged; only the grouping moved.
        if (settingsCategoryVisible("lyrics")) SearchableSettingsGroup(search, header = "Lyrics", headerIcon = Icons.AutoMirrored.Rounded.Notes) {
            val syncedLyricsTitle = stringResource(R.string.synced_lyrics)
            // Same reasoning as Animated cover art above: the lyrics source and
            // translation rows are only here while this is on.
            row(syncedLyricsTitle, "lyrics", "translation", "lrclib", "musixmatch") {
                SettingsRow(
                    icon = Icons.AutoMirrored.Rounded.Notes,
                    title = syncedLyricsTitle,
                    subtitle = stringResource(R.string.synced_lyrics_subtitle),
                    trailing = {
                        Switch(
                            checked = syncedLyrics,
                            onCheckedChange = AppSettings::setSyncedLyrics,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setSyncedLyrics(!syncedLyrics) },
                )
            }
            // Nothing to choose between while the feature is off, and the
            // sources are third-party services being reached on the user's
            // connection — which is the part worth being able to narrow.
            if (syncedLyrics) {
                val lyricsBlurTitle = stringResource(R.string.blur_unfocused_lyrics)
                row(lyricsBlurTitle, "lyrics", "blur") {
                    SettingsRow(
                        icon = Icons.Rounded.BlurOn,
                        title = lyricsBlurTitle,
                        subtitle = stringResource(R.string.blur_unfocused_lyrics_subtitle),
                        trailing = {
                            Switch(
                                checked = lyricsBlur,
                                onCheckedChange = AppSettings::setLyricsBlur,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setLyricsBlur(!lyricsBlur) },
                    )
                }
                val lyricsFontSizeTitle = stringResource(R.string.lyrics_font_size)
                row(lyricsFontSizeTitle, "lyrics", "font", "size", "text") {
                    SliderRow(
                        icon = Icons.Rounded.FormatSize,
                        title = lyricsFontSizeTitle,
                        subtitle = stringResource(R.string.lyrics_font_size_subtitle),
                        value = "${lyricsFontSizeSp.roundToInt()}",
                        sliderValue = lyricsFontSizeSp,
                        onSliderValue = AppSettings::setLyricsFontSizeSp,
                        valueRange = AppSettings.MIN_LYRICS_FONT_SIZE_SP..
                            AppSettings.MAX_LYRICS_FONT_SIZE_SP,
                        steps = (AppSettings.MAX_LYRICS_FONT_SIZE_SP -
                            AppSettings.MIN_LYRICS_FONT_SIZE_SP).roundToInt() - 1,
                    )
                }
                val lyricsAutoScrollTitle = stringResource(R.string.lyrics_auto_scroll)
                row(lyricsAutoScrollTitle, "lyrics", "scroll", "follow") {
                    SettingsRow(
                        icon = Icons.Rounded.VerticalAlignCenter,
                        title = lyricsAutoScrollTitle,
                        subtitle = stringResource(R.string.lyrics_auto_scroll_subtitle),
                        trailing = {
                            Switch(
                                checked = lyricsAutoScroll,
                                onCheckedChange = AppSettings::setLyricsAutoScroll,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setLyricsAutoScroll(!lyricsAutoScroll) },
                    )
                }
                val lyricsKaraokeTitle = stringResource(R.string.lyrics_karaoke_effects)
                row(lyricsKaraokeTitle, "lyrics", "karaoke", "word", "highlight") {
                    SettingsRow(
                        icon = Icons.Rounded.Mic,
                        title = lyricsKaraokeTitle,
                        subtitle = stringResource(R.string.lyrics_karaoke_effects_subtitle),
                        trailing = {
                            Switch(
                                checked = lyricsKaraokeEffects,
                                onCheckedChange = AppSettings::setLyricsKaraokeEffects,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setLyricsKaraokeEffects(!lyricsKaraokeEffects) },
                    )
                }
                val lyricsIntensityTitle = stringResource(R.string.lyrics_highlight_intensity)
                row(lyricsIntensityTitle, "lyrics", "highlight", "intensity", "glow") {
                    SliderRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = lyricsIntensityTitle,
                        subtitle = stringResource(R.string.lyrics_highlight_intensity_subtitle),
                        value = "${(lyricsHighlightIntensity * 100).roundToInt()}%",
                        sliderValue = lyricsHighlightIntensity,
                        onSliderValue = AppSettings::setLyricsHighlightIntensity,
                        valueRange = AppSettings.MIN_LYRICS_HIGHLIGHT_INTENSITY..
                            AppSettings.MAX_LYRICS_HIGHLIGHT_INTENSITY,
                        steps = 11,
                    )
                }
                val lyricsBackgroundTitle = stringResource(R.string.lyrics_background)
                row(lyricsBackgroundTitle, "lyrics", "background", "artwork", "backdrop") {
                    SettingsRow(
                        icon = Icons.Rounded.BlurOn,
                        title = lyricsBackgroundTitle,
                        subtitle = stringResource(
                            when (lyricsBackground) {
                                LyricsBackground.ARTWORK -> R.string.lyrics_background_artwork_subtitle
                                LyricsBackground.DIMMED -> R.string.lyrics_background_dimmed_subtitle
                                LyricsBackground.SOLID -> R.string.lyrics_background_solid_subtitle
                            },
                        ),
                        trailing = {
                            Text(
                                text = stringResource(
                                    when (lyricsBackground) {
                                        LyricsBackground.ARTWORK -> R.string.lyrics_background_artwork
                                        LyricsBackground.DIMMED -> R.string.lyrics_background_dimmed
                                        LyricsBackground.SOLID -> R.string.lyrics_background_solid
                                    },
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {
                            AppSettings.setLyricsBackground(
                                when (lyricsBackground) {
                                    LyricsBackground.ARTWORK -> LyricsBackground.DIMMED
                                    LyricsBackground.DIMMED -> LyricsBackground.SOLID
                                    LyricsBackground.SOLID -> LyricsBackground.ARTWORK
                                },
                            )
                        },
                    )
                }
                val lyricsReducedMotionTitle = stringResource(R.string.lyrics_reduced_motion)
                row(lyricsReducedMotionTitle, "lyrics", "reduced", "motion", "animation") {
                    SettingsRow(
                        icon = Icons.Rounded.MotionPhotosOff,
                        title = lyricsReducedMotionTitle,
                        subtitle = stringResource(R.string.lyrics_reduced_motion_subtitle),
                        trailing = {
                            Switch(
                                checked = lyricsReducedMotion,
                                onCheckedChange = AppSettings::setLyricsReducedMotion,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setLyricsReducedMotion(!lyricsReducedMotion) },
                    )
                }
                val prefetchLyricsTitle = stringResource(R.string.prefetch_lyrics)
                row(prefetchLyricsTitle, "lyrics", "prefetch", "ahead", "ready") {
                    SettingsRow(
                        icon = Icons.Rounded.FileDownload,
                        title = prefetchLyricsTitle,
                        subtitle = stringResource(R.string.prefetch_lyrics_subtitle),
                        trailing = {
                            Switch(
                                checked = lyricsPrefetch,
                                onCheckedChange = AppSettings::setLyricsPrefetch,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setLyricsPrefetch(!lyricsPrefetch) },
                    )
                }
                val lockscreenLyricsTitle = stringResource(R.string.lockscreen_lyrics)
                row(lockscreenLyricsTitle, "lyrics", "lock screen", "notification") {
                    SettingsRow(
                        icon = Icons.Rounded.Lock,
                        title = lockscreenLyricsTitle,
                        subtitle = stringResource(R.string.lockscreen_lyrics_subtitle),
                        trailing = {
                            Switch(
                                checked = lockscreenLyrics,
                                onCheckedChange = AppSettings::setLockscreenLyrics,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setLockscreenLyrics(!lockscreenLyrics) },
                    )
                }
                val translationLanguageTitle = stringResource(R.string.translation_language)
                row(translationLanguageTitle, "lyrics", "translate") {
                    SettingsRow(
                        icon = Icons.Rounded.Translate,
                        title = translationLanguageTitle,
                        subtitle = if (translationLanguage.isBlank()) {
                            stringResource(R.string.translation_language_subtitle)
                        } else {
                            translationLanguageName(
                                translationLanguage,
                                AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault(),
                            )
                        },
                        trailing = { Chevron() },
                        onClick = onTranslationLanguage,
                    )
                }
                val translationOverlayTitle = stringResource(R.string.lyrics_translation_overlay)
                row(translationOverlayTitle, "lyrics", "translate", "subtitle", "translation") {
                    SettingsRow(
                        icon = Icons.Rounded.Language,
                        title = translationOverlayTitle,
                        subtitle = stringResource(R.string.lyrics_translation_overlay_subtitle),
                        trailing = {
                            Switch(
                                checked = lyricsTranslationOverlay,
                                onCheckedChange = AppSettings::setLyricsTranslationOverlay,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setLyricsTranslationOverlay(!lyricsTranslationOverlay) },
                    )
                }
                // AI word sync itself has no switch: it is always on
                // (the build-time key is its only gate). What stays here
                // is its Wi-Fi-only companion, which still applies to
                // background measurement.
                val aiWifiOnlyTitle = stringResource(R.string.ai_wifi_only)
                row(aiWifiOnlyTitle, "lyrics", "ai", "wifi", "wi-fi") {
                    SettingsRow(
                        icon = Icons.Rounded.Wifi,
                        title = aiWifiOnlyTitle,
                        subtitle = stringResource(R.string.ai_wifi_only_summary),
                        trailing = {
                            Switch(
                                checked = aiWifiOnly,
                                onCheckedChange = AppSettings::setAiWifiOnly,
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                    checkedBorderColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        },
                        onClick = { AppSettings.setAiWifiOnly(!aiWifiOnly) },
                    )
                }
            }
        }

        if (settingsCategoryVisible("appearance")) SearchableSettingsGroup(search) {
            // Home sections that learn: the feed order follows what gets
            // played, unless a manual order is dragged in below.
            val homeLearnTitle = stringResource(R.string.ux_home_learn_title)
            row(homeLearnTitle, "home", "learn", "order", "sections") {
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = homeLearnTitle,
                    subtitle = stringResource(R.string.ux_home_learn_subtitle),
                    trailing = {
                        Switch(
                            checked = homeSectionLearningEnabled,
                            onCheckedChange = AppSettings::setHomeSectionLearningEnabled,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setHomeSectionLearningEnabled(!homeSectionLearningEnabled) },
                )
            }
            val homeReorderTitle = stringResource(R.string.ux_home_reorder_title)
            row(homeReorderTitle, "home", "reorder", "drag", "sections", "order") {
                SettingsRow(
                    icon = Icons.Rounded.DragHandle,
                    title = homeReorderTitle,
                    subtitle = stringResource(R.string.ux_home_reorder_subtitle),
                    trailing = { Chevron() },
                    onClick = { showSectionReorder = true },
                )
            }
        }

        if (settingsCategoryVisible("playback")) SearchableSettingsGroup(search, header = stringResource(R.string.performance), headerIcon = Icons.Rounded.Bolt) {
            val highPerformanceModeTitle = stringResource(R.string.high_performance_mode)
            row(highPerformanceModeTitle, "frame rate", "refresh rate", "hz", "battery", "smooth") {
                SettingsRow(
                    icon = SonariqIcons.Performance,
                    title = highPerformanceModeTitle,
                    subtitle = if (highPerformanceMode) {
                        stringResource(R.string.high_performance_active, selectedPerformanceRefreshRate)
                    } else {
                        stringResource(R.string.high_performance_subtitle)
                    },
                    trailing = {
                        Switch(
                            checked = highPerformanceMode,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    showPerformanceWarning = true
                                } else {
                                    AppSettings.setHighPerformanceMode(false)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = {
                        if (highPerformanceMode) {
                            AppSettings.setHighPerformanceMode(false)
                        } else {
                            showPerformanceWarning = true
                        }
                    },
                )
            }
            if (highPerformanceMode) {
                val refreshRateTitle = stringResource(R.string.refresh_rate)
                row(refreshRateTitle, "hz", "frame rate") {
                    SettingsRow(
                        icon = SonariqIcons.FrameRate,
                        title = refreshRateTitle,
                    )
                    SegmentedControl(
                        options = supportedRefreshRates.map { "$it Hz" },
                        selectedIndex = supportedRefreshRates.indexOf(selectedPerformanceRefreshRate),
                        onSelect = { index ->
                            AppSettings.setPerformanceRefreshRate(supportedRefreshRates[index])
                        },
                        modifier = Modifier.padding(
                            start = ROW_INSET,
                            end = ROW_INSET,
                            bottom = 14.dp,
                        ),
                    )
                }
            }
        }

        if (settingsCategoryVisible("library")) SearchableSettingsGroup(search, header = stringResource(R.string.local_music), headerIcon = Icons.Rounded.Folder) {
            val localMusicFolderTitle = stringResource(R.string.local_music_folder)
            row(localMusicFolderTitle, "folder", "offline", "files") {
                SettingsRow(
                    icon = Icons.Rounded.Folder,
                    title = localMusicFolderTitle,
                    subtitle = LocalMediaRepository.selectedFolderLabel(localMusicFolderUri)
                        ?: stringResource(R.string.all_audio_folders),
                    onClick = { localMusicFolderPicker.launch(null) },
                )
            }
            if (localMusicFolderUri.isNotBlank()) {
                val useAllAudioFoldersTitle = stringResource(R.string.use_all_audio_folders)
                row(useAllAudioFoldersTitle, "folder") {
                    SettingsRow(
                        icon = Icons.Rounded.LibraryMusic,
                        title = useAllAudioFoldersTitle,
                        subtitle = stringResource(R.string.use_all_audio_folders_subtitle),
                        onClick = { AppSettings.setLocalMusicFolderUri("") },
                    )
                }
            }
            val filterNonMusicAudioTitle = stringResource(R.string.filter_non_music_audio)
            row(filterNonMusicAudioTitle, "podcast", "recording") {
                SettingsRow(
                    icon = Icons.Rounded.FilterAlt,
                    title = filterNonMusicAudioTitle,
                    subtitle = stringResource(R.string.filter_non_music_audio_subtitle),
                    trailing = {
                        Switch(
                            checked = filterNonMusicAudio,
                            onCheckedChange = AppSettings::setFilterNonMusicAudio,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setFilterNonMusicAudio(!filterNonMusicAudio) },
                )
            }
        }

        val cacheUnlimited = cacheLimitBytes == AppSettings.UNLIMITED_CACHE_LIMIT_BYTES
        // The slider's last stop, one step past the largest fixed size, is
        // "Unlimited" — see [AppSettings.setAudioCacheLimitBytes].
        val cacheLimitMb = if (cacheUnlimited) CACHE_UNLIMITED_STOP_MB else (cacheLimitBytes / (1024 * 1024)).toInt()
        val unlimitedLabel = stringResource(R.string.song_cache_unlimited)
        val cacheLimitLabel = if (cacheUnlimited) unlimitedLabel else formatCacheSize(cacheLimitMb)
        if (settingsCategoryVisible("library")) SearchableSettingsGroup(search, header = stringResource(R.string.storage), headerIcon = Icons.Rounded.Storage) {
            val showCacheFolderTitle = stringResource(R.string.show_cache_folder)
            row(showCacheFolderTitle, "cache", "cached songs", "library", "folder") {
                SettingsRow(
                    icon = Icons.Rounded.Cached,
                    title = showCacheFolderTitle,
                    subtitle = stringResource(R.string.show_cache_folder_subtitle),
                    trailing = {
                        Switch(
                            checked = showCacheFolder,
                            onCheckedChange = AppSettings::setShowCacheFolder,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setShowCacheFolder(!showCacheFolder) },
                )
            }
            val songCacheLimitTitle = stringResource(R.string.song_cache_limit)
            row(songCacheLimitTitle, "cache", "space", "unlimited") {
                SliderRow(
                    icon = Icons.Rounded.Storage,
                    title = songCacheLimitTitle,
                    subtitle = when {
                        cacheUnlimited -> stringResource(R.string.song_cache_unlimited_subtitle)
                        cacheLimitMb > CACHE_WARNING_MB ->
                            stringResource(R.string.song_cache_large_subtitle, cacheLimitLabel)
                        else -> stringResource(R.string.song_cache_limit_subtitle)
                    },
                    value = cacheLimitLabel,
                    sliderValue = cacheLimitMb.toFloat(),
                    onSliderValue = {
                        AppSettings.setAudioCacheLimitBytes(it.roundToInt().toLong() * 1024 * 1024)
                    },
                    valueRange = (AppSettings.DEFAULT_CACHE_LIMIT_BYTES / (1024 * 1024)).toFloat()..
                        CACHE_UNLIMITED_STOP_MB.toFloat(),
                    steps = 19,
                )
            }
            val clearSongCacheTitle = stringResource(R.string.clear_song_cache)
            row(clearSongCacheTitle, "cache", "free space") {
                SettingsRow(
                    icon = Icons.Rounded.DeleteSweep,
                    title = clearSongCacheTitle,
                    subtitle = stringResource(R.string.clear_song_cache_subtitle),
                    onClick = { confirmClearSongCache = true },
                )
            }
            val clearImageCacheTitle = stringResource(R.string.clear_image_cache)
            row(clearImageCacheTitle, "cache", "artwork", "free space") {
                SettingsRow(
                    icon = Icons.Rounded.DeleteSweep,
                    title = clearImageCacheTitle,
                    subtitle = stringResource(R.string.clear_image_cache_subtitle),
                    onClick = {
                        val loader = SingletonImageLoader.get(context)
                        loader.memoryCache?.clear()
                        loader.diskCache?.clear()
                        Toast.makeText(context, context.getString(R.string.image_cache_cleared), Toast.LENGTH_SHORT).show()
                    },
                )
            }
            // Measured numbers and the cache-clear flow live on their own
            // screen; this row is the door in.
            val storageManagerTitle = stringResource(R.string.library_storage_title)
            row(storageManagerTitle, "storage", "space", "disk", "cache", "clear") {
                SettingsRow(
                    icon = Icons.Rounded.Storage,
                    title = storageManagerTitle,
                    trailing = { Chevron() },
                    onClick = { showStorageManager = true },
                )
            }
        }

        if (settingsCategoryVisible("data")) SearchableSettingsGroup(search, header = stringResource(R.string.your_data), headerIcon = Icons.Rounded.Shield) {
            val replayTitle = stringResource(R.string.replay)
            row(replayTitle, "stats", "history", "wrapped") {
                SettingsRow(
                    icon = Icons.Rounded.BarChart,
                    title = replayTitle,
                    subtitle = stringResource(R.string.replay_subtitle),
                    onClick = onOpenReplay,
                )
            }
            val workOutGenresTitle = stringResource(R.string.work_out_genres)
            row(workOutGenresTitle, "genre", "replay") {
                SettingsRow(
                    icon = Icons.Rounded.LocalOffer,
                    title = workOutGenresTitle,
                    subtitle = if (replayGenres) {
                        stringResource(R.string.replay_genres_enabled_subtitle)
                    } else {
                        stringResource(R.string.replay_genres_disabled_subtitle)
                    },
                    trailing = {
                        Switch(
                            checked = replayGenres,
                            onCheckedChange = AppSettings::setReplayGenres,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setReplayGenres(!replayGenres) },
                )
            }
            val exportDataTitle = stringResource(R.string.export_data)
            row(exportDataTitle, "backup") {
                SettingsRow(
                    icon = Icons.Rounded.FileUpload,
                    title = exportDataTitle,
                    subtitle = exportStatus ?: stringResource(R.string.export_data_subtitle),
                    onClick = { exportPicker.launch(Backup.suggestedName()) },
                )
            }
            val importDataTitle = stringResource(R.string.import_data)
            row(importDataTitle, "backup", "restore") {
                SettingsRow(
                    icon = Icons.Rounded.FileDownload,
                    title = importDataTitle,
                    subtitle = importStatus ?: stringResource(R.string.import_data_subtitle),
                    onClick = { confirmImport = true },
                )
            }
            // Next to the backup rows: this is the same data the export
            // carries, and wiping it is the destructive twin of importing.
            val clearHistoryTitle = stringResource(R.string.clear_listening_history)
            row(clearHistoryTitle, "clear", "delete", "wipe", "reset", "stats", "replay") {
                SettingsRow(
                    icon = Icons.Rounded.DeleteForever,
                    title = clearHistoryTitle,
                    subtitle = stringResource(R.string.clear_listening_history_subtitle),
                    onClick = { confirmClearHistory = true },
                )
            }
            // Next to the export/import rows: the one-file backup covers the
            // same data the export carries, and cleanup scans that library.
            val libraryBackupTitle = stringResource(R.string.library_backup_title)
            row(libraryBackupTitle, "backup", "restore", "export", "import") {
                SettingsRow(
                    icon = Icons.Rounded.CloudUpload,
                    title = libraryBackupTitle,
                    trailing = { Chevron() },
                    onClick = { showLibraryBackup = true },
                )
            }
            val libraryCleanupTitle = stringResource(R.string.library_cleanup_title)
            row(libraryCleanupTitle, "cleanup", "duplicates", "metadata", "tidy") {
                SettingsRow(
                    icon = Icons.Rounded.CleaningServices,
                    title = libraryCleanupTitle,
                    trailing = { Chevron() },
                    onClick = { showLibraryCleanup = true },
                )
            }
            // The owner panel: before its one-time claim this row is the
            // setup entry; after it, the same row opens the panel for the
            // device owner. Sonariq has no account server, so the panel
            // administers this installation only — see AdminScreen.
            val adminOwnerLabel = remember(showAdmin) {
                com.music.sonariq.data.admin.AdminStore.owner(context)?.label
            }
            row("Sonariq Admin", "admin", "owner", "control") {
                SettingsRow(
                    icon = Icons.Rounded.AdminPanelSettings,
                    title = "Sonariq Admin",
                    subtitle = if (adminOwnerLabel != null) {
                        "Owner panel • $adminOwnerLabel"
                    } else {
                        "Owner setup — claim this device's admin panel"
                    },
                    trailing = { Chevron() },
                    onClick = { showAdmin = true },
                )
            }
        }

        // No footer: it only restated the stop-on-close row's own subtitle,
        // which sits four rows above it and says the same thing in fewer words.
        if (settingsCategoryVisible("app")) SearchableSettingsGroup(search, header = stringResource(R.string.app_updates), headerIcon = Icons.Rounded.SystemUpdate) {
            val autoUpdateCheck by AppSettings.autoUpdateCheck.collectAsStateWithLifecycle()
            val updateScope = rememberCoroutineScope()
            var updateChecking by remember { mutableStateOf(false) }
            var updateCheckResult by remember { mutableStateOf<String?>(null) }
            val autoUpdateTitle = stringResource(R.string.automatic_update_check)
            row(autoUpdateTitle, "update", "upgrade", "version", "automatic") {
                SettingsRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = autoUpdateTitle,
                    subtitle = stringResource(R.string.automatic_update_check_subtitle),
                    trailing = {
                        Switch(
                            checked = autoUpdateCheck,
                            onCheckedChange = AppSettings::setAutoUpdateCheck,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setAutoUpdateCheck(!autoUpdateCheck) },
                )
            }
            val checkUpdatesTitle = stringResource(R.string.check_for_updates)
            row(checkUpdatesTitle, "update", "check", "version", "new") {
                SettingsRow(
                    icon = Icons.Rounded.Refresh,
                    title = checkUpdatesTitle,
                    subtitle = updateCheckResult
                        ?: stringResource(R.string.check_for_updates_subtitle),
                    trailing = {
                        if (updateChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Chevron()
                        }
                    },
                    onClick = {
                        if (updateChecking) return@SettingsRow
                        updateChecking = true
                        updateCheckResult = null
                        updateScope.launch {
                            AppUpdateChecker.check()
                            updateChecking = false
                            updateCheckResult = if (AppUpdateChecker.available.value != null) {
                                AppUpdateChecker.available.value?.version?.let { v ->
                                    context.getString(R.string.update_available, v)
                                }
                            } else {
                                context.getString(R.string.update_up_to_date)
                            }
                        }
                    },
                )
            }
            val currentVersionTitle = stringResource(R.string.current_version)
            row(currentVersionTitle, "version", "about") {
                SettingsRow(
                    icon = Icons.Rounded.Info,
                    title = currentVersionTitle,
                    subtitle = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    trailing = { },
                    onClick = { },
                )
            }
            row(stringResource(R.string.device), "device", "about") {
                SettingsRow(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.device),
                    subtitle = "${DeviceInfo.displayName} • Android ${DeviceInfo.androidVersion}",
                    trailing = { },
                    onClick = { },
                )
            }
        }

        if (settingsCategoryVisible("app")) SearchableSettingsGroup(search, header = stringResource(R.string.miscellaneous), headerIcon = Icons.Rounded.MoreHoriz) {
            val playNextOnSwipeTitle = stringResource(R.string.play_next_on_swipe)
            row(playNextOnSwipeTitle, "swipe", "queue") {
                SettingsRow(
                    icon = Icons.Rounded.PlaylistPlay,
                    title = playNextOnSwipeTitle,
                    subtitle = if (swipeToPlayNext) {
                        stringResource(R.string.swipe_plays_next)
                    } else {
                        stringResource(R.string.swipe_adds_to_queue)
                    },
                    trailing = {
                        Switch(
                            checked = swipeToPlayNext,
                            onCheckedChange = AppSettings::setSwipeToPlayNext,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setSwipeToPlayNext(!swipeToPlayNext) },
                )
            }
            val dontRepeatSongsTitle = stringResource(R.string.dont_repeat_songs)
            row(dontRepeatSongsTitle, "radio", "suggestions") {
                SettingsRow(
                    icon = Icons.Rounded.History,
                    title = dontRepeatSongsTitle,
                    subtitle = stringResource(R.string.dont_repeat_songs_subtitle),
                    trailing = {
                        Switch(
                            checked = dontRepeatSuggestions,
                            onCheckedChange = AppSettings::setDontRepeatSuggestions,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setDontRepeatSuggestions(!dontRepeatSuggestions) },
                )
            }
            val stopMusicOnCloseTitle = stringResource(R.string.stop_music_on_close)
            row(stopMusicOnCloseTitle, "notification", "background") {
                SettingsRow(
                    icon = Icons.Rounded.MusicOff,
                    title = stopMusicOnCloseTitle,
                    subtitle = stringResource(R.string.stop_music_on_close_subtitle),
                    trailing = {
                        Switch(
                            checked = stopOnTaskRemoved,
                            onCheckedChange = AppSettings::setStopOnTaskRemoved,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setStopOnTaskRemoved(!stopOnTaskRemoved) },
                )
            }
            val hideVolumeBarTitle = stringResource(R.string.hide_volume_bar)
            row(hideVolumeBarTitle, "volume", "player") {
                SettingsRow(
                    icon = Icons.Rounded.VolumeOff,
                    title = hideVolumeBarTitle,
                    subtitle = stringResource(R.string.hide_volume_bar_subtitle),
                    trailing = {
                        Switch(
                            checked = hideVolumeBar,
                            onCheckedChange = AppSettings::setHideVolumeBar,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setHideVolumeBar(!hideVolumeBar) },
                )
            }
            val hideSongStatusTitle = stringResource(R.string.hide_song_status)
            row(hideSongStatusTitle, "player", "playing from", "played by") {
                SettingsRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = hideSongStatusTitle,
                    subtitle = stringResource(R.string.hide_song_status_subtitle),
                    trailing = {
                        Switch(
                            checked = hideSongStatus,
                            onCheckedChange = AppSettings::setHideSongStatus,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setHideSongStatus(!hideSongStatus) },
                )
            }
        }

        if (settingsCategoryVisible("app")) SearchableSettingsGroup(search, header = stringResource(R.string.language), headerIcon = Icons.Rounded.Language) {
            val appLanguageTitle = stringResource(R.string.app_language)
            row(appLanguageTitle, "locale", "translate") {
                val selectedLanguage = AppCompatDelegate.getApplicationLocales().get(0)?.language
                    ?: Locale.getDefault().language
                SettingsRow(
                    icon = Icons.Rounded.Language,
                    title = appLanguageTitle,
                    subtitle = stringResource(languageDisplayNameRes(selectedLanguage)),
                    onClick = onAppLanguage,
                )
            }
        }

        if (settingsCategoryVisible("app")) SearchableSettingsGroup(search, header = stringResource(R.string.advanced_options), headerIcon = Icons.Rounded.Build) {
            val smartAlignmentTitle = stringResource(R.string.smart_version_alignment)
            row(smartAlignmentTitle, "alignment", "sync", "waveform", "video", "audio", "skit", "intro") {
                SettingsRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = smartAlignmentTitle,
                    subtitle = stringResource(R.string.smart_version_alignment_subtitle),
                    trailing = {
                        Switch(
                            checked = smartVersionAlignment,
                            onCheckedChange = AppSettings::setSmartVersionAlignment,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setSmartVersionAlignment(!smartVersionAlignment) },
                )
            }
            val showNerdStatsTitle = stringResource(R.string.show_nerd_stats)
            row(showNerdStatsTitle, "debug", "bitrate", "codec") {
                SettingsRow(
                    icon = Icons.Rounded.BarChart,
                    title = showNerdStatsTitle,
                    subtitle = stringResource(R.string.show_nerd_stats_subtitle),
                    trailing = {
                        Switch(
                            checked = nerdStats,
                            onCheckedChange = AppSettings::setShowNerdStats,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setShowNerdStats(!nerdStats) },
                )
            }
            val castTvLyricsTitle = stringResource(R.string.cast_tv_lyrics)
            row(castTvLyricsTitle, "cast", "tv", "television", "lyrics", "karaoke", "chromecast") {
                SettingsRow(
                    icon = Icons.Rounded.Cast,
                    title = castTvLyricsTitle,
                    subtitle = stringResource(R.string.cast_tv_lyrics_subtitle),
                    trailing = {
                        Switch(
                            checked = castTvLyricsEnabled,
                            onCheckedChange = AppSettings::setCastTvLyricsEnabled,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setCastTvLyricsEnabled(!castTvLyricsEnabled) },
                )
            }
            val castAppIdTitle = stringResource(R.string.cast_receiver_app_id)
            row(castAppIdTitle, "cast", "tv", "receiver", "app id", "chromecast", "console") {
                SettingsRow(
                    icon = Icons.Rounded.Tv,
                    title = castAppIdTitle,
                    subtitle = if (castReceiverAppId.isBlank()) {
                        stringResource(R.string.cast_receiver_app_id_subtitle_empty)
                    } else {
                        castReceiverAppId
                    },
                    trailing = {},
                    onClick = { showCastAppIdDialog = true },
                )
            }
            val tvAmbient2Title = stringResource(R.string.ux_tv_ambient2_title)
            row(tvAmbient2Title, "tv", "ambient", "screensaver", "clock", "lyrics") {
                SettingsRow(
                    icon = Icons.Rounded.Tv,
                    title = tvAmbient2Title,
                    subtitle = stringResource(R.string.ux_tv_ambient2_subtitle),
                    trailing = {
                        Switch(
                            checked = tvAmbient2Enabled,
                            onCheckedChange = AppSettings::setTvAmbient2Enabled,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                checkedBorderColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    },
                    onClick = { AppSettings.setTvAmbient2Enabled(!tvAmbient2Enabled) },
                )
            }
        }

        // Read after every group above has had its turn at the query, which is
        // what makes this an accurate "nothing here" rather than a guess.
        // Only while searching: on the category index no group is composed,
        // so no row has answered the (empty) query either.
        if (search.isActive && !search.anyMatch) {
            MessageState(stringResource(R.string.settings_search_empty, searchQuery))
        }

        // The version line is the page's colophon, not a setting: it belongs to
        // the whole list, so it goes when the list is narrowed to a few rows.
        if (searchQuery.isBlank()) {
            Text(
                text = buildAnnotatedString {
                    append("sonariq $version  ")
                    val linkStyles = TextLinkStyles(
                        style = SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                        ),
                    )
                    // The credits point to the Sonariq GitHub.
                    withLink(LinkAnnotation.Url("https://github.com/sonariq-source/Sonariq", linkStyles)) {
                        append("sonariq-source")
                    }
                    append("  ")
                    withLink(LinkAnnotation.Url("https://github.com/sonariq-source", linkStyles)) {
                        append("GitHub")
                    }
                    append("\nGPL-3.0")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 8.dp),
            )
        }
    }

    picking?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { picking = null },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            QualitySheet(
                target = target,
                selected = when (target) {
                    QualityTarget.WIFI -> wifiQuality
                    QualityTarget.CELLULAR -> cellularQuality
                },
                // Writes the one ceiling that was being edited and nothing
                // else. There used to be a `SourceRegistry.applyQualityPreset`
                // call here that flipped the module and JioSaavn switches to
                // match — which meant budgeting *mobile data* switched those
                // sources off while sitting on Wi-Fi, and coming back to Wi-Fi
                // never switched them on again. Which sources a rung consults
                // is now read per stream off the connection in force; see
                // [AudioQuality.permits].
                onSelect = { quality ->
                    when (target) {
                        QualityTarget.WIFI -> AppSettings.setAudioQualityWifi(quality)
                        QualityTarget.CELLULAR -> AppSettings.setAudioQualityCellular(quality)
                    }
                    picking = null
                },
            )
        }
    }

    if (pickingDownloadQuality) {
        ModalBottomSheet(
            onDismissRequest = { pickingDownloadQuality = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            DownloadQualitySheet(
                selected = downloadQuality,
                onSelect = { quality ->
                    AppSettings.setDownloadQuality(quality)
                    pickingDownloadQuality = false
                },
            )
        }
    }

    if (pickingAutomixPerformance) {
        ModalBottomSheet(
            onDismissRequest = { pickingAutomixPerformance = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            AutomixPerformanceSheet(
                selected = automixPerformance,
                onSelect = { mode ->
                    AppSettings.setAutomixPerformanceMode(mode)
                    pickingAutomixPerformance = false
                },
            )
        }
    }

    // Everything in the Cached songs folder goes with it, so say so first.
    if (confirmClearSongCache) {
        AlertDialog(
            onDismissRequest = { confirmClearSongCache = false },
            title = { Text(stringResource(R.string.clear_song_cache_title)) },
            text = { Text(stringResource(R.string.clear_song_cache_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearSongCache = false
                    AudioCache.clear {
                        Toast.makeText(context, context.getString(R.string.song_cache_cleared), Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearSongCache = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    // Asked before the picker opens rather than after a file is chosen: the
    // thing being confirmed is that this device's own history is about to be
    // thrown away, and that is true whichever file gets picked.
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text(stringResource(R.string.import_backup_title)) },
            text = {
                Text(stringResource(R.string.import_backup_warning))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    importPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                }) {
                    Text(stringResource(R.string.choose_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    // The destructive twin of the backup rows above: the aggregates are the
    // only copy, so this asks first and says what survives.
    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text(stringResource(R.string.clear_listening_history_title)) },
            text = { Text(stringResource(R.string.clear_listening_history_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    ListeningStats.clear()
                    Toast.makeText(
                        context,
                        context.getString(R.string.listening_history_cleared),
                        Toast.LENGTH_SHORT,
                    ).show()
                }) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showPerformanceWarning) {
        AlertDialog(
            onDismissRequest = { showPerformanceWarning = false },
            title = { Text(stringResource(R.string.high_performance_before_enabling)) },
            text = { Text(stringResource(R.string.high_performance_battery_warning)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPerformanceWarning = false
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        val settingsIntent = intent.takeIf {
                            it.resolveActivity(context.packageManager) != null
                        } ?: Intent(Settings.ACTION_SETTINGS)
                        batterySettingsLauncher.launch(settingsIntent)
                    },
                ) {
                    Text(stringResource(R.string.open_battery_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPerformanceWarning = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showPerformanceConfirmation) {
        AlertDialog(
            onDismissRequest = { showPerformanceConfirmation = false },
            title = { Text(stringResource(R.string.enable_high_performance_title)) },
            text = { Text(stringResource(R.string.enable_high_performance_confirmation)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPerformanceConfirmation = false
                        AppSettings.setHighPerformanceMode(true)
                    },
                ) {
                    Text(stringResource(R.string.enable))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPerformanceConfirmation = false }) {
                    Text(stringResource(R.string.not_yet))
                }
            },
        )
    }

    if (showListenBrainzTokenDialog) {
        var tokenInput by remember { mutableStateOf(listenBrainzToken) }
        AlertDialog(
            onDismissRequest = { showListenBrainzTokenDialog = false },
            title = { Text(stringResource(R.string.listenbrainz_token)) },
            text = {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(stringResource(R.string.api_token)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    AppSettings.setListenBrainzToken(tokenInput.trim())
                    showListenBrainzTokenDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showListenBrainzTokenDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showCastAppIdDialog) {
        var appIdInput by remember { mutableStateOf(castReceiverAppId) }
        AlertDialog(
            onDismissRequest = { showCastAppIdDialog = false },
            title = { Text(stringResource(R.string.cast_receiver_app_id)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.cast_receiver_app_id_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    OutlinedTextField(
                        value = appIdInput,
                        onValueChange = { appIdInput = it },
                        label = { Text(stringResource(R.string.cast_receiver_app_id_label)) },
                        placeholder = { Text("ABCD-1234") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AppSettings.setCastReceiverAppId(appIdInput.trim())
                    showCastAppIdDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCastAppIdDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    // The Ticketmaster consumer key concert alerts look shows up with. Free
    // from developer.ticketmaster.com — the dialog says so, because a key
    // field with no explanation is a dead end.
    if (showTicketmasterKeyDialog) {
        var keyInput by remember { mutableStateOf(ticketmasterApiKey) }
        AlertDialog(
            onDismissRequest = { showTicketmasterKeyDialog = false },
            title = { Text(stringResource(R.string.ticketmaster_api_key)) },
            text = {
                Column {
                    Text(stringResource(R.string.ticketmaster_api_key_hint))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text(stringResource(R.string.api_key)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    AppSettings.setTicketmasterApiKey(keyInput.trim())
                    showTicketmasterKeyDialog = false
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTicketmasterKeyDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    if (showLastfmLoginDialog) {
        var usernameInput by remember { mutableStateOf("") }
        var passwordInput by remember { mutableStateOf("") }
        var lastfmError by remember { mutableStateOf<String?>(null) }
        var lastfmLoading by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!lastfmLoading) showLastfmLoginDialog = false },
            title = { Text(stringResource(R.string.lastfm_login)) },
            text = {
                Column {
                    if (lastfmError != null) {
                        Text(
                            text = lastfmError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it },
                        label = { Text(stringResource(R.string.username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        lastfmLoading = true
                        lastfmError = null
                        scrobbleScope.launch {
                            try {
                                // Use the credentials supplied for this build.
                                LastFM.initialize(
                                    apiKey = AppSettings.lastfmApiKey.value,
                                    secret = AppSettings.lastfmSecret.value,
                                )
                                LastFM.getMobileSession(usernameInput.trim(), passwordInput)
                                    .onSuccess { auth ->
                                        AppSettings.setLastfmSessionKey(auth.session.key)
                                        AppSettings.setLastfmUsername(auth.session.name)
                                        AppSettings.setLastfmEnabled(true)
                                        showLastfmLoginDialog = false
                                    }
                                    .onFailure { e ->
                                        lastfmError = e.message ?: context.getString(R.string.login_failed)
                                    }
                            } catch (e: Exception) {
                                lastfmError = e.message ?: context.getString(R.string.login_failed)
                            } finally {
                                lastfmLoading = false
                            }
                        }
                    },
                    enabled = !lastfmLoading && usernameInput.isNotBlank() && passwordInput.isNotBlank(),
                ) {
                    Text(stringResource(if (lastfmLoading) R.string.signing_in else R.string.sign_in))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLastfmLoginDialog = false }, enabled = !lastfmLoading) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    // Full-screen sub-screens for the rows above, drawn over the settings
    // list. Each screen's onBack drops its own flag; nothing here touches
    // MainActivity navigation.
    if (showSoundAndData) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AudioExtrasScreen(onBack = { showSoundAndData = false })
        }
    }
    if (showStorageManager) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            StorageManagerScreen(onBack = { showStorageManager = false })
        }
    }
    if (showLibraryBackup) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LibraryBackupScreen(onBack = { showLibraryBackup = false })
        }
    }
    if (showAdmin) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AdminScreen(onBack = { showAdmin = false })
        }
    }
    if (showAiFix) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AiFixScreen(onBack = { showAiFix = false })
        }
    }
    if (showAppLog) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            AppLogScreen(onBack = { showAppLog = false })
        }
    }
    if (showLibraryCleanup) {
        // The songs this screen can honestly scan: the local playlists. The
        // destructive actions stay unwired — removing a duplicate or rewriting
        // a tag belongs to the store that owns that song, not to settings.
        val cleanupSongs = localPlaylists.flatMap { it.songs }.distinctBy { it.videoId }
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LibraryCleanupScreen(
                songs = cleanupSongs,
                onSongClick = {},
                onRemoveDuplicates = {
                    // TODO: wire per song origin — downloads via
                    // Downloads.delete, local playlists via a playlist
                    // rewrite, device tracks via the media store. Deleting
                    // from stores settings does not own would be the wrong
                    // layer doing it.
                },
                onApplyFix = {
                    // TODO: wire once a metadata-write path exists for the
                    // song's origin. The screen only suggests; applying is
                    // the owning store's job.
                },
                onBack = { showLibraryCleanup = false },
            )
        }
    }
    // Guarded on the feed being loaded: an empty shelf list would open a
    // sheet with nothing to drag.
    if (showSectionReorder && homeShelves.isNotEmpty()) {
        SectionReorderSheet(
            shelves = homeShelves,
            onDismiss = { showSectionReorder = false },
        )
    }

}

/** "3 months of listening" — the unit a backup is actually measured in. */
private fun Context.countOfMonths(months: Int): String = if (months == 0) {
    getString(R.string.no_listening_history)
} else {
    resources.getQuantityString(R.plurals.listening_month_count, months, months)
}

/** Which ceiling the open picker is editing. */
private enum class QualityTarget(val icon: ImageVector) {
    WIFI(Icons.Rounded.Wifi),
    CELLULAR(Icons.Rounded.SignalCellularAlt),
}

@Composable
private fun QualityTarget.localizedTitle(): String = stringResource(
    if (this == QualityTarget.WIFI) R.string.wifi else R.string.mobile_data,
)

@Composable
private fun AudioQuality.localizedLabel(): String = stringResource(
    when (this) {
        AudioQuality.LOW -> R.string.low
        AudioQuality.MEDIUM -> R.string.medium
        AudioQuality.HIGH -> R.string.high
        AudioQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
private fun DownloadQuality.localizedLabel(): String = stringResource(
    when (this) {
        DownloadQuality.STANDARD -> R.string.standard
        DownloadQuality.HIGH -> R.string.high
        DownloadQuality.LOSSLESS -> R.string.lossless
    },
)

@Composable
private fun ThemeMode.localizedLabel(): String = stringResource(
    when (this) {
        ThemeMode.SYSTEM -> R.string.system
        ThemeMode.LIGHT -> R.string.light
        ThemeMode.DARK -> R.string.dark
    },
)

@Composable
private fun VisualizerStyle.localizedLabel(): String = stringResource(
    when (this) {
        VisualizerStyle.OFF -> R.string.visualizer_style_off
        VisualizerStyle.SPECTRUM -> R.string.visualizer_style_spectrum
        VisualizerStyle.WAVEFORM -> R.string.visualizer_style_waveform
        VisualizerStyle.CIRCULAR -> R.string.visualizer_style_circular
    },
)

@Composable
private fun AutomixPerformanceMode.localizedLabel(): String = stringResource(
    when (this) {
        AutomixPerformanceMode.EFFICIENT -> R.string.automix_mode_efficient
        AutomixPerformanceMode.BALANCED -> R.string.automix_mode_balanced
        AutomixPerformanceMode.PERFORMANCE -> R.string.automix_mode_performance
    },
)

/**
 * Hands the device's own effect panel this app's audio session.
 *
 * Shared with [EqualizerScreen], which offers the same escape hatch a second
 * time next to the equaliser it might be an alternative to.
 */
internal fun openEqualizer(context: Context, sessionId: Int) {
    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, context.getString(R.string.no_equalizer), Toast.LENGTH_SHORT).show()
    }
}

/** Above this, the cache limit slider's subtitle warns rather than reassures. */
private const val CACHE_WARNING_MB = 2048

/**
 * Where the cache limit slider's "Unlimited" stop sits: one 512MB step past
 * [AppSettings.MAX_CACHE_LIMIT_BYTES], so the fixed sizes keep their positions.
 */
private const val CACHE_UNLIMITED_STOP_MB = 10 * 1024 + 512

/** "512 MB", "2 GB", "2.5 GB" — whichever reads more naturally at that size. */
private fun formatCacheSize(mb: Int): String {
    if (mb < 1024) return "$mb MB"
    val gb = mb / 1024f
    return if (gb == gb.toInt().toFloat()) "${gb.toInt()} GB" else "%.1f GB".format(Locale.ROOT, gb)
}

/** Who you're signed in as, straight from YouTube Music's account menu. */
@Composable
internal fun AccountCard(
    signedIn: Boolean,
    account: Account?,
    onSignIn: () -> Unit,
    onClick: (() -> Unit)? = null,
    /** Sits inside a [SettingsGroup] that already supplies the card, so draws none of its own. */
    grouped: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (grouped) {
                    Modifier
                } else {
                    Modifier
                        .padding(horizontal = GROUP_INSET)
                        .settingsGlassCard(GroupShape)
                },
            )
            .then(
                when {
                    signedIn && onClick != null -> Modifier.clickable(onClick = onClick)
                    !signedIn -> Modifier.clickable(onClick = onSignIn)
                    else -> Modifier
                },
            )
            .padding(horizontal = ROW_INSET, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (account?.thumbnailUrl != null) {
            AsyncImage(
                model = account.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(52.dp).clip(CircleShape).thumbnailBorder(CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline)
                    .border(
                        2.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = account?.name
                    ?: stringResource(if (signedIn) R.string.signed_in else R.string.not_signed_in),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = account?.email?.takeIf { it.isNotBlank() }
                    ?: stringResource(
                        if (signedIn) R.string.youtube_music_account else R.string.tap_to_sign_in_google,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!signedIn) {
            Spacer(Modifier.width(8.dp))
            Chevron()
        }
    }
}

/** The quality options for one connection, with what each costs in data. */
@Composable
private fun QualitySheet(
    target: QualityTarget,
    selected: AudioQuality,
    onSelect: (AudioQuality) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(
            modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = target.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.audio_quality),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(
                        R.string.audio_quality_connection,
                        target.localizedTitle().lowercase(Locale.getDefault()),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

        // Best first — the option most people want shouldn't be last.
        AudioQuality.entries.reversed().forEach { quality ->
            val chosen = quality == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(quality)
                    }
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = quality.localizedLabel(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.quality_hourly, quality.detail, quality.hourly),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (chosen) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/** CPU budget picker for the background models that prepare Automix. */
@Composable
private fun AutomixPerformanceSheet(
    selected: AutomixPerformanceMode,
    onSelect: (AutomixPerformanceMode) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(
            modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.automix_performance),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.automix_performance_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
        AutomixPerformanceMode.entries.forEach { mode ->
            val chosen = mode == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(mode)
                    }
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = mode.localizedLabel(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(
                            when (mode) {
                                AutomixPerformanceMode.EFFICIENT -> R.string.automix_mode_efficient_subtitle
                                AutomixPerformanceMode.BALANCED -> R.string.automix_mode_balanced_subtitle
                                AutomixPerformanceMode.PERFORMANCE -> R.string.automix_mode_performance_subtitle
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (chosen) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/**
 * What to keep when a track is saved, with what each rung costs on disk.
 *
 * Priced per track rather than per hour, the way [QualitySheet] is. That sheet
 * is answering "what will listening cost me this hour", because a stream is
 * spent again on every replay; this one is answering "what will keeping this
 * cost me", and the answer is charged once. Same widget, different question, so
 * the numbers beside the options are in different units on purpose.
 */
@Composable
private fun DownloadQualitySheet(
    selected: DownloadQuality,
    onSelect: (DownloadQuality) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(
            modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = stringResource(R.string.download_quality),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.download_quality_dialog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

        // Best first, matching [QualitySheet] — and here the best rung is also
        // the default, so the checkmark starts where the eye does.
        DownloadQuality.entries.reversed().forEach { quality ->
            val chosen = quality == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(quality)
                    }
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = quality.localizedLabel(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.quality_per_track, quality.detail, quality.perTrack),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (chosen) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

// ---- Building blocks --------------------------------------------------------

/**
 * The shared card radius for settings groups, 20dp per the Sonariq shape
 * language. Also read by the account, Discord, Listen Together and Sources
 * screens, so they share the same glass-card silhouette.
 */
internal val GroupShape = RoundedCornerShape(20.dp)
internal val GROUP_INSET = 16.dp
internal val ROW_INSET = 16.dp
internal val ICON_SIZE = 22.dp
internal val ICON_GAP = 14.dp

/** Where a row's text starts — dividers are inset to match, as on iOS. */
internal val TEXT_INSET = ROW_INSET + ICON_SIZE + ICON_GAP

/**
 * What is typed into the field under the Settings title, and whether anything
 * on the screen has answered to it.
 *
 * A blank query matches everything, so the screen with the field untouched is
 * the screen as it was before there was a field. Rows ask [matches] as they
 * are composed; the empty state at the foot of the list reads [anyMatch] after
 * every group has had its turn, which is why this is made fresh on each pass
 * rather than remembered.
 */
private class SettingsSearch(query: String) {
    // Trimmed, because a trailing space is a typo rather than a search for
    // something ending in one — and on a phone keyboard it is one keystroke
    // away from every word typed.
    private val needle = query.trim()

    var anyMatch = false
        private set

    /** True while a query is typed in, however short. */
    val isActive: Boolean get() = needle.isNotEmpty()

    fun matches(vararg keywords: String?): Boolean {
        val hit = needle.isEmpty() ||
            keywords.any { it?.contains(needle, ignoreCase = true) == true }
        if (hit) anyMatch = true
        return hit
    }
}

/** Collects the rows of one group that survived the search. */
private class SettingsGroupScope(
    private val search: SettingsSearch,
    private val header: String?,
) {
    class Entry(val divided: Boolean, val content: @Composable () -> Unit)

    val entries = mutableListOf<Entry>()

    /**
     * One searchable setting. [keywords] is everything somebody might type
     * looking for it: its title at least, plus whatever its subtitle or the
     * controls under it say that the title doesn't — "Spotify", say, for the
     * canvas link that lives under Animated cover art.
     *
     * [divided] is false for the rows drawn as part of the row above them
     * rather than as settings in their own right, so they keep hugging their
     * parent when both survive the filter.
     */
    fun row(
        vararg keywords: String?,
        divided: Boolean = true,
        content: @Composable () -> Unit,
    ) {
        // The header counts for every row beneath it: searching "playback"
        // should turn up the playback group entire, not nothing at all.
        if (search.matches(header, *keywords)) entries += Entry(divided, content)
    }
}

/**
 * The rows of one group that survived the search, with dividers between the
 * rows that survived rather than around the gaps left by the ones that
 * didn't, so a filtered card is indistinguishable from a hand-written one.
 */
@Composable
private fun SettingsGroupEntries(entries: List<SettingsGroupScope.Entry>) {
    entries.forEachIndexed { index, entry ->
        when {
            index > 0 && entry.divided -> RowDivider()
            // An undivided row is drawn tight to the top because something
            // it belongs to is usually above it. Filtered down to itself it
            // has nothing to sit under, so it is given that room back.
            index == 0 && !entry.divided -> Spacer(Modifier.height(10.dp))
        }
        entry.content()
    }
}

/** The seven top-level settings categories, by the id the groups gate on. */
private fun settingsCategoryTitle(id: String?): String = when (id) {
    "playback" -> "Playback & audio"
    "lyrics" -> "Lyrics"
    "appearance" -> "Appearance"
    "library" -> "Library & downloads"
    "accounts" -> "Accounts & services"
    "data" -> "Your data & privacy"
    "app" -> "App & updates"
    else -> "Settings"
}

/**
 * The settings home: one glass card per category — icon, title, a one-line
 * summary of what lives inside, and a chevron. Tapping one opens that
 * category's detail page (the groups themselves, composed by
 * [SettingsScreen] behind the category gate).
 */
@Composable
private fun SettingsCategoryIndex(onOpen: (String) -> Unit, onOpenAiFix: () -> Unit = {}, onOpenAppLog: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        SettingsCategoryCard(
            icon = Icons.Rounded.PlayArrow,
            title = "Playback & audio",
            summary = "Audio quality, crossfade, autoplay and performance",
            onClick = { onOpen("playback") },
        )
        SettingsCategoryCard(
            icon = Icons.AutoMirrored.Rounded.Notes,
            title = "Lyrics",
            summary = "Synced lyrics, translation and word sync",
            onClick = { onOpen("lyrics") },
        )
        SettingsCategoryCard(
            icon = Icons.Rounded.Palette,
            title = "Appearance",
            summary = "Theme, accent, cover art, visualizer and home",
            onClick = { onOpen("appearance") },
        )
        SettingsCategoryCard(
            icon = Icons.Rounded.Download,
            title = "Library & downloads",
            summary = "Downloads, local music and storage",
            onClick = { onOpen("library") },
        )
        SettingsCategoryCard(
            icon = Icons.Rounded.Person,
            title = "Accounts & services",
            summary = "Account, Listen Together and concerts",
            onClick = { onOpen("accounts") },
        )
        SettingsCategoryCard(
            icon = Icons.Rounded.Shield,
            title = "Your data & privacy",
            summary = "Replay, backup, history and the owner panel",
            onClick = { onOpen("data") },
        )
        SettingsCategoryCard(
            icon = Icons.Rounded.SystemUpdate,
            title = "App & updates",
            summary = "Updates, language and advanced options",
            onClick = { onOpen("app") },
        )
        SettingsCategoryCard(
            icon = Icons.AutoMirrored.Rounded.Notes,
            title = "App log",
            summary = "Recorded crashes on this device, ready to share",
            onClick = onOpenAppLog,
        )
        SettingsCategoryCard(
            icon = Icons.Rounded.AutoAwesome,
            title = "AI Fix",
            summary = "Diagnose problems and repair them with AI help",
            onClick = onOpenAiFix,
        )
    }
}

/** One row of the category index: the glass card language of [SettingsGroup]. */
@Composable
private fun SettingsCategoryCard(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET, vertical = 5.dp)
            .clip(GroupShape)
            .background(GlassTokens.panelSurface)
            .glassEdge(GroupShape)
            .clickable(onClick = onClick)
            .padding(horizontal = ROW_INSET, vertical = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * The settings card surface: with Liquid Glass on, the shared glass
 * material at the panel tier (see [glassSurface]) — a graded tint with a
 * lit rim in place of the flat fill and outline the cards used to wear,
 * on every device, blurred backdrop or not. With the glass off, the card
 * is the flat elevated fill with its outline, exactly as before. Static:
 * settings is a scrolling list of these cards, so the travelling sheen
 * stays on the chrome and the cards keep the still material. The cards
 * also keep the material at the real tier: they are composed inside the
 * recorded page itself, and a surface cannot refract the very layer it
 * is being recorded into — the refracting glass belongs to the chrome
 * that floats over the page.
 */
@Composable
private fun Modifier.settingsGlassCard(shape: Shape): Modifier {
    val liquidGlass by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val mode = glassModeFor(
        enabled = liquidGlass,
        blurCapable = isGlassSupported(),
        reduceDynamicBlur = reduceDynamicBlur,
    )
    val base = glassSurface(
        shape = shape,
        mode = mode,
        tint = LocalArtworkGlassTint.current,
        tier = GlassTokens.panelGlass,
        tierAlpha = GlassTokens.panelGlassAlpha,
        solidColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
    return clip(shape)
        .then(base)
        .then(
            if (mode == GlassMode.OFF) {
                Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                    shape,
                )
            } else {
                Modifier
            },
        )
}

/**
 * One Settings category: a card of rows filtered by the search field, which
 * takes itself off the screen when none of them are left.
 *
 * Headed categories are static, always-open cards: the card's first row is
 * the category's title and icon, and every control inside the card is
 * composed underneath it, always. There is deliberately no expand or
 * collapse behaviour here — the groups used to be drop-downs whose toggle
 * swapped the whole row block in and out of the scrolling column under an
 * animated chevron, and on device that presented as rows doubling and
 * overlapping while the state changed. The drop-downs were removed on the
 * owner's order so the mechanism cannot come back: no toggle state, no
 * conditional composition of the rows, no animation.
 *
 * The one headerless group (the account rows at the top of the screen) has
 * no title, so it keeps the plain [SettingsGroup] rendering.
 */
@Composable
private fun SearchableSettingsGroup(
    search: SettingsSearch,
    header: String? = null,
    headerIcon: ImageVector? = null,
    footer: String? = null,
    topSpacing: Dp = 26.dp,
    content: @Composable SettingsGroupScope.() -> Unit,
) {
    val scope = SettingsGroupScope(search, header)
    scope.content()
    if (scope.entries.isEmpty()) return
    if (header == null) {
        SettingsGroup(header = null, headerIcon = headerIcon, footer = footer, topSpacing = topSpacing) {
            SettingsGroupEntries(scope.entries)
        }
        return
    }
    Spacer(Modifier.height(14.dp))
    Column(
        // Same glass card as [SettingsGroup].
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .settingsGlassCard(GroupShape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ROW_INSET, vertical = 14.dp),
        ) {
            if (headerIcon != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = headerIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = header.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        RowDivider()
        SettingsGroupEntries(scope.entries)
    }
    if (footer != null) {
        Text(
            text = footer,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = GROUP_INSET + 4.dp,
                end = GROUP_INSET + 4.dp,
                top = 8.dp,
            ),
        )
    }
}

/**
 * One inset card of rows, with an uppercase header above and an optional
 * plain-language [footer] below. Rows are separated by [RowDivider].
 */
@Composable
internal fun SettingsGroup(
    header: String? = null,
    /** Optional icon drawn before the header text, for quick visual scanning. */
    headerIcon: ImageVector? = null,
    footer: String? = null,
    /** Room above the card, where there is no [header] to provide it. */
    topSpacing: Dp = 20.dp,
    content: @Composable () -> Unit,
) {
    if (header != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = GROUP_INSET + 4.dp,
                end = GROUP_INSET,
                top = 20.dp,
                bottom = 10.dp,
            ),
        ) {
            if (headerIcon != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = headerIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = header.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Spacer(Modifier.height(topSpacing))
    }
    Column(
        // Glass card: the shared glass material, so the card reads
        // against either theme.
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .settingsGlassCard(GroupShape),
    ) {
        content()
    }
    if (footer != null) {
        Text(
            text = footer,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = GROUP_INSET + 4.dp,
                end = GROUP_INSET + 4.dp,
                top = 8.dp,
            ),
        )
    }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = TEXT_INSET),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
    )
}

/**
 * The standard row: glyph, title, optional subtitle, and on the right either
 * [trailing] (a switch, say) or the current [value] followed by a chevron.
 *
 * [iconPainter] is for the handful of rows whose glyph is a drawable rather
 * than a Material icon — the Dolby double-D, which is a mark and not something
 * to approximate with the nearest speaker outline. Exactly one of it and [icon]
 * is expected; the painter wins where both are given.
 */
@Composable
internal fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    value: String? = null,
    badge: String? = null,
    enabled: Boolean = true,
    iconPainter: Painter? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconPainter != null) {
            Icon(
                painter = iconPainter,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
        }
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Badge(badge)
                }
            }
            if (subtitleContent != null) {
                subtitleContent()
            } else if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (trailing != null) {
            trailing()
        } else if (value != null || onClick != null) {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
            }
            Chevron()
        }
    }
}

/**
 * A toggle that reads as part of the option above it rather than a setting
 * of its own: no icon, no divider, and pulled up close against its parent
 * instead of getting the same breathing room a full [SettingsRow] gets.
 */
@Composable
internal fun SettingsSubRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    badge: String? = null,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(start = ROW_INSET, end = ROW_INSET, top = 0.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Badge(badge)
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

/** Marks the connection whose ceiling is actually in force right now. */
@Composable
internal fun Badge(text: String) {
    Text(
        text = text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
internal fun Chevron() {
    Icon(
        Icons.Rounded.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.size(20.dp),
    )
}

/** A continuous setting: label and current value on one line, track beneath. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SliderRow(
    icon: ImageVector,
    title: String,
    value: String,
    sliderValue: Float,
    onSliderValue: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
    )
    Column(
        Modifier
            .padding(start = ROW_INSET, end = ROW_INSET, top = 12.dp, bottom = 4.dp)
            .alpha(if (enabled) 1f else 0.45f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
            Spacer(Modifier.width(ICON_GAP))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = sliderValue,
            onValueChange = onSliderValue,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            colors = colors,
            // Neon thumb: a lime dot carrying a soft glow, the Sonariq
            // accent at its most literal.
            thumb = {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .shadow(
                            8.dp,
                            CircleShape,
                            spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        )
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            },
            // Bare track: the step ticks and the end-stop dot are noise when the
            // value is already spelled out on the line above.
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    colors = colors,
                    drawStopIndicator = null,
                    drawTick = { _, _ -> },
                )
            },
            modifier = Modifier.padding(start = ICON_SIZE + ICON_GAP),
        )
    }
}

/** Sign out: centered, red, no glyph — the shape of a real one. */
@Composable
internal fun DestructiveRow(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = AccentRed,
        )
    }
}

/** Sliding pill selector, for the handful of settings with two or three states. */
@Composable
internal fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                RoundedCornerShape(16.dp),
            )
            // Enough of a margin for the track to read as a track. At 2dp the
            // selected pill sat all but flush against the container's own edge,
            // so the two rounded rectangles merged into one shape and the
            // control stopped looking like something with a position in it.
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            val chosen = index == selectedIndex
            val pill by animateColorAsState(
                targetValue = if (chosen) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                },
                animationSpec = tween(160),
                label = "segmentPill",
            )
            val labelColor by animateColorAsState(
                targetValue = if (chosen) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(160),
                label = "segmentLabel",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    // The chosen pill carries a soft lime glow — the neon
                    // treatment, switched off the moment it isn't chosen.
                    .shadow(
                        if (chosen) 6.dp else 0.dp,
                        RoundedCornerShape(12.dp),
                        spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(pill)
                    .clickable(enabled = enabled) {
                        if (!chosen) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(index)
                        }
                    }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = labelColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The accent swatches: six dots in a row, each painted in the variant the
 * current theme actually uses. The chosen one wears a ring in its own color
 * and a check in the theme's on-primary — the same ink [SonariqTheme] puts on
 * the accent — so it reads on every choice. Tapping one re-themes the app
 * immediately; MainActivity reads the same flow.
 */
@Composable
private fun AccentPicker(
    selected: AccentColor,
    onSelect: (AccentColor) -> Unit,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    showHoliday: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        AccentSwatchRow(
            accents = AccentColor.entries.filter { !it.holiday },
            selected = selected,
            onSelect = onSelect,
            darkTheme = darkTheme,
        )
        if (showHoliday) {
            // The holiday set joins the picker only while the winter theme is
            // in force; a holiday colour already chosen stays chosen after
            // the season, it just stops being offered here.
            Text(
                text = "Holiday accents",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp, bottom = 10.dp),
            )
            AccentSwatchRow(
                accents = AccentColor.entries.filter { it.holiday },
                selected = selected,
                onSelect = onSelect,
                darkTheme = darkTheme,
            )
        }
    }
}

@Composable
private fun AccentSwatchRow(
    accents: List<AccentColor>,
    selected: AccentColor,
    onSelect: (AccentColor) -> Unit,
    darkTheme: Boolean,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    ) {
        accents.forEach { accent ->
            val chosen = accent == selected
            val swatch = Color(if (darkTheme) accent.darkArgb else accent.lightArgb)
            val checkInk = if (darkTheme) Color(0xFF14110A) else Color.White
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (chosen) 2.dp else 0.dp,
                        color = if (chosen) swatch else Color.Transparent,
                        shape = CircleShape,
                    )
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .clickable {
                        if (!chosen) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(accent)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = checkInk,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/**
 * The Smart Downloads track-count picker: 25 / 50 / 100 as pills.
 *
 * Follows the accent-choice treatment above (chosen pill filled, the rest
 * outlined) rather than inventing a new control.
 */
@Composable
private fun SmartDownloadsCountRow(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ROW_INSET, end = ROW_INSET, top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.smart_downloads_count),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        for (count in listOf(25, 50, 100)) {
            val chosen = count == selected
            val shape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(shape)
                    .background(
                        if (chosen) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    )
                    .border(
                        1.dp,
                        if (chosen) Color.Transparent
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        shape,
                    )
                    .clickable { if (!chosen) onSelect(count) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (chosen) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * One banned artist or song inside the "Never autoplay" expander: the name —
 * a real title where the SmartAutoplay cache could resolve one, a shortened
 * id otherwise — and an X that lifts the ban.
 */
@Composable
private fun BannedItemRow(
    icon: ImageVector,
    label: String,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = TEXT_INSET, end = ROW_INSET, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.autoplay_remove_ban),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A − value + row for the settings with no slider: bedtimes, lead times and
 * session lengths. Inset to sit beneath the row that switched the feature on.
 */
@Composable
private fun StepperRow(
    title: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = TEXT_INSET, end = ROW_INSET, top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onMinus, enabled = minusEnabled) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(84.dp),
        )
        IconButton(onClick = onPlus, enabled = plusEnabled) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The workout energy curve: four options in two rows of pills, in the Smart
 * Downloads count treatment — four pills on one line would squeeze
 * "Peak & Coast" past reading.
 */
@Composable
@Composable
private fun LiveThemePills(
    selected: com.music.sonariq.data.settings.LiveTheme,
    onSelect: (com.music.sonariq.data.settings.LiveTheme) -> Unit,
) {
    val options = listOf(
        com.music.sonariq.data.settings.LiveTheme.OFF to stringResource(R.string.live_theme_off),
        com.music.sonariq.data.settings.LiveTheme.SMOKE to stringResource(R.string.live_theme_smoke),
        com.music.sonariq.data.settings.LiveTheme.SNOW to stringResource(R.string.live_theme_snow),
        com.music.sonariq.data.settings.LiveTheme.SAKURA to stringResource(R.string.live_theme_sakura),
        com.music.sonariq.data.settings.LiveTheme.AURORA to stringResource(R.string.live_theme_aurora),
        com.music.sonariq.data.settings.LiveTheme.RAIN to stringResource(R.string.live_theme_rain),
        com.music.sonariq.data.settings.LiveTheme.NEON to stringResource(R.string.live_theme_neon),
        com.music.sonariq.data.settings.LiveTheme.STARRY to stringResource(R.string.live_theme_starry),
    )
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.chunked(4).forEach { chunk ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chunk.forEach { (theme, label) ->
                    val chosen = theme == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(
                                if (chosen) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            )
                            .border(
                                1.dp,
                                if (chosen) Color.Transparent
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                shape,
                            )
                            .clickable { if (!chosen) onSelect(theme) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (chosen) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun EnergyCurvePills(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val options = listOf(
        stringResource(R.string.autoplay_energy_steady),
        stringResource(R.string.autoplay_energy_build),
        stringResource(R.string.autoplay_energy_peak_coast),
        stringResource(R.string.autoplay_energy_wind_down),
    )
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (first in listOf(0, 2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (index in listOf(first, first + 1)) {
                    val chosen = index == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(shape)
                            .background(
                                if (chosen) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            )
                            .border(
                                1.dp,
                                if (chosen) Color.Transparent
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                shape,
                            )
                            .clickable { if (!chosen) onSelect(index) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = options[index],
                            style = MaterialTheme.typography.labelLarge,
                            color = if (chosen) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The Smart Downloads estimate + manual refresh row.
 *
 * The estimate is honest arithmetic (count × per-track bytes at the current
 * download quality), not a meter reading — the real total depends on the
 * tracks. Refresh runs the same [SmartDownloads.refresh] the daily worker
 * runs.
 */
@Composable
private fun SmartDownloadsRefreshRow(
    estimate: String,
    refreshing: Boolean,
    result: String?,
    onRefresh: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ROW_INSET, end = ROW_INSET, top = 2.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.smart_downloads_refresh_now),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = result ?: estimate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (refreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                TextButton(onClick = onRefresh) {
                    Text(text = stringResource(R.string.refresh))
                }
            }
        }
    }
}
