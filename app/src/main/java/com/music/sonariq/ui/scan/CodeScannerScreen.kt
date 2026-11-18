package com.music.sonariq.ui.scan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.music.sonariq.R
import com.music.sonariq.data.WaveCode
import com.music.sonariq.data.WaveCodePhotoFinder
import com.music.sonariq.data.WaveCodeSampler
import com.music.sonariq.data.YtMusicRepository
import com.music.sonariq.data.model.Song
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The code scanner: a camera over a guide frame, opened from Search.
 *
 * The guide frame is the fast path — a strip lined up inside it is
 * measured by [WaveCodeSampler] and decoded by [WaveCode] in the shared
 * module — but it is not the only path: on a slower beat the whole frame
 * goes through [WaveCodePhotoFinder], so a card held anywhere in view
 * reads, not just one centred in the frame. Nothing is ever guessed: a
 * strip that does not decode simply keeps the camera open, and after a
 * few seconds the better-light hint joins the guide hint.
 *
 * A read code does not open its song straight away. The song is first
 * resolved — the same repository call a tapped song link is served by —
 * and offered in a small sheet: play it, download it, or add it to a
 * playlist, through the same actions the song menu offers. Only when
 * the song cannot be resolved (offline, most likely) does a read fall
 * back to opening it directly through [onScanned], exactly as before.
 *
 * The camera permission is asked for here, on entry, and nowhere else:
 * denied, the screen explains what it was for and offers the way back.
 *
 * A saved picture is the camera's equal: the Choose image action reads a
 * card out of the gallery through [WaveCodePhotoFinder], no camera and
 * no permission involved, and a read code takes the same path as a
 * camera read.
 */
