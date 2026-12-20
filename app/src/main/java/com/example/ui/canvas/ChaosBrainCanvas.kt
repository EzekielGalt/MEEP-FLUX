package com.example.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.R
import com.example.simulation.BoltPath
import com.example.simulation.ChaosSimulationEngine
import com.example.simulation.cravingEmojiFor
import com.example.ui.theme.ChaosPalette
import com.example.ui.theme.VoidObsidian
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ChaosBrainCanvas(
    engine: ChaosSimulationEngine,
    frameTick: Long,
    palette: ChaosPalette,
    modifier: Modifier = Modifier,
) {
    val labelPaint = remember { createCanvasLabelPaint() }
    val emojiPaint = remember { createEmojiPaint() }
    val canvasDesc = stringResource(R.string.cd_chaos_canvas)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(VoidObsidian)
            .testTag("chaos_brain_canvas")
            .semantics { contentDescription = canvasDesc }
            .onSizeChanged { intSize ->
                engine.updateWorldAspect(intSize.width.toFloat(), intSize.height.toFloat())
            }
            .pointerInput(engine) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val scaleX = engine.worldWidth / w
                        val scaleY = engine.worldHeight / h

                        for (change in event.changes) {
                            val pid = change.id.value
                            val wx = (change.position.x * scaleX).coerceIn(0f, engine.worldWidth)
                            val wy = (change.position.y * scaleY).coerceIn(0f, engine.worldHeight)
                            when {
                                event.type == PointerEventType.Press || (!change.previousPressed && change.pressed) -> {
                                    engine.onPointerDown(pid, wx, wy)
                                }
                                change.pressed -> {
                                    engine.onPointerMove(pid, wx, wy)
                                }
                                else -> {
                                    engine.onPointerUp(pid)
                                }
                            }
                            change.consume()
                        }
                    }
                }
            },
    ) {
        // Subscribe to 60 FPS tick
        val unusedTick = frameTick
        if (unusedTick < 0L) return@Canvas

        val sx = size.width / engine.worldWidth
        val sy = size.height / engine.worldHeight
        val s = (sx + sy) * 0.5f

        val shake = if (engine.shakeMag > 0.5f && !engine.isFrozen) engine.shakeMag * s else 0f
        val shakeX = if (shake > 0f) (Random.nextFloat() * 2f - 1f) * shake else 0f
        val shakeY = if (shake > 0f) (Random.nextFloat() * 2f - 1f) * shake else 0f

        withTransform({ translate(left = shakeX, top = shakeY) }) {
            // 1. Subtle CRT neon static backdrop + radial glow
            drawBackdropAtmosphere(engine, palette, sx, sy)

            // 2. Background Counter-Rotating Spirals
            drawBackgroundSpirals(engine, palette, sx, sy, s)

            // 3. Living Scribble Loops
            for (sc in engine.scribbles) {
                if (sc.points.size < 2) continue
                val fade = (sc.life / sc.maxLife).coerceIn(0.30f, 1f)
                val col = palette.boltPalette[sc.colorIndex % palette.boltPalette.size].copy(alpha = fade)
                drawPolyline(sc.points, col, 2f * s, sx, sy)
            }

            // 4. Live 18-band FFT Audio Halo around Brain Contour when Mic FFT is active
            if (engine.micReactiveActive) {
                drawFftBrainHalo(engine, palette, sx, sy, s)
            }

            // 5. Pulsing Brain Contour & Corpus Callosum
            drawBrainContour(engine, palette, sx, sy, s)

            // 6. Acid Trails Decaying Bolt Echoes
            if (engine.acidTrails && engine.trailBoltHistory.isNotEmpty()) {
                val total = engine.trailBoltHistory.size
                engine.trailBoltHistory.forEachIndexed { idx, frameBolts ->
                    val trailAlpha = ((idx + 1).toFloat() / (total + 1)) * 0.48f
                    for (bolt in frameBolts) {
                        drawBoltPath(bolt, palette, sx, sy, s, alphaMult = trailAlpha)
                    }
                }
            }

            // 7. Live Fractal Lightning Bolts
            for (bolt in engine.currentBolts) {
                drawBoltPath(bolt, palette, sx, sy, s, alphaMult = 1f)
            }

            // 8. Active Multi-Touch Fingertip Rings
            for (touch in engine.getActiveTouchList()) {
                if (touch.holdDuration > 0.08f) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = (11f + sin(engine.time * 24f) * 3f) * s,
                        center = Offset(touch.x * sx, touch.y * sy),
                        style = Stroke(width = 2.4f * s),
                    )
                }
            }

            // 9. Death Sparks & Output Sparks
            for (sp in engine.deathSparks) {
                val ratio = (sp.life / sp.maxLife).coerceIn(0f, 1f)
                val col = palette.boltPalette[sp.colorIndex % palette.boltPalette.size].copy(alpha = ratio)
                drawCircle(col, max(2f, 4.2f * ratio) * s, Offset(sp.x * sx, sp.y * sy))
            }

            for (osp in engine.outSparks) {
                val col = palette.boltPalette[osp.colorIndex % palette.boltPalette.size]
                val pos = Offset(osp.x * sx, osp.y * sy)
                drawCircle(col, 6.5f * s, pos)
                drawCircle(Color.White, 2.6f * s, pos)
            }

            // 10. Catchable Escaped Thought Emoji Orbs on Right of Output Gate (NO TEXT!)
            for (th in engine.escapedThoughts) {
                val fade = (th.life / th.maxLife).coerceIn(0.4f, 1f)
                val col = palette.boltPalette[th.colorIndex % palette.boltPalette.size]
                val orbCenter = Offset((th.x + 22f) * sx, th.y * sy)
                val pulse = 1f + 0.12f * sin(engine.time * 9f + th.bobPhase)
                val orbR = 26f * s * pulse
                drawCircle(
                    color = VoidObsidian.copy(alpha = 0.82f * fade),
                    radius = orbR,
                    center = orbCenter,
                )
                drawCircle(
                    color = col.copy(alpha = fade),
                    radius = orbR,
                    center = orbCenter,
                    style = Stroke(width = 2.5f * s),
                )
                drawCenteredEmoji(
                    paint = emojiPaint,
                    emoji = th.text,
                    cx = orbCenter.x,
                    cy = orbCenter.y,
                    sizePx = 34f * s,
                    alpha = fade,
                )
            }

            // 11. Expanding Shockwaves
            for (sw in engine.shockwaves) {
                val alpha = (1f - sw.radius / sw.maxRadius).coerceIn(0.15f, 1f)
                val col = palette.boltPalette[sw.colorIndex % palette.boltPalette.size].copy(alpha = alpha)
                drawCircle(col, sw.radius * s, Offset(sw.x * sx, sw.y * sy), style = Stroke(3f * s))
            }

            // 12. Chromatic Collisions & Big Floating Entity Emojis (NO TEXT!)
            for (colNode in engine.collisions) {
                val fade = (colNode.life / colNode.maxLife).coerceIn(0f, 1f)
                drawChromaticCollision(colNode.x * sx, colNode.y * sy, colNode.intensity * fade, engine.time, s, palette)
                drawRandomEntity(emojiPaint, colNode.x * sx, colNode.y * sy, colNode.entity, engine.time, s, palette)
            }

            // 13. Flaming Falling Taco Meteors (HUGE Emojis!)
            for (m in engine.tacoMeteors) {
                val head = Offset(m.x * sx, m.y * sy)
                val tailOuter = Offset((m.x - m.vx * 0.085f) * sx, (m.y - 58f) * sy)
                val tailInner = Offset((m.x - m.vx * 0.05f) * sx, (m.y - 34f) * sy)
                drawLine(Color(0xFFFF6E1E), head, tailOuter, strokeWidth = 7.5f * s, cap = StrokeCap.Round)
                drawLine(Color(0xFFFFF078), head, tailInner, strokeWidth = 3.6f * s, cap = StrokeCap.Round)
                drawRandomEntity(emojiPaint, head.x, head.y, m.entity, engine.time, s, palette, sizeMultiplier = 1.22f)
            }

            // 14. Neon Fizz Pool (Tilt-Sloshed!) & Splash Droplets
            drawNeonFizzPool(engine, palette, sx, sy, s)
            for (d in engine.poolDroplets) {
                val col = palette.boltPalette[d.colorIndex % palette.boltPalette.size]
                drawCircle(col, 4.4f * s, Offset(d.x * sx, d.y * sy))
            }

            // 15. Third Eye & Psychic Rainbow Laser Beam
            drawThirdEye(engine, palette, sx, sy, s)

            // 16. Output Gate & Vibrating Slit
            drawOutputGate(engine, palette, sx, sy, s)

            // 17. Core Node & Anti-Entropy Pulse Ring
            val corePos = Offset(engine.coreX * sx, engine.coreY * sy)
            val coreR = (11f + engine.chaos * 10f) * s
            drawCircle(Color.White, coreR, corePos)
            drawCircle(palette.secondary, coreR + 5f * s, corePos, style = Stroke(2.4f * s))

            if (engine.antiEntropyPulse > 0f) {
                val pulseR = ((1f - engine.antiEntropyPulse) * 320f + 18f) * s
                drawCircle(
                    color = palette.accentGreen.copy(alpha = engine.antiEntropyPulse),
                    radius = pulseR,
                    center = Offset(engine.brainCx * sx, engine.brainCy * sy),
                    style = Stroke(3.2f * s),
                )
            }

            // 18. Bouncing Energy Orb & Craving Emoji Node (NO TEXT!)
            val pingCol = palette.boltPalette[engine.ping.colorIndex % palette.boltPalette.size]
            val pingPos = Offset(engine.ping.x * sx, engine.ping.y * sy)
            drawCircle(pingCol.copy(alpha = 0.3f), 16f * s, pingPos)
            drawCircle(pingCol, 10f * s, pingPos)
            drawCenteredEmoji(emojiPaint, "⚡", pingPos.x, pingPos.y, 20f * s)

            val cravPos = Offset(engine.craving.x * sx, engine.craving.y * sy)
            drawCircle(VoidObsidian.copy(alpha = 0.78f), 22f * s, cravPos)
            drawCircle(palette.tertiary, 22f * s, cravPos, style = Stroke(2.6f * s))
            drawCenteredEmoji(emojiPaint, cravingEmojiFor(engine.craving.label), cravPos.x, cravPos.y, 32f * s)

            // 19. Neon Yo-Yo Thought Catcher (Elastic String + Big 🪀!)
            drawNeonYoYo(emojiPaint, engine, palette, sx, sy, s)

            // 20. Crisp Floating Arcade Catch Score Popups (+100 / 🔥x3)
            for (pop in engine.scorePopups) {
                val fade = (pop.life / pop.maxLife).coerceIn(0f, 1f)
                val col = palette.boltPalette[pop.colorIndex % palette.boltPalette.size].copy(alpha = fade)
                drawCanvasLabel(labelPaint, pop.text, pop.x * sx, pop.y * sy, col, 18f * s)
            }
        }
    }
}

