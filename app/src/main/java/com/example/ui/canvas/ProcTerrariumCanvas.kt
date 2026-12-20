package com.example.ui.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.terrarium.TankCritter
import com.example.terrarium.TerrariumSimulationEngine
import com.example.ui.theme.ChaosPalette
import com.example.ui.theme.VoidObsidian
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun ProcTerrariumCanvas(
    engine: TerrariumSimulationEngine,
    frameTick: Long,
    palette: ChaosPalette,
    modifier: Modifier = Modifier,
) {
    val canvasCd = stringResource(R.string.cd_proc_terrarium_canvas)
    val emojiPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = 44f
        }
    }
    val wavePath = remember { Path() }
    val boltPath = remember { Path() }
    val tacoPath = remember { Path() }

    val inspected: TankCritter? = engine.inspectedId?.let { id ->
        engine.critters.firstOrNull { it.id == id }
    }

    Box(
        modifier = modifier
            .background(VoidObsidian)
            .onSizeChanged { size ->
                engine.setViewportSize(size.width.toFloat(), size.height.toFloat())
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = canvasCd }
                .testTag("proc_terrarium_canvas")
                .pointerInput(engine) {
                    detectTapGestures(
                        onTap = { pos ->
                            engine.onPointerDown(pos.x, pos.y)
                            engine.onPointerUp()
                        },
                    )
                }
                .pointerInput(engine) {
                    detectDragGestures(
                        onDragStart = { pos -> engine.onPointerDown(pos.x, pos.y) },
                        onDragEnd = { engine.onPointerUp() },
                        onDragCancel = { engine.onPointerUp() },
                        onDrag = { change, _ ->
                            change.consume()
                            engine.onPointerMove(change.position.x, change.position.y)
                        },
                    )
                },
        ) {
            val tick = frameTick
            if (tick < 0L) return@Canvas

            val w = size.width
            val h = size.height
            val padX = 20f
            val padTop = h * 0.045f
            val padBot = h * 0.025f
            val tankW = max(120f, w - padX * 2f)
            val tankH = max(120f, h - padTop - padBot)
            val tankBottom = padTop + tankH
            val corner = CornerRadius(32f, 32f)

            // Tank backdrop
            drawRoundRect(
                color = lerp(VoidObsidian, palette.poolFill, 0.24f),
                topLeft = Offset(padX, padTop),
                size = Size(tankW, tankH),
                cornerRadius = corner,
            )

            // Acid trail shimmer tint when enabled
            if (engine.acidTrails) {
                drawRoundRect(
                    color = palette.accentGreen.copy(alpha = 0.06f),
                    topLeft = Offset(padX, padTop),
                    size = Size(tankW, tankH),
                    cornerRadius = corner,
                )
            }

            // Per-core CPU neon pillars in the background
            val cores = engine.telemetry.cpuCoresPct
            if (cores.isNotEmpty()) {
                val colW = (tankW - 36f) / cores.size
                for (i in cores.indices) {
                    val pct = cores[i].coerceIn(0f, 100f)
                    val barH = max(12f, (pct / 100f) * (tankH * 0.56f))
                    val bx = padX + 18f + i * colW
                    val by = tankBottom - barH - 6f
                    val col = if (pct > 70f) palette.secondary else palette.primary
                    drawRect(
                        color = col.copy(alpha = 0.11f),
                        topLeft = Offset(bx + 4f, by),
                        size = Size(max(6f, colW - 8f), barH),
                    )
                    drawLine(
                        color = col.copy(alpha = 0.72f),
                        start = Offset(bx + 4f, by),
                        end = Offset(bx + max(6f, colW - 8f) + 4f, by),
                        strokeWidth = 3f,
                    )
                }
            }

            // Network RX/TX packet streaks across the canopy
            for (pkt in engine.packets) {
                val col = if (pkt.isTx) palette.secondary else palette.accentGreen
                val tail = if (pkt.vx > 0f) -38f else 38f
                drawLine(
                    color = col.copy(alpha = 0.8f),
                    start = Offset(pkt.x, pkt.y),
                    end = Offset(pkt.x + tail, pkt.y),
                    strokeWidth = pkt.size,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = Color.White,
                    radius = pkt.size * 0.72f,
                    center = Offset(pkt.x, pkt.y),
                )
            }

            // Sloshing RAM Fizz Pool
            val waterY = engine.waterY
            val amp = engine.waveAmplitude
            val cpuNorm = (engine.telemetry.cpuTotalPct / 100f).coerceIn(0f, 1f)
            val tiltSlope = engine.currentTiltX * 48f
            val steps = 28
            wavePath.reset()
            wavePath.moveTo(padX + 4f, tankBottom - 4f)
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val wx = padX + 4f + t * (tankW - 8f)
                val wy = (waterY +
                    (t - 0.5f) * tiltSlope +
                    sin(t * 9.5f + engine.simTime * (2.5f + cpuNorm * 5f)) * amp +
                    cos(t * 16f - engine.simTime * 3.8f) * (amp * 0.4f))
                    .coerceIn(padTop + 30f, tankBottom - 10f)
                wavePath.lineTo(wx, wy)
            }
            wavePath.lineTo(padX + tankW - 4f, tankBottom - 4f)
            wavePath.close()
            drawPath(path = wavePath, color = palette.poolFill.copy(alpha = 0.72f))

            // Crest line highlight
            wavePath.reset()
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val wx = padX + 4f + t * (tankW - 8f)
                val wy = (waterY +
                    (t - 0.5f) * tiltSlope +
                    sin(t * 9.5f + engine.simTime * (2.5f + cpuNorm * 5f)) * amp +
                    cos(t * 16f - engine.simTime * 3.8f) * (amp * 0.4f))
                    .coerceIn(padTop + 30f, tankBottom - 10f)
                if (i == 0) wavePath.moveTo(wx, wy) else wavePath.lineTo(wx, wy)
            }
            drawPath(
                path = wavePath,
                color = palette.poolWave,
                style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // Fizz bubbles inside the RAM pool
            for (b in engine.bubbles) {
                drawCircle(
                    color = palette.poolWave.copy(alpha = 0.65f),
                    radius = b.r,
                    center = Offset(b.x, b.y),
                    style = Stroke(width = 2f),
                )
            }

            // Lightning arcs between active critters
            for (bolt in engine.bolts) {
                if (bolt.points.size < 2) continue
                boltPath.reset()
                boltPath.moveTo(bolt.points[0].first, bolt.points[0].second)
                for (i in 1 until bolt.points.size) {
                    boltPath.lineTo(bolt.points[i].first, bolt.points[i].second)
                }
                val col = palette.boltPalette[bolt.colorSlot % palette.boltPalette.size]
                drawPath(
                    path = boltPath,
                    color = col.copy(alpha = 0.9f),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = boltPath,
                    color = Color.White.copy(alpha = 0.85f),
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            // Falling neon taco / packet triangles
            for (tc in engine.tacos) {
                tacoPath.reset()
                for (k in 0..2) {
                    val ang = tc.rot + k * (PI.toFloat() * 2f / 3f)
                    val px = tc.x + cos(ang) * 18f
                    val py = tc.y + sin(ang) * 18f
                    if (k == 0) tacoPath.moveTo(px, py) else tacoPath.lineTo(px, py)
                }
                tacoPath.close()
                drawPath(tacoPath, color = palette.tertiary.copy(alpha = 0.92f))
                drawPath(tacoPath, color = Color.White, style = Stroke(width = 2f))
            }

            // Roaming live thread / process critters
            for (c in engine.critters) {
                val baseColor = when (c.stateCode) {
                    "Z" -> Color(0xFF6EFF5A)
                    "R" -> palette.secondary
                    "B", "D" -> palette.tertiary
                    else -> palette.boltPalette[c.colorSlot % palette.boltPalette.size]
                }
                val col = if (c.flash > 0.08f) lerp(baseColor, Color.White, c.flash.coerceIn(0f, 1f)) else baseColor
                val pulse = 1f + sin(c.phase * 1.4f) * (if (c.stateCode == "R") 0.08f else 0.035f)
                val r = c.radius * pulse

                // Acid trail echo circles when enabled
                if (engine.acidTrails) {
                    drawCircle(
                        color = col.copy(alpha = 0.22f),
                        radius = r * 0.92f,
                        center = Offset(c.x - c.vx * 0.045f, c.y - c.vy * 0.045f),
                    )
                    drawCircle(
                        color = col.copy(alpha = 0.11f),
                        radius = r * 0.78f,
                        center = Offset(c.x - c.vx * 0.09f, c.y - c.vy * 0.09f),
                    )
                }

                // Wobbly bio-electric tentacles scaled by priority / thread count
                val nTent = (ln(c.priorityOrThreads.toFloat() + 1f) * 2.2f).toInt().coerceIn(3, 6)
                for (k in 0 until nTent) {
                    val ang = c.phase * 0.45f + k * (PI.toFloat() * 2f / nTent)
                    val wobble = sin(c.phase + k) * 0.45f
                    drawLine(
                        color = col.copy(alpha = 0.85f),
                        start = Offset(c.x + cos(ang) * (r * 0.75f), c.y + sin(ang) * (r * 0.75f)),
                        end = Offset(
                            c.x + cos(ang + wobble) * (r + 14f),
                            c.y + sin(ang + wobble) * (r + 14f),
                        ),
                        strokeWidth = 3.2f,
                        cap = StrokeCap.Round,
                    )
                }

                // Body + glow ring
                drawCircle(
                    color = VoidObsidian,
                    radius = r,
                    center = Offset(c.x, c.y),
                )
                drawCircle(
                    color = col.copy(alpha = 0.55f),
                    radius = r * 0.56f,
                    center = Offset(c.x, c.y),
                )
                drawCircle(
                    color = col,
                    radius = r,
                    center = Offset(c.x, c.y),
                    style = Stroke(width = if (c.stateCode == "R") 4.5f else 3f),
                )

                // Googly eyes glancing in velocity direction
                val vmag = max(1f, hypot(c.vx, c.vy))
                val lx = (c.vx / vmag) * (r * 0.16f)
                val ly = (c.vy / vmag) * (r * 0.16f)
                val eyeSep = r * 0.30f
                val eyeR = max(4f, r * 0.18f)
                for (side in -1..1 step 2) {
                    val ex = c.x + eyeSep * side + lx
                    val ey = c.y - r * 0.1f + ly
                    drawCircle(color = Color.White, radius = eyeR, center = Offset(ex, ey))
                    drawCircle(
                        color = Color(0xFF0A0C16),
                        radius = eyeR * 0.5f,
                        center = Offset(ex + lx * 0.35f, ey + ly * 0.35f),
                    )
                }

                if (c.id == engine.inspectedId) {
                    drawCircle(
                        color = Color.White,
                        radius = r + 10f,
                        center = Offset(c.x, c.y),
                        style = Stroke(width = 3f),
                    )
                }
            }

            // Splash droplets
            for (d in engine.drops) {
                val col = palette.boltPalette[d.colorSlot % palette.boltPalette.size]
                drawCircle(
                    color = col,
                    radius = d.r,
                    center = Offset(d.x, d.y),
                )
            }

            // Neon Yo-Yo tether & glowing Yo-Yo
            val anchor = Offset(w * 0.5f, padTop + 10f)
            val yoyoPos = Offset(engine.yoyoX, engine.yoyoY)
            drawLine(
                color = if (engine.yoyoHuntActive) palette.tertiary else palette.primary,
                start = anchor,
                end = yoyoPos,
                strokeWidth = if (engine.yoyoHuntActive) 4f else 2.6f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = (if (engine.yoyoHuntActive) palette.tertiary else palette.primary).copy(alpha = 0.25f),
                radius = 30f,
                center = yoyoPos,
            )
            drawContext.canvas.nativeCanvas.apply {
                val fm = emojiPaint.fontMetrics
                val baseY = yoyoPos.y - (fm.ascent + fm.descent) * 0.5f
                drawText("🪀", yoyoPos.x, baseY, emojiPaint)
            }

            // Glowing outer glass terrarium frame
            drawRoundRect(
                color = if (engine.overdriveTimer > 0f) palette.secondary else palette.poolBorder,
                topLeft = Offset(padX, padTop),
                size = Size(tankW, tankH),
                cornerRadius = corner,
                style = Stroke(width = 4.5f),
            )
        }

        // Top-right telemetry source badge
        Surface(
            color = VoidObsidian.copy(alpha = 0.82f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.65f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 22.dp),
        ) {
            val tel = engine.telemetry
            Text(
                text = stringResource(
                    R.string.tank_source_badge,
                    tel.cpuSource,
                    tel.entitySource,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = palette.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        // Pinned live entity inspector card (tap any critter)
        AnimatedVisibility(
            visible = inspected != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 18.dp, start = 22.dp),
        ) {
            inspected?.let { c ->
                Surface(
                    color = VoidObsidian.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.8.dp, palette.secondary),
                    modifier = Modifier.testTag("tank_inspector_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 8.dp, end = 2.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(
                                    if (c.isProcess) R.string.tank_inspect_pid else R.string.tank_inspect_tid,
                                    c.id,
                                    c.stateLabel,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.tertiary,
                            )
                            Text(
                                text = c.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                            )
                            Text(
                                text = stringResource(
                                    if (c.isProcess) R.string.tank_inspect_proc_metrics else R.string.tank_inspect_thread_metrics,
                                    c.activityScore,
                                    c.memoryMb,
                                    c.priorityOrThreads,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primary,
                            )
                        }
                        IconButton(
                            onClick = engine::clearInspection,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_inspector_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_close_inspector),
                                tint = palette.secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