@Composable
fun CodeScannerScreen(
    onClose: () -> Unit,
    onScanned: (String) -> Unit,
    onDownloadSong: (Song) -> Unit,
    onAddToPlaylistSong: (Song) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var asked by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { ok ->
        granted = ok
        asked = true
    }
    LaunchedEffect(Unit) {
        if (!granted) askPermission.launch(Manifest.permission.CAMERA)
    }

    // A read code, and the song it resolved to. The id lands first; the
    // song follows once the repository answers, and only then is the
    // result sheet shown — a read that cannot be resolved opens its
    // song directly instead, rather than leaving an empty sheet up.
    var resultId by remember { mutableStateOf<String?>(null) }
    var resultSong by remember { mutableStateOf<Song?>(null) }
    var scanResetKey by remember { mutableStateOf(0) }

    fun handleDecoded(videoId: String) {
        if (resultId != null) return
        resultId = videoId
    }

    fun dismissResult() {
        resultId = null
        resultSong = null
        // The camera latched on the read; releasing it is what lets the
        // next card scan.
        scanResetKey++
    }

    LaunchedEffect(resultId) {
        val id = resultId ?: return@LaunchedEffect
        val song = withContext(Dispatchers.IO) {
            YtMusicRepository.trackLinks(id).getOrNull()
        }
        if (song != null) {
            resultSong = song
        } else {
            resultId = null
            onScanned(id)
        }
    }

    var photoBusy by remember { mutableStateOf(false) }
    var photoFailed by remember { mutableStateOf(false) }
    LaunchedEffect(photoFailed) {
        if (photoFailed) {
            delay(4_000)
            photoFailed = false
        }
    }
    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && !photoBusy) {
            photoBusy = true
            photoFailed = false
            scope.launch {
                val videoId = decodePhoto(context, uri)
                photoBusy = false
                if (videoId != null) {
                    handleDecoded(videoId)
                } else {
                    photoFailed = true
                }
            }
        }
    }
    BackHandler(onBack = onClose)
    BackHandler(enabled = resultSong != null, onBack = ::dismissResult)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            granted -> ScannerCamera(onDecoded = ::handleDecoded, resetKey = scanResetKey)
            asked -> PermissionExplanation(onClose = onClose)
        }
        if (resultId != null && resultSong == null) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        resultSong?.let { song ->
            ScannedSongPanel(
                song = song,
                onPlay = { onScanned(song.videoId) },
                onDownload = { onDownloadSong(song) },
                onAddToPlaylist = { onAddToPlaylistSong(song) },
                onDismiss = ::dismissResult,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        Row(
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = Color.White,
                )
            }
            Text(
                text = stringResource(R.string.scan_code_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
                color = Color.White,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (resultSong == null) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (photoFailed) {
                    Text(
                        text = stringResource(R.string.scan_code_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFFC766),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 40.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Button(
                    onClick = {
                        pickImage.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                    enabled = !photoBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    if (photoBusy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(19.dp),
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(text = stringResource(R.string.scan_code_choose_image))
                }
            }
        }
    }
}

/**
 * What a read code found: the song, with the three things a person
 * holding a shared card most likely wants to do with it — play it,
 * download it, put it on a playlist. Each action is the song menu's own:
 * play opens the song through the link relay, download enqueues it
 * through the download path, and the playlist action opens the same
 * playlist picker. Dismissing it returns to the camera, ready to scan
 * the next card.
 */
@Composable
private fun ScannedSongPanel(
    song: Song,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surface,
                RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W700,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        ScannedActionRow(
            icon = Icons.Rounded.PlayArrow,
            label = stringResource(R.string.play),
            onClick = onPlay,
        )
        ScannedActionRow(
            icon = Icons.Rounded.Download,
            label = stringResource(R.string.download),
            onClick = onDownload,
        )
        ScannedActionRow(
            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
            label = stringResource(R.string.add_to_playlist),
            onClick = onAddToPlaylist,
        )
    }
}

@Composable
private fun ScannedActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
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
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Reads a code out of a picked picture: the picture downscaled to a
 * working size, turned into the luminance grid [WaveCodePhotoFinder]
 * reads, and searched there. Null when the picture holds no readable
 * code — an ordinary answer, said by the caller with the failed string.
 */
private suspend fun decodePhoto(context: Context, uri: Uri): String? =
    withContext(Dispatchers.Default) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            // Decode coarse first, then scale exactly: a gallery original
            // can be far larger than the grid the finder wants to walk.
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_PHOTO_EDGE * 2) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return@runCatching null
            val scale = min(1f, MAX_PHOTO_EDGE.toFloat() / max(decoded.width, decoded.height))
            val bitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                ).also { if (it !== decoded) decoded.recycle() }
            } else {
                decoded
            }
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.recycle()
            val grid = FloatArray(pixels.size) { i ->
                val pixel = pixels[i]
                val red = (pixel shr 16) and 0xFF
                val green = (pixel shr 8) and 0xFF
                val blue = pixel and 0xFF
                (0.2126f * red + 0.7152f * green + 0.0722f * blue) / 255f
            }
            WaveCodePhotoFinder.find(grid, width, height)
        }.getOrNull()
    }

/** The longest edge a picked picture is read at — a card's strip survives it easily. */
private const val MAX_PHOTO_EDGE = 1400

/** The guide-frame reader's beat: a lined-up strip is re-measured this often. */
private const val FAST_INTERVAL_MS = 200L

/** The whole-frame search's beat: heavier, and a held card barely moves. */
private const val WHOLE_INTERVAL_MS = 1_000L

/** The longest edge a camera frame is searched at by the whole-frame path. */
private const val WHOLE_FRAME_MAX_EDGE = 1152

/** The denied state: what the camera was for, and the way back. */
@Composable
private fun PermissionExplanation(onClose: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Icon(
            Icons.Rounded.PhotoCamera,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(52.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.scan_code_permission),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onClose,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Text(text = stringResource(R.string.back))
        }
        Spacer(Modifier.weight(1f))
    }
}

