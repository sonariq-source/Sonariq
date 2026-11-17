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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.music.sonariq.R
import com.music.sonariq.data.WaveCode
import com.music.sonariq.data.WaveCodePhotoFinder
import com.music.sonariq.data.WaveCodeSampler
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
 * The wave-code scanner: a camera over a guide frame, opened from Search.
 *
 * The user lines a share card's strip up inside the frame; frames are read
 * as luminance, the strip inside the frame is measured by
 * [WaveCodeSampler] and decoded by [WaveCode] in the shared module, and a
 * read code is handed back through [onScanned] — which opens the song by
 * the same relay a tapped song link uses. Nothing is ever guessed: a strip
 * that does not decode simply keeps the camera open, and after a few
 * seconds the better-light hint joins the guide hint.
 *
 * The camera permission is asked for here, on entry, and nowhere else:
 * denied, the screen explains what it was for and offers the way back.
 *
 * A saved picture is the camera's equal: the Choose image action reads a
 * card out of the gallery through [WaveCodePhotoFinder], no camera and
 * no permission involved, and a read code takes the same [onScanned]
 * path as a camera read.
 */
@Composable
fun CodeScannerScreen(
    onClose: () -> Unit,
    onScanned: (String) -> Unit,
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
                    onScanned(videoId)
                } else {
                    photoFailed = true
                }
            }
        }
    }
    BackHandler(onBack = onClose)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            granted -> ScannerCamera(onScanned = onScanned)
            asked -> PermissionExplanation(onClose = onClose)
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
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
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

/**
 * Reads a wave code out of a picked picture: the picture downscaled to a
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
private fun ScannerCamera(onScanned: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var scannedId by remember { mutableStateOf<String?>(null) }
    var showFailureHint by remember { mutableStateOf(false) }
    var previewBounds by remember { mutableStateOf<Rect?>(null) }
    var guideBounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(Unit) {
        delay(4_000)
        if (scannedId == null) showFailureHint = true
    }
    LaunchedEffect(scannedId) {
        val id = scannedId ?: return@LaunchedEffect
        // A beat on the success mark before the song opens, so the read
        // registers as read rather than as the screen vanishing.
        delay(550)
        onScanned(id)
    }

    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    DisposableEffect(lifecycleOwner, previewView) {
        val executor = Executors.newSingleThreadExecutor()
        val analyzer = WaveCodeAnalyzer(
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
 * Reads camera frames for a wave code, throttled to a few a second — a
 * strip held in front of a camera does not change twenty times a second,
 * and every read is a full-frame pass. The first successful decode is the
 * last: [done] latches, so the song opens once.
 */
private class WaveCodeAnalyzer(
    private val guide: () -> GuideFrame?,
    private val onDecoded: (String) -> Unit,
) : ImageAnalysis.Analyzer {

    private val lastRunMs = AtomicLong(0)
    private val done = AtomicBoolean(false)

    override fun analyze(image: ImageProxy) {
        try {
            if (done.get()) return
            val now = SystemClock.uptimeMillis()
            val last = lastRunMs.get()
            if (now - last < 200 || !lastRunMs.compareAndSet(last, now)) return
            val frame = guide() ?: return
            val videoId = scanFrame(image, frame) ?: return
            if (done.compareAndSet(false, true)) onDecoded(videoId)
        } finally {
            image.close()
        }
    }

    /**
     * One frame's attempt: the Y plane as a luminance grid, rotated
     * upright, the guide frame mapped into it, and the strip inside the
     * guide measured and decoded. Null at every step is an ordinary miss.
     */
    private fun scanFrame(image: ImageProxy, frame: GuideFrame): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        var grid = FloatArray(width * height)
        for (y in 0 until height) {
            val row = y * rowStride
            val out = y * width
            for (x in 0 until width) {
                grid[out + x] = (buffer.get(row + x * pixelStride).toInt() and 0xFF) / 255f
            }
        }
        // The analysis frame arrives in the sensor's orientation; the
        // guide is in the upright preview's, so the grid is turned upright
        // before the two are allowed to meet.
        val (upright, upWidth, upHeight) = rotateGrid(grid, width, height, image.imageInfo.rotationDegrees)
        grid = upright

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
