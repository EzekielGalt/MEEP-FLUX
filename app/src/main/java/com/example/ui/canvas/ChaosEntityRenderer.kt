package com.example.ui.canvas

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.simulation.CollisionEntity
import com.example.ui.theme.ChaosPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

internal fun createCanvasLabelPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Typeface.MONOSPACE
    isFakeBoldText = true
}

internal fun createEmojiPaint(): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = Paint.Align.CENTER
}

internal fun DrawScope.drawCanvasLabel(
    paint: Paint,
    text: String,
    x: Float,
    y: Float,
    color: Color,
    textSizePx: Float,
) {
    paint.color = color.toArgb()
    paint.textSize = textSizePx
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
}

internal fun DrawScope.drawCenteredEmoji(
    paint: Paint,
    emoji: String,
    cx: Float,
    cy: Float,
    sizePx: Float,
    alpha: Float = 1f,
) {
    paint.textSize = sizePx
    paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
    val fm = paint.fontMetrics
    val baselineY = cy - (fm.ascent + fm.descent) * 0.5f
    drawContext.canvas.nativeCanvas.drawText(emoji, cx, baselineY, paint)
    paint.alpha = 255
}

internal fun DrawScope.drawChromaticCollision(
    x: Float,
    y: Float,
    intensity: Float,
    t: Float,
    scale: Float,
    palette: ChaosPalette,
) {
    val rainbow = palette.rainbow
    for (idx in rainbow.indices) {
        val phase = t * 6f + idx * 0.45f
        val spread = (5f + idx * 3.5f) * (0.45f + intensity * 0.6f) * scale
        val ox = cos(phase) * spread
        val oy = sin(phase * 1.2f) * spread
        val radius = max(5f, (10f + idx * 4.5f + intensity * 9f)) * scale
        drawCircle(
            color = rainbow[idx].copy(alpha = 0.72f),
            radius = radius,
            center = Offset(x + ox, y + oy),
            style = Stroke(width = 1.9f * scale),
        )
    }
}

/**
 * Renders big, readable floating emojis for all 12 collision entities with fun kinetic effects
 * (eye lasers for Laser Cat, spinning disco beams for Disco Ball, glitch jitter for Toaster) and zero text clutter!
 */
internal fun DrawScope.drawRandomEntity(
    emojiPaint: Paint,
    x: Float,
    y: Float,
    entity: CollisionEntity,
    t: Float,
    s: Float,
    palette: ChaosPalette,
    sizeMultiplier: Float = 1f,
) {
    val emojiSize = 36f * s * sizeMultiplier

    // Fun kinetic accents behind select emojis
    when (entity) {
        CollisionEntity.DISCO_BALL -> {
            for (k in 0 until 7) {
                val ang = t * 5f + k * (2f * PI.toFloat() / 7f)
                drawLine(
                    color = palette.rainbow[k % palette.rainbow.size].copy(alpha = 0.85f),
                    start = Offset(x, y),
                    end = Offset(x + cos(ang) * 32f * s, y + sin(ang) * 32f * s),
                    strokeWidth = 2.2f * s,
                )
            }
        }

        CollisionEntity.LASER_CAT -> {
            val laserAng = sin(t * 7f) * 0.45f
            val lx = cos(laserAng) * 76f * s
            val ly = sin(laserAng) * 76f * s
            drawLine(Color(0xFFFF1450), Offset(x - 5f * s, y - 3f * s), Offset(x - 5f * s + lx, y - 3f * s + ly), 3.2f * s)
            drawLine(palette.primary, Offset(x + 5f * s, y - 3f * s), Offset(x + 5f * s + lx, y - 3f * s + ly), 3.2f * s)
        }

        CollisionEntity.GLITCH_TOASTER -> {
            val jx = (Random.nextFloat() * 7f - 3.5f) * s
            val jy = (Random.nextFloat() * 5f - 2.5f) * s
            drawCircle(palette.secondary.copy(alpha = 0.45f), 20f * s, Offset(x - jx, y - jy), style = Stroke(2.2f * s))
            drawCenteredEmoji(emojiPaint, entity.emoji, x + jx, y + jy, emojiSize)
            return
        }

        else -> Unit
    }

    drawCenteredEmoji(emojiPaint, entity.emoji, x, y, emojiSize)
}