private fun DrawScope.drawBackdropAtmosphere(
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
) {
    val bgAlpha = if (engine.acidTrails) 0.55f else 1f
    val center = Offset(engine.brainCx * sx, engine.brainCy * sy)
    val glowRadius = (260f + engine.chaos * 140f + engine.latestSpectrum.overall * 130f) * sx
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                palette.primary.copy(alpha = (0.14f + engine.chaos * 0.08f) * bgAlpha),
                palette.secondary.copy(alpha = 0.06f * bgAlpha),
                VoidObsidian,
            ),
            center = center,
            radius = glowRadius.coerceAtLeast(100f),
        )
    )

    // Subtle animated chromatic scanline shimmer
    val scanShift = ((engine.time * 48f) % 28f) * sy
    val lineColor = palette.primary.copy(alpha = 0.045f + engine.chaos * 0.03f)
    var y = scanShift
    while (y < size.height) {
        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += 28f * sy
    }
}

private fun DrawScope.drawBackgroundSpirals(
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
) {
    val cx = engine.brainCx
    val cy = engine.brainCy
    val maxR = 300f
    for (sp in 0 until 6) {
        val dir = if (sp % 2 == 0) 1f else -1f
        val baseAngle = (2f * PI.toFloat() * sp) / 6f + engine.time * (0.45f + engine.chaos * 0.8f) * dir
        val col = palette.boltPalette[sp % palette.boltPalette.size].copy(alpha = 0.42f)
        val path = Path()
        for (step in 0 until 54) {
            val u = step / 53f
            val r = 12f + u * maxR
            val twist = baseAngle + u * (5.2f + engine.chaos * 3.6f)
            val px = (cx + cos(twist) * r) * sx
            val py = (cy + sin(twist) * r * 0.90f) * sy
            if (step == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, col, style = Stroke(width = 1.8f * s))
    }
}

private fun DrawScope.drawFftBrainHalo(
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
) {
    val bins = engine.latestSpectrum.haloBins
    if (bins.isEmpty()) return
    val cx = engine.brainCx
    val cy = engine.brainCy
    val rx = engine.brainRx + 14f
    val ry = engine.brainRy + 14f

    for (i in bins.indices) {
        val theta = (2f * PI.toFloat() * i) / bins.size + engine.time * 0.35f
        val energy = bins[i]
        val barLen = 10f + energy * 78f
        val x0 = (cx + cos(theta) * rx) * sx
        val y0 = (cy + sin(theta) * ry) * sy
        val x1 = (cx + cos(theta) * (rx + barLen)) * sx
        val y1 = (cy + sin(theta) * (ry + barLen)) * sy
        val col = palette.rainbow[i % palette.rainbow.size].copy(alpha = 0.45f + energy * 0.55f)
        drawLine(col, Offset(x0, y0), Offset(x1, y1), strokeWidth = (3.6f + energy * 3.5f) * s, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawBrainContour(
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
) {
    val cx = engine.brainCx
    val cy = engine.brainCy
    val rx = engine.brainRx
    val ry = engine.brainRy
    val audioPulse = 1f + engine.latestSpectrum.mid * 0.08f
    val steps = 84
    val path = Path()
    for (i in 0 until steps) {
        val theta = (2f * PI.toFloat() * i) / steps
        val c2 = cos(2f * theta)
        val lobePinch = 1f - 0.10f * c2 * c2
        val gyri = 1f + (0.045f + engine.chaos * 0.045f) * sin(9f * theta + engine.time * 2f) +
            0.025f * cos(15f * theta - engine.time * 1.4f)
        val x = (cx + cos(theta) * rx * lobePinch * gyri * audioPulse) * sx
        val y = (cy + sin(theta) * ry * lobePinch * gyri * audioPulse) * sy
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()

    val brainColor = if (engine.overdriveTimer > 0f) {
        palette.rainbow[(engine.frameIndex / 2) % palette.rainbow.size]
    } else {
        palette.brainStroke
    }
    drawPath(path, brainColor, style = Stroke(width = (if (engine.overdriveTimer > 0f) 3.4f else 2.2f) * s))
    drawLine(
        color = palette.umbraeGlow.copy(alpha = 0.55f),
        start = Offset((cx - rx * 0.72f) * sx, cy * sy),
        end = Offset((cx + rx * 0.72f) * sx, cy * sy),
        strokeWidth = 1.2f * s,
    )
}

private fun DrawScope.drawNeonYoYo(
    emojiPaint: android.graphics.Paint,
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
) {
    val yoyo = engine.yoyo
    val start = Offset(engine.coreX * sx, engine.coreY * sy)
    val end = Offset(yoyo.x * sx, yoyo.y * sy)

    // Elastic neon Yo-Yo string with dynamic velocity whip curve!
    val midX = (start.x + end.x) * 0.5f - (yoyo.vy * 0.045f) * sx
    val midY = (start.y + end.y) * 0.5f + (yoyo.vx * 0.045f) * sy
    val stringPath = Path().apply {
        moveTo(start.x, start.y)
        quadraticTo(midX, midY, end.x, end.y)
    }
    drawPath(
        path = stringPath,
        color = palette.primary.copy(alpha = 0.45f),
        style = Stroke(width = 5f * s, cap = StrokeCap.Round),
    )
    drawPath(
        path = stringPath,
        color = Color.White.copy(alpha = 0.92f),
        style = Stroke(width = 2f * s, cap = StrokeCap.Round),
    )

    // Motion glow trail behind the Yo-Yo
    val trail = yoyo.trail
    if (trail.size > 1) {
        for (i in trail.indices) {
            val pt = trail[i]
            val ratio = (i + 1).toFloat() / trail.size
            val col = if (yoyo.whipTimer > 0f) palette.tertiary else palette.secondary
            drawCircle(
                color = col.copy(alpha = ratio * 0.36f),
                radius = (8f + ratio * 14f) * s,
                center = Offset(pt.x * sx, pt.y * sy),
            )
        }
    }

    // Glowing aura + crisp big 🪀 emoji!
    val outerR = (if (yoyo.whipTimer > 0f) 27f else 23f) * s
    drawCircle(
        color = VoidObsidian.copy(alpha = 0.72f),
        radius = outerR,
        center = end,
    )
    drawCircle(
        color = if (yoyo.whipTimer > 0f) palette.tertiary else palette.primary,
        radius = outerR,
        center = end,
        style = Stroke(width = 2.8f * s),
    )
    drawCenteredEmoji(
        paint = emojiPaint,
        emoji = "🪀",
        cx = end.x,
        cy = end.y,
        sizePx = (if (yoyo.whipTimer > 0f) 42f else 36f) * s,
    )
}

private fun DrawScope.drawBoltPath(
    bolt: BoltPath,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
    alphaMult: Float,
) {
    if (bolt.points.size < 2) return
    val baseColor = when {
        bolt.isGold -> palette.tertiary
        bolt.isRainbow -> palette.rainbow[bolt.colorIndex % palette.rainbow.size]
        else -> palette.boltPalette[bolt.colorIndex % palette.boltPalette.size]
    }
    drawPolyline(bolt.points, baseColor.copy(alpha = (bolt.alpha * alphaMult).coerceIn(0f, 1f)), bolt.strokeWidth * s, sx, sy)
}

private fun DrawScope.drawPolyline(
    points: List<Offset>,
    color: Color,
    strokeWidth: Float,
    sx: Float,
    sy: Float,
) {
    val path = Path()
    for (i in points.indices) {
        val p = points[i]
        if (i == 0) path.moveTo(p.x * sx, p.y * sy) else path.lineTo(p.x * sx, p.y * sy)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawNeonFizzPool(
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
) {
    val left = 14f
    val width = (engine.gateX - 28f).coerceAtLeast(120f)
    val top = engine.poolTopY
    val h = engine.poolHeight
    val slope = engine.poolTiltSlope // Accelerometer slosh!

    // Pool container background
    drawRoundRect(
        color = palette.poolFill,
        topLeft = Offset(left * sx, top * sy),
        size = Size(width * sx, h * sy),
        cornerRadius = CornerRadius(12f * s),
    )

    // Tilted glowing liquid fill polygon inside the pool
    val leftWaterY = (top + 14f - slope).coerceIn(top + 4f, top + h - 10f)
    val rightWaterY = (top + 14f + slope).coerceIn(top + 4f, top + h - 10f)
    val liquidPath = Path().apply {
        moveTo((left + 3f) * sx, leftWaterY * sy)
        lineTo((left + width - 3f) * sx, rightWaterY * sy)
        lineTo((left + width - 3f) * sx, (top + h - 3f) * sy)
        lineTo((left + 3f) * sx, (top + h - 3f) * sy)
        close()
    }
    drawPath(liquidPath, palette.poolWave.copy(alpha = 0.22f))

    // Rising fizzy neon bubbles drifting slightly with phone tilt
    for (b in 0 until 10) {
        val drift = (b * 61f + engine.time * (26f + engine.currentTiltX * 35f))
        val bx = left + 12f + ((drift % (width - 24f)) + (width - 24f)) % (width - 24f)
        val by = top + h - 10f - ((engine.time * (24f + (b % 4) * 8f) + b * 17f) % (h - 20f))
        drawCircle(
            color = palette.poolWave.copy(alpha = 0.72f),
            radius = (2f + (b % 3)) * s,
            center = Offset(bx * sx, by * sy),
            style = Stroke(1.2f * s),
        )
    }

    // 4 animated sine waves following the accelerometer tilt slope
    for (w in 0 until 4) {
        val path = Path()
        val steps = 36
        for (i in 0..steps) {
            val u = i.toFloat() / steps
            val px = left + 8f + u * (width - 16f)
            val baseWaterY = leftWaterY + (rightWaterY - leftWaterY) * u + w * 11f
            val amp = (3f + engine.poolSplash * 9.5f) * (1f - w * 0.15f)
            val py = (baseWaterY + sin(px * 0.055f + engine.time * (4f + engine.poolSplash * 6f) + w) * amp)
                .coerceIn(top + 4f, top + h - 4f)
            if (i == 0) path.moveTo(px * sx, py * sy) else path.lineTo(px * sx, py * sy)
        }
        drawPath(path, palette.poolWave.copy(alpha = 0.9f - w * 0.16f), style = Stroke(2f * s))
    }

    // Neon pool border
    drawRoundRect(
        color = palette.poolBorder,
        topLeft = Offset(left * sx, top * sy),
        size = Size(width * sx, h * sy),
        cornerRadius = CornerRadius(12f * s),
        style = Stroke(2.2f * s),
    )
}

private fun DrawScope.drawThirdEye(
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
) {
    if (engine.thirdEyeOpen <= 0.05f) return
    val ex = engine.brainCx
    val ey = (engine.brainCy - engine.brainRy * 0.86f).coerceAtLeast(36f)
    val rx = 34f * engine.thirdEyeOpen + 10f
    val ry = 15f * engine.thirdEyeOpen + 5f

    // Rainbow psychic laser beam when wide open!
    if (engine.thirdEyeOpen > 0.86f) {
        val targetX = engine.gateX - 6f
        val targetY = engine.worldHeight * 0.45f + sin(engine.time * 7f) * (engine.worldHeight * 0.25f)
        for (idx in palette.rainbow.indices) {
            val off = (idx - 3) * 3.2f
            drawLine(
                color = palette.rainbow[idx],
                start = Offset(ex * sx, ey * sy),
                end = Offset(targetX * sx, (targetY + off) * sy),
                strokeWidth = max(1.2f, 4.2f - kotlin.math.abs(idx - 3)) * s,
            )
        }
        drawCircle(Color.White, (9f + 5f * sin(engine.time * 30f)) * s, Offset(targetX * sx, targetY * sy))
    }

    for (idx in palette.rainbow.indices) {
        val erx = rx + idx * 2f
        val ery = ry + idx * 1.1f
        drawOval(
            color = palette.rainbow[idx].copy(alpha = 0.78f),
            topLeft = Offset((ex - erx) * sx, (ey - ery) * sy),
            size = Size(erx * 2f * sx, ery * 2f * sy),
            style = Stroke(1.2f * s),
        )
    }
    drawOval(
        color = Color.White,
        topLeft = Offset((ex - rx) * sx, (ey - ry) * sy),
        size = Size(rx * 2f * sx, ry * 2f * sy),
        style = Stroke(2.2f * s),
    )

    val irisR = max(9f, 16f * engine.thirdEyeOpen)
    val lookX = sin(engine.time * 2.7f) * (rx * 0.25f)
    val irisCenter = Offset((ex + lookX) * sx, ey * sy)
    drawCircle(palette.secondary, irisR * s, irisCenter)
    drawCircle(palette.primary, max(4f, irisR - 5f) * s, irisCenter, style = Stroke(2f * s))
    drawCircle(Color.Black, max(3f, irisR * 0.5f) * s, irisCenter)
    drawCircle(Color.White, 2.2f * s, Offset(irisCenter.x - 3f * s, irisCenter.y - 3f * s))
}

private fun DrawScope.drawOutputGate(
    engine: ChaosSimulationEngine,
    palette: ChaosPalette,
    sx: Float,
    sy: Float,
    s: Float,
) {
    val gx = engine.gateX * sx
    val slitTop = (engine.slitCenterY - engine.slitHalf) * sy
    val slitBot = (engine.slitCenterY + engine.slitHalf) * sy
    val gateCol = if (engine.antiEntropyPulse > 0f || engine.overdriveTimer > 0f) Color.White else palette.primary

    drawLine(gateCol, Offset(gx, 12f * sy), Offset(gx, slitTop), strokeWidth = 3.8f * s)
    drawLine(gateCol, Offset(gx, slitBot), Offset(gx, (engine.worldHeight - 12f) * sy), strokeWidth = 3.8f * s)
    drawLine(palette.secondary, Offset(gx, slitTop), Offset(gx, slitBot), strokeWidth = 2.4f * s)
}