/** Where the guide frame sits inside the preview, all in preview pixels. */
private class GuideFrame(
    val viewWidth: Float,
    val viewHeight: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

@Composable
private fun ScannerCamera(
    onDecoded: (String) -> Unit,
    resetKey: Int,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var scannedId by remember { mutableStateOf<String?>(null) }
    var showFailureHint by remember { mutableStateOf(false) }
    var previewBounds by remember { mutableStateOf<Rect?>(null) }
    var guideBounds by remember { mutableStateOf<Rect?>(null) }

    val analyzer = remember {
        WaveCodeAnalyzer(
            guide = {
                val preview = previewBounds
                val guide = guideBounds
                if (preview == null || guide == null || scannedId != null) {
                    null
                } else {
                    GuideFrame(
                        viewWidth = preview.width,
                        viewHeight = preview.height,
                        left = guide.left - preview.left,
                        top = guide.top - preview.top,
                        right = guide.right - preview.left,
                        bottom = guide.bottom - preview.top,
                    )
                }
            },
            onDecoded = { videoId -> scannedId = videoId },
        )
    }

    LaunchedEffect(Unit) {
        delay(4_000)
        if (scannedId == null) showFailureHint = true
    }
    LaunchedEffect(scannedId) {
        val id = scannedId ?: return@LaunchedEffect
        // A beat on the success mark before the result lands, so the read
        // registers as read rather than as the screen vanishing.
        delay(550)
        onDecoded(id)
    }
    // The result sheet was dismissed: the read is spent, and the camera
    // goes back to looking — success mark cleared, analyzer unlatched.
    LaunchedEffect(resetKey) {
        if (resetKey > 0) {
            scannedId = null
            analyzer.reset()
        }
    }

    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    DisposableEffect(lifecycleOwner, previewView) {
        val executor = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        providerFuture.addListener(
            {
                if (disposed) return@addListener
                provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(1280, 720))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor, analyzer)
                provider?.unbindAll()
                provider?.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            disposed = true
            provider?.unbindAll()
            executor.shutdown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { previewBounds = it.boundsInRoot() },
        )
        Column(
            Modifier
                .align(Alignment.Center)
                .offset(y = 36.dp)
                .fillMaxWidth()
                .padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .background(Color.White.copy(alpha = 0.07f), RoundedCornerShape(20.dp))
                    .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
                    .onGloballyPositioned { guideBounds = it.boundsInRoot() },
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.scan_code_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            if (showFailureHint && scannedId == null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.scan_code_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFFFC766),
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (scannedId != null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(76.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(42.dp),
                )
            }
        }
    }
}

/**
 * Reads camera frames for a code, on two beats. The fast beat, a few
 * times a second, measures the strip inside the guide frame — a card
 * lined up there reads almost at once. The slow beat, about once a
 * second, hands the whole frame to [WaveCodePhotoFinder], so a card
 * held anywhere in view reads too; it runs on this analyzer's own
 * thread, off the main thread, and the backpressure strategy upstream
 * keeps only the latest frame while it works. The first successful
 * decode is the last until [reset]: [done] latches, so a song is
 * offered once per read.
 */
