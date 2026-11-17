package com.music.sonariq.ui.share

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.music.sonariq.data.WaveCode
import com.music.sonariq.data.WaveCodeGeometry

/**
 * The wave code strip, drawn into the rect ([left], [top])–([right],
 * [bottom]) of a share card: a frosted pill holding the soundline glyph
 * and one continuous wave whose 27 peak heights are the song — [levels]
 * from [WaveCode.encode]. Another Sonariq scans it and opens the song.
 *
 * One painter for every card that carries the code, so the song card and
 * the lyrics card draw the same strip; and the geometry is
 * [WaveCodeGeometry]'s, shared with the sampler that reads it back, so
 * the drawn wave and the measured wave can never drift apart.
 */
fun drawWaveCodeStrip(
    canvas: Canvas,
    levels: IntArray,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
) {
    val centreY = (top + bottom) / 2f
    val rect = RectF(left, top, right, bottom)

    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x1AFFFFFF
    }
    canvas.drawRoundRect(rect, STRIP_CORNER, STRIP_CORNER, fill)
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0x47FFFFFF
    }
    canvas.drawRoundRect(rect, STRIP_CORNER, STRIP_CORNER, rim)

    drawStripGlyph(canvas, left + 34f, centreY, bottom - top)

    val waveLeft = left + (right - left) * WaveCodeGeometry.WAVE_START_FRACTION.toFloat()
    val waveRight = right - (right - left) * WaveCodeGeometry.WAVE_END_FRACTION.toFloat()
    val waveWidth = (waveRight - waveLeft).toDouble()
    val stripHeight = (bottom - top).toDouble()

    fun pathOf(points: List<WaveCodeGeometry.Point>, mirror: Boolean): Path {
        val path = Path()
        points.forEachIndexed { index, point ->
            val x = waveLeft + point.x.toFloat()
            val y = if (mirror) {
                centreY + (centreY - (top + point.y.toFloat()))
            } else {
                top + point.y.toFloat()
            }
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        return path
    }

    val curve = WaveCodeGeometry.wavePathPoints(levels, waveWidth, stripHeight)
    // The reflection first, faint under the centre, then the wave itself:
    // a glow pass under a crisp pass, so the line reads lit rather than flat.
    val reflectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = 0x59FFFFFF
    }
    canvas.drawPath(pathOf(curve, mirror = true), reflectionPaint)
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 11f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = 0xFFFFFFFF.toInt()
        setShadowLayer(16f, 0f, 0f, 0x99FFFFFF.toInt())
    }
    canvas.drawPath(pathOf(curve, mirror = false), glowPaint)
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 11f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = 0xFFFFFFFF.toInt()
    }
    canvas.drawPath(pathOf(curve, mirror = false), linePaint)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    WaveCodeGeometry.peakPoints(levels, waveWidth, stripHeight).forEachIndexed { index, point ->
        canvas.drawCircle(
            waveLeft + point.x.toFloat(),
            top + point.y.toFloat(),
            5f + levels[index],
            dotPaint,
        )
    }
}

/**
 * The soundline mark inside the strip — six rounded strokes at the logo's
 * proportions, centred on [centreY] from [x]. It is the strip's left anchor:
 * the wave area starts after it, at [WaveCodeGeometry.WAVE_START_FRACTION].
 */
private fun drawStripGlyph(canvas: Canvas, x: Float, centreY: Float, stripHeight: Float) {
    val heights = floatArrayOf(0.35f, 0.6f, 1f, 0.75f, 0.5f, 0.28f)
    val maxHeight = stripHeight * 0.5f
    val barWidth = 10f
    val gap = 8f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    heights.forEachIndexed { index, fraction ->
        val barHeight = maxHeight * fraction
        val barX = x + index * (barWidth + gap)
        canvas.drawRoundRect(
            RectF(barX, centreY - barHeight / 2f, barX + barWidth, centreY + barHeight / 2f),
            barWidth / 2f,
            barWidth / 2f,
            paint,
        )
    }
}

/** The strip pill's corner radius, the same on every card that carries it. */
private const val STRIP_CORNER = 40f
