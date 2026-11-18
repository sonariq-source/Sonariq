package com.music.sonariq.ui.share

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.music.sonariq.data.WaveCode
import com.music.sonariq.data.WaveCodeGeometry

/**
 * The code strip, drawn into the rect ([left], [top])–([right], [bottom])
 * of a share card: a frosted pill holding the soundline glyph and a row
 * of 27 white bars standing on one baseline, each bar's height the peak
 * [levels] from [WaveCode.encode] carries — the song, written as bars.
 * Another Sonariq scans it and opens the song.
 *
 * One painter for every card that carries the code, so the song card and
 * the lyrics card draw the same strip; and the geometry is
 * [WaveCodeGeometry]'s, shared with the sampler that reads it back, so
 * the drawn bars and the measured bars can never drift apart.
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

    val barsLeft = left + (right - left) * WaveCodeGeometry.BARS_START_FRACTION.toFloat()
    val barsRight = right - (right - left) * WaveCodeGeometry.BARS_END_FRACTION.toFloat()
    val barsWidth = (barsRight - barsLeft).toDouble()
    val stripHeight = (bottom - top).toDouble()
    val baseline = top + WaveCodeGeometry.barBottomY(stripHeight).toFloat()
    val barWidth = WaveCodeGeometry.barWidth(barsWidth).toFloat()
    val radius = barWidth / 2f

    // The baseline the bars stand on: a faint rule under the row, so the
    // eye reads one floor for all 27 heights. Drawn first, so the bars
    // stand over its ends.
    val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x59FFFFFF
    }
    val ruleHeight = maxOf(2f, (bottom - top) * 0.03f)
    canvas.drawRoundRect(
        RectF(barsLeft, baseline, barsRight, baseline + ruleHeight),
        ruleHeight / 2f,
        ruleHeight / 2f,
        rulePaint,
    )

    // A glow pass under a crisp pass, so the bars read lit rather than
    // flat — the same two-pass light the strip has always carried.
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        setShadowLayer(16f, 0f, 0f, 0x99FFFFFF.toInt())
    }
    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
    }
    for (pass in 0..1) {
        val paint = if (pass == 0) glowPaint else barPaint
        for (index in levels.indices) {
            val centreX = barsLeft + WaveCodeGeometry.peakCentreX(index, barsWidth).toFloat()
            val barTop = top + WaveCodeGeometry.barTopY(levels[index], stripHeight).toFloat()
            canvas.drawRoundRect(
                RectF(centreX - radius, barTop, centreX + radius, baseline),
                radius,
                radius,
                paint,
            )
        }
    }
}

/**
 * The soundline mark inside the strip — six rounded strokes at the logo's
 * proportions, centred on [centreY] from [x]. It is the strip's left anchor:
 * the bars area starts after it, at [WaveCodeGeometry.BARS_START_FRACTION].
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