private class WaveCodeAnalyzer(
    private val guide: () -> GuideFrame?,
    private val onDecoded: (String) -> Unit,
) : ImageAnalysis.Analyzer {

    private val lastRunMs = AtomicLong(0)
    private val lastWholeMs = AtomicLong(0)
    private val done = AtomicBoolean(false)

    /** Unlatches the analyzer after a read has been dealt with, so scanning resumes. */
    fun reset() {
        done.set(false)
        lastRunMs.set(0)
        lastWholeMs.set(0)
    }

    override fun analyze(image: ImageProxy) {
        try {
            if (done.get()) return
            val now = SystemClock.uptimeMillis()
            val fastDue = now - lastRunMs.get() >= FAST_INTERVAL_MS
            val wholeDue = now - lastWholeMs.get() >= WHOLE_INTERVAL_MS
            if (!fastDue && !wholeDue) return
            val (grid, upWidth, upHeight) = uprightGrid(image) ?: return
            if (fastDue) {
                lastRunMs.set(now)
                val frame = guide()
                if (frame != null) {
                    val videoId = scanGuide(grid, upWidth, upHeight, frame)
                    if (videoId != null) {
                        decoded(videoId)
                        return
                    }
                }
            }
            if (wholeDue && !done.get()) {
                lastWholeMs.set(now)
                scanWholeFrame(grid, upWidth, upHeight)?.let { decoded(it) }
            }
        } finally {
            image.close()
        }
    }

    private fun decoded(videoId: String) {
        if (done.compareAndSet(false, true)) onDecoded(videoId)
    }

    /**
     * The frame as an upright luminance grid: the Y plane, turned by the
     * sensor's rotation so it matches what the preview shows. Null when
     * the frame carries no usable plane.
     */
    private fun uprightGrid(image: ImageProxy): Triple<FloatArray, Int, Int>? {
        val plane = image.planes.firstOrNull() ?: return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val grid = FloatArray(width * height)
        for (y in 0 until height) {
            val row = y * rowStride
            val out = y * width
            for (x in 0 until width) {
                grid[out + x] = (buffer.get(row + x * pixelStride).toInt() and 0xFF) / 255f
            }
        }
        return rotateGrid(grid, width, height, image.imageInfo.rotationDegrees)
    }

    /**
     * The fast path: the guide frame mapped into the upright grid, and
     * the strip inside it measured and decoded. Null at every step is
     * an ordinary miss.
     */
    private fun scanGuide(
        grid: FloatArray,
        upWidth: Int,
        upHeight: Int,
        frame: GuideFrame,
    ): String? {
        // PreviewView fills its view with the frame, centre-cropped: the
        // frame is scaled by the larger ratio and the overflow is cut
        // equally on both sides. The guide's rect is carried through the
        // same transform, backwards.
        val scale = max(
            frame.viewWidth.toDouble() / upWidth,
            frame.viewHeight.toDouble() / upHeight,
        )
        if (scale <= 0.0) return null
        val offsetX = (frame.viewWidth.toDouble() - upWidth * scale) / 2.0
        val offsetY = (frame.viewHeight.toDouble() - upHeight * scale) / 2.0
        val left = ((frame.left.toDouble() - offsetX) / scale).roundToInt().coerceIn(0, upWidth)
        val top = ((frame.top.toDouble() - offsetY) / scale).roundToInt().coerceIn(0, upHeight)
        val right = ((frame.right.toDouble() - offsetX) / scale).roundToInt().coerceIn(0, upWidth)
        val bottom = ((frame.bottom.toDouble() - offsetY) / scale).roundToInt().coerceIn(0, upHeight)
        if (right - left < WaveCode.PEAKS * 4 || bottom - top < 16) return null
        val heights = WaveCodeSampler.sample(grid, upWidth, upHeight, left, top, right, bottom)
            ?: return null
        return WaveCode.decode(heights)
    }

    /**
     * The slow path: the whole frame, stepped down to a working size,
     * searched by the photo finder — the same sweep a saved picture
     * gets, so a card reads wherever in the frame it sits.
     */
    private fun scanWholeFrame(grid: FloatArray, width: Int, height: Int): String? {
        val longest = max(width, height)
        if (longest <= WHOLE_FRAME_MAX_EDGE) {
            return WaveCodePhotoFinder.find(grid, width, height)
        }
        val step = longest.toDouble() / WHOLE_FRAME_MAX_EDGE
        val smallWidth = (width / step).roundToInt().coerceAtLeast(1)
        val smallHeight = (height / step).roundToInt().coerceAtLeast(1)
        val small = FloatArray(smallWidth * smallHeight)
        for (y in 0 until smallHeight) {
            val sourceRow = (y * step).roundToInt().coerceAtMost(height - 1) * width
            val outRow = y * smallWidth
            for (x in 0 until smallWidth) {
                val sourceX = (x * step).roundToInt().coerceAtMost(width - 1)
                small[outRow + x] = grid[sourceRow + sourceX]
            }
        }
        return WaveCodePhotoFinder.find(small, smallWidth, smallHeight)
    }

    /** [grid] turned clockwise by [degrees] (0/90/180/270), with its new size. */
    private fun rotateGrid(
        grid: FloatArray,
        width: Int,
        height: Int,
        degrees: Int,
    ): Triple<FloatArray, Int, Int> = when (degrees) {
        90 -> {
            val out = FloatArray(grid.size)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    out[x * height + (height - 1 - y)] = grid[y * width + x]
                }
            }
            Triple(out, height, width)
        }
        180 -> {
            val out = FloatArray(grid.size)
            for (i in grid.indices) out[grid.size - 1 - i] = grid[i]
            Triple(out, width, height)
        }
        270 -> {
            val out = FloatArray(grid.size)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    out[(width - 1 - x) * height + y] = grid[y * width + x]
                }
            }
            Triple(out, height, width)
        }
        else -> Triple(grid, width, height)
    }
}
