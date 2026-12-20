package com.example.terrarium

import com.example.audio.AudioSpectrumSnapshot
import com.example.audio.SynthSfx
import com.example.simulation.AudioBandGains
import com.example.simulation.ChaosEventCallbacks
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class TankCritter(
    val id: Long,
    var name: String,
    var stateCode: String,
    var stateLabel: String,
    var activityScore: Float,
    var memoryMb: Float,
    var priorityOrThreads: Int,
    var isProcess: Boolean,
    var isSelf: Boolean,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float,
    var phase: Float,
    val colorSlot: Int,
    var flash: Float = 0f,
    var beingDragged: Boolean = false,
)

class TankPacket(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val isTx: Boolean,
    var life: Float,
    val size: Float,
)

class TankBubble(
    var x: Float,
    var y: Float,
    val r: Float,
    val vy: Float,
    var wobble: Float,
)

class TankDrop(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val r: Float,
    var life: Float,
    val colorSlot: Int,
)

class TankTaco(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var rot: Float,
    val vrot: Float,
    var life: Float,
)

class TankBolt(
    val points: List<Pair<Float, Float>>,
    val colorSlot: Int,
    var life: Float,
)

/**
 * Lightweight 60 FPS neon terrarium physics tuned for smooth frame pacing
 * on older/mid-range Android devices like the Samsung Galaxy S9 (API 26–29).
 */
class TerrariumSimulationEngine(
    private val callbacks: ChaosEventCallbacks,
) {
    var width: Float = 1080f
    var height: Float = 1400f

    var simTime: Float = 0f
    var telemetry: LiveSystemTelemetry = LiveSystemTelemetry()
        private set

    var overdriveTimer: Float = 0f
    var tacoRainTimer: Float = 0f
    var isFrozen: Boolean = false
    var acidTrails: Boolean = false
    var tiltEnabled: Boolean = true
    var currentTiltX: Float = 0f
    var yoyoHuntActive: Boolean = false
    var showLabels: Boolean = true

    var bonkCount: Int = 0
        private set
    var inspectedId: Long? = null
        private set

    // Elastic Neon Yo-Yo physics
    var yoyoX: Float = 540f
        private set
    var yoyoY: Float = 220f
        private set
    private var yoyoVx: Float = 0f
    private var yoyoVy: Float = 0f

    // Collections kept bounded for low GC pressure on Galaxy S9
    val critters = ArrayList<TankCritter>(28)
    val packets = ArrayList<TankPacket>(28)
    val bubbles = ArrayList<TankBubble>(44)
    val drops = ArrayList<TankDrop>(42)
    val tacos = ArrayList<TankTaco>(24)
    val bolts = ArrayList<TankBolt>(18)
    val meepHistory = ArrayDeque<Float>(96)

    private var draggedId: Long? = null
    private var lastTouchX: Float = 0f
    private var lastTouchY: Float = 0f
    private var seeded = false
    private var prevBonkCooldown = 0f
    private var audioBass = 0f
    private var audioMid = 0f
    private var audioTreble = 0f
    private var packetSpawnAccum = 0f

    val waterY: Float
        get() {
            val padTop = height * 0.05f
            val padBot = height * 0.03f
            val tankH = max(120f, height - padTop - padBot)
            val ramNorm = (telemetry.ramPct / 100f).coerceIn(0f, 1f)
            val audioBoost = audioBass * 0.06f
            val fillFrac = (0.17f + ramNorm * 0.36f + audioBoost).coerceIn(0.14f, 0.58f)
            return height - padBot - tankH * fillFrac
        }

    val waveAmplitude: Float
        get() {
            val cpuNorm = (telemetry.cpuTotalPct / 100f).coerceIn(0f, 1f)
            return 7f + cpuNorm * 18f + audioBass * 18f + (if (overdriveTimer > 0f) 14f else 0f)
        }

    fun setViewportSize(w: Float, h: Float) {
        if (w <= 40f || h <= 40f) return
        width = w
        height = h
        if (!seeded) {
            seeded = true
            yoyoX = w * 0.5f
            yoyoY = h * 0.24f
            repeat(22) {
                bubbles.add(
                    TankBubble(
                        x = Random.nextFloat() * (w - 40f) + 20f,
                        y = h - Random.nextFloat() * (h * 0.35f),
                        r = 3f + Random.nextFloat() * 7f,
                        vy = 32f + Random.nextFloat() * 78f,
                        wobble = Random.nextFloat() * 6.28f,
                    )
                )
            }
        }
    }

    fun applyTelemetry(next: LiveSystemTelemetry) {
        telemetry = next
        val w = max(200f, width)
        val h = max(200f, height)
        val aliveIds = HashSet<Long>(next.entities.size * 2)

        next.entities.forEachIndexed { idx, info ->
            aliveIds.add(info.id)
            val targetR = (22f + sqrt(max(0.5f, info.memoryMb)) * 2.1f + info.priorityOrThreads * 0.9f)
                .coerceIn(22f, 52f) * (min(w, h) / 720f).coerceIn(0.78f, 1.32f)

            val existing = critters.firstOrNull { it.id == info.id }
            if (existing != null) {
                existing.name = info.name
                existing.stateCode = info.stateCode
                existing.stateLabel = info.stateLabel
                existing.activityScore = info.activityScore
                existing.memoryMb = info.memoryMb
                existing.priorityOrThreads = info.priorityOrThreads
                existing.isProcess = info.isProcess
                existing.isSelf = info.isSelf
                existing.radius += (targetR - existing.radius) * 0.28f
            } else if (critters.size < 26) {
                val angle = Random.nextFloat() * (PI.toFloat() * 2f)
                val speed = 42f + info.activityScore * 1.4f
                critters.add(
                    TankCritter(
                        id = info.id,
                        name = info.name,
                        stateCode = info.stateCode,
                        stateLabel = info.stateLabel,
                        activityScore = info.activityScore,
                        memoryMb = info.memoryMb,
                        priorityOrThreads = info.priorityOrThreads,
                        isProcess = info.isProcess,
                        isSelf = info.isSelf,
                        x = 60f + Random.nextFloat() * max(60f, w - 120f),
                        y = 70f + Random.nextFloat() * max(60f, h * 0.58f),
                        vx = cos(angle) * speed,
                        vy = sin(angle) * speed,
                        radius = targetR,
                        phase = Random.nextFloat() * 6.28f,
                        colorSlot = idx % 6,
                        flash = 1f,
                    )
                )
            }
        }
        critters.removeAll { it.id !in aliveIds && it.id != draggedId }
        if (inspectedId != null && critters.none { it.id == inspectedId }) {
            inspectedId = null
        }

        // Spawn live RX/TX network data packet streaks across the top canopy
        val rxCount = min(6, (next.netRxKbps / 12f).toInt() + if (next.netRxKbps > 0.5f) 1 else 0)
        val txCount = min(6, (next.netTxKbps / 12f).toInt() + if (next.netTxKbps > 0.5f) 1 else 0)
        repeat(rxCount) { spawnPacket(isTx = false) }
        repeat(txCount) { spawnPacket(isTx = true) }
    }

    private fun spawnPacket(isTx: Boolean) {
        if (packets.size >= 28) return
        val y = height * 0.08f + Random.nextFloat() * (height * 0.16f)
        val spd = 290f + Random.nextFloat() * 340f
        packets.add(
            TankPacket(
                x = if (isTx) width - 20f else 20f,
                y = y,
                vx = if (isTx) -spd else spd,
                vy = (Random.nextFloat() - 0.5f) * 32f,
                isTx = isTx,
                life = 2.0f,
                size = 3.5f + Random.nextFloat() * 4.5f,
            )
        )
    }

    fun step(
        rawDt: Float,
        spectrum: AudioSpectrumSnapshot,
        tiltX: Float,
        gains: AudioBandGains,
    ) {
        val dt = rawDt.coerceIn(0.001f, 0.045f)
        simTime += dt
        overdriveTimer = max(0f, overdriveTimer - dt)
        tacoRainTimer = max(0f, tacoRainTimer - dt)
        prevBonkCooldown = max(0f, prevBonkCooldown - dt)

        audioBass = (spectrum.bass * gains.bassToPoolGain).coerceIn(0f, 1.5f)
        audioMid = (spectrum.mid * gains.midToChaosGain).coerceIn(0f, 1.5f)
        audioTreble = (spectrum.treble * gains.trebleToLightningGain).coerceIn(0f, 1.5f)
        currentTiltX = if (tiltEnabled) tiltX * gains.tiltStrength else 0f

        val cpuNorm = (telemetry.cpuTotalPct / 100f).coerceIn(0f, 1f)
        val ramNorm = (telemetry.ramPct / 100f).coerceIn(0f, 1f)
        val chaos = (0.20f + cpuNorm * 0.9f + audioMid * 0.55f + if (overdriveTimer > 0f) 0.7f else 0f)

        // Update MEEP=FLUX oscilloscope history from live CPU/RAM + audio
        val meep = sin(simTime * (3.8f + cpuNorm * 14f)) * (1.1f + cpuNorm * 3.1f + audioMid * 1.4f) +
            cos(simTime * (2.2f + ramNorm * 6f)) * (0.6f + ramNorm * 1.6f) +
            (if (overdriveTimer > 0f) (Random.nextFloat() - 0.5f) * 2.2f else 0f)
        meepHistory.addLast(meep)
        while (meepHistory.size > 96) meepHistory.removeFirst()

        // Ambient heartbeat packet so canopy feels alive even when idle
        packetSpawnAccum += dt
        if (packetSpawnAccum >= 1.25f) {
            packetSpawnAccum = 0f
            if (telemetry.netRxKbps < 0.5f && telemetry.netTxKbps < 0.5f && Random.nextFloat() < 0.35f) {
                spawnPacket(Random.nextBoolean())
            }
        }

        val left = 22f
        val right = max(120f, width - 22f)
        val top = height * 0.05f
        val bottom = max(160f, height - height * 0.03f)
        val water = waterY

        // Rain tacos/packets
        if (tacoRainTimer > 0f && tacos.size < 24 && Random.nextFloat() < 0.38f) {
            tacos.add(
                TankTaco(
                    x = left + 20f + Random.nextFloat() * max(40f, right - left - 40f),
                    y = top + 12f,
                    vx = (Random.nextFloat() - 0.5f) * 90f + currentTiltX * 140f,
                    vy = 140f + Random.nextFloat() * 140f,
                    rot = Random.nextFloat() * 6.28f,
                    vrot = (Random.nextFloat() - 0.5f) * 10f,
                    life = 5.0f,
                )
            )
        }

        // Update critters
        if (!isFrozen) {
            for (c in critters) {
                val activeBoost = when (c.stateCode) {
                    "R" -> 2.1f
                    "B", "D" -> 1.3f
                    "Z" -> 0.9f
                    else -> 0.65f
                }
                c.phase += dt * (2.6f + activeBoost * 2.2f + audioMid * 3.0f)
                c.flash = max(0f, c.flash - dt * 2.4f)
                if (c.beingDragged) continue

                when (c.stateCode) {
                    "R" -> {
                        c.vx += (Random.nextFloat() - 0.5f) * 440f * dt * (0.8f + chaos * 0.5f)
                        c.vy += (Random.nextFloat() - 0.5f) * 440f * dt * (0.8f + chaos * 0.5f)
                    }
                    "B", "D" -> {
                        c.vy += 85f * dt
                        c.vx += sin(c.phase) * 55f * dt
                    }
                    "Z" -> {
                        c.vx += (Random.nextFloat() - 0.5f) * 120f * dt
                        c.vy += sin(c.phase * 2.1f) * 110f * dt
                    }
                    else -> {
                        c.vx += sin(c.phase * 0.8f) * 52f * dt
                        c.vy += cos(c.phase * 0.9f) * 44f * dt
                    }
                }

                // Phone tilt nudges every critter slightly
                c.vx += currentTiltX * 195f * dt

                // RAM Fizz Pool buoyancy + splash!
                if (c.y + c.radius > water) {
                    val depth = (c.y + c.radius) - water
                    c.vy -= depth * 2.8f * dt
                    c.vx *= 0.985f
                    c.vy *= 0.972f
                    if (kotlin.math.abs(c.vy) > 130f && Random.nextFloat() < 0.08f) {
                        spawnSplash(c.x, water, 5, c.colorSlot)
                    }
                }

                val maxSpd = 80f + c.activityScore * 2.9f + (if (overdriveTimer > 0f) 180f else 0f)
                val spd = hypot(c.vx, c.vy)
                if (spd > maxSpd) {
                    val s = maxSpd / spd
                    c.vx *= s
                    c.vy *= s
                } else if (spd < 24f) {
                    val ang = Random.nextFloat() * 6.28f
                    c.vx += cos(ang) * 32f
                    c.vy += sin(ang) * 32f
                }

                c.x += c.vx * dt
                c.y += c.vy * dt

                if (c.x - c.radius < left + 6f) {
                    c.x = left + 6f + c.radius
                    c.vx = kotlin.math.abs(c.vx) * 0.9f
                } else if (c.x + c.radius > right - 6f) {
                    c.x = right - 6f - c.radius
                    c.vx = -kotlin.math.abs(c.vx) * 0.9f
                }
                if (c.y - c.radius < top + 8f) {
                    c.y = top + 8f + c.radius
                    c.vy = kotlin.math.abs(c.vy) * 0.88f
                } else if (c.y + c.radius > bottom - 8f) {
                    c.y = bottom - 8f - c.radius
                    c.vy = -kotlin.math.abs(c.vy) * 0.85f
                }
            }

            // Soft pairwise collision bounce
            for (i in 0 until critters.size) {
                val a = critters[i]
                for (j in i + 1 until critters.size) {
                    val b = critters[j]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val d = hypot(dx, dy)
                    val minD = a.radius + b.radius + 6f
                    if (d in 0.1f..minD) {
                        val nx = dx / d
                        val ny = dy / d
                        val push = (minD - d) * 0.35f
                        if (!a.beingDragged) {
                            a.x -= nx * push
                            a.y -= ny * push
                        }
                        if (!b.beingDragged) {
                            b.x += nx * push
                            b.y += ny * push
                        }
                    }
                }
            }
        }

        // Fractal lightning arcs between hyperactive siblings
        val boltProb = 0.025f + cpuNorm * 0.14f + audioTreble * 0.18f + (if (overdriveTimer > 0f) 0.25f else 0f)
        if (critters.size >= 2 && bolts.size < 18 && Random.nextFloat() < boltProb) {
            val a = critters[Random.nextInt(critters.size)]
            val b = critters.filter { it.id != a.id }.minByOrNull { hypot(it.x - a.x, it.y - a.y) }
            if (b != null && hypot(b.x - a.x, b.y - a.y) < min(width, height) * 0.62f) {
                bolts.add(makeBolt(a.x, a.y, b.x, b.y, Random.nextInt(6), 0.16f))
                a.flash = min(1f, a.flash + 0.55f)
            }
        }

        // Neon Yo-Yo hunting the hottest RUNNABLE/CPU entity
        val anchorX = width * 0.5f
        val anchorY = top + 12f
        val targetX: Float
        val targetY: Float
        if (yoyoHuntActive && critters.isNotEmpty()) {
            val hottest = critters.maxByOrNull {
                it.activityScore + (if (it.stateCode == "R") 25f else 0f)
            }!!
            targetX = hottest.x
            targetY = hottest.y
            if (prevBonkCooldown <= 0f && hypot(yoyoX - hottest.x, yoyoY - hottest.y) < hottest.radius + 24f) {
                bonkCount++
                prevBonkCooldown = 0.34f
                hottest.flash = 1f
                val ang = atan2(hottest.y - yoyoY, hottest.x - yoyoX)
                hottest.vx += cos(ang) * 380f
                hottest.vy += sin(ang) * 380f
                spawnSplash(hottest.x, hottest.y, 8, 2)
                bolts.add(makeBolt(yoyoX, yoyoY, hottest.x, hottest.y, 2, 0.14f))
                callbacks.onPlaySfx(SynthSfx.CATCH)
                callbacks.onHapticPulse(false)
            }
        } else {
            targetX = anchorX + sin(simTime * 1.45f) * (width * 0.24f) + currentTiltX * 90f
            targetY = anchorY + height * 0.17f + cos(simTime * 2.1f) * 36f
        }
        val k = if (yoyoHuntActive) 13.5f else 5.2f
        yoyoVx += (targetX - yoyoX) * k * dt
        yoyoVy += (targetY - yoyoY) * k * dt
        yoyoVx *= 0.89f
        yoyoVy *= 0.89f
        yoyoX += yoyoVx * dt
        yoyoY += yoyoVy * dt

        // Update packets, bubbles, drops, tacos, bolts
        val pIter = packets.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= dt
            if (p.life <= 0f || p.x < left - 30f || p.x > right + 30f) pIter.remove()
        }

        if (bubbles.size < 44 && Random.nextFloat() < 0.08f + ramNorm * 0.35f + audioBass * 0.4f) {
            bubbles.add(
                TankBubble(
                    x = left + 16f + Random.nextFloat() * max(40f, right - left - 32f),
                    y = bottom - 8f,
                    r = 2.8f + Random.nextFloat() * 7f,
                    vy = 36f + Random.nextFloat() * (75f + cpuNorm * 70f),
                    wobble = Random.nextFloat() * 6.28f,
                )
            )
        }
        val bIter = bubbles.iterator()
        while (bIter.hasNext()) {
            val b = bIter.next()
            b.y -= b.vy * dt
            b.wobble += dt * 4.2f
            b.x += sin(b.wobble) * 20f * dt
            if (b.y < water) bIter.remove()
        }

        val dIter = drops.iterator()
        while (dIter.hasNext()) {
            val d = dIter.next()
            d.vy += 640f * dt
            d.vx += currentTiltX * 140f * dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.life -= dt
            if (d.life <= 0f || d.y > bottom) dIter.remove()
        }

        val tIter = tacos.iterator()
        while (tIter.hasNext()) {
            val t = tIter.next()
            t.vy += 420f * dt
            t.vx += currentTiltX * 190f * dt
            t.x += t.vx * dt
            t.y += t.vy * dt
            t.rot += t.vrot * dt
            t.life -= dt
            if (kotlin.math.abs(t.y - water) < 18f && t.vy > 70f) {
                spawnSplash(t.x, water, 6, 2)
                t.vy *= -0.34f
            }
            if (t.life <= 0f || t.y > bottom + 40f) tIter.remove()
        }

        val boltIter = bolts.iterator()
        while (boltIter.hasNext()) {
            val b = boltIter.next()
            b.life -= dt
            if (b.life <= 0f) boltIter.remove()
        }
    }

    private fun makeBolt(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        colorSlot: Int,
        life: Float,
    ): TankBolt {
        val segs = 6
        val dx = x2 - x1
        val dy = y2 - y1
        val dist = max(1f, hypot(dx, dy))
        val nx = -dy / dist
        val ny = dx / dist
        val pts = ArrayList<Pair<Float, Float>>(segs + 1)
        pts.add(x1 to y1)
        for (i in 1 until segs) {
            val t = i / segs.toFloat()
            val off = (Random.nextFloat() - 0.5f) * 34f
            pts.add((x1 + dx * t + nx * off) to (y1 + dy * t + ny * off))
        }
        pts.add(x2 to y2)
        return TankBolt(pts, colorSlot, life)
    }

    private fun spawnSplash(x: Float, y: Float, count: Int, colorSlot: Int) {
        repeat(count) {
            if (drops.size >= 42) return
            drops.add(
                TankDrop(
                    x = x + (Random.nextFloat() - 0.5f) * 18f,
                    y = y,
                    vx = (Random.nextFloat() - 0.5f) * 190f,
                    vy = -120f - Random.nextFloat() * 220f,
                    r = 3f + Random.nextFloat() * 5.5f,
                    life = 0.45f + Random.nextFloat() * 0.55f,
                    colorSlot = colorSlot,
                )
            )
        }
    }

    // ---- Gestures & Deck Actions ----

    fun onPointerDown(x: Float, y: Float) {
        lastTouchX = x
        lastTouchY = y
        val hit = critters.asReversed().firstOrNull { hypot(x - it.x, y - it.y) <= it.radius + 18f }
        if (hit != null) {
            draggedId = hit.id
            inspectedId = hit.id
            hit.beingDragged = true
            hit.flash = 1f
            callbacks.onPlaySfx(SynthSfx.BOING)
            callbacks.onHapticPulse(false)
        } else {
            inspectedId = null
            dropTacoAt(x, y)
        }
    }

    fun onPointerMove(x: Float, y: Float) {
        val id = draggedId
        if (id != null) {
            val c = critters.firstOrNull { it.id == id }
            if (c != null) {
                c.x = x
                c.y = y
                c.vx = (x - lastTouchX) * 28f
                c.vy = (y - lastTouchY) * 28f
            }
        }
        lastTouchX = x
        lastTouchY = y
    }

    fun onPointerUp() {
        val id = draggedId
        if (id != null) {
            critters.firstOrNull { it.id == id }?.beingDragged = false
        }
        draggedId = null
    }

    fun clearInspection() {
        inspectedId = null
    }

    fun triggerOverdrive() {
        overdriveTimer = 3.2f
        callbacks.onPlaySfx(SynthSfx.OVERDRIVE)
        callbacks.onHapticPulse(true)
    }

    fun triggerTacoRain() {
        tacoRainTimer = 3.8f
        callbacks.onPlaySfx(SynthSfx.TACO_RAIN)
        callbacks.onHapticPulse(true)
    }

    fun dropTacoAt(x: Float = width * (0.2f + Random.nextFloat() * 0.6f), y: Float = height * 0.14f) {
        if (tacos.size < 24) {
            tacos.add(
                TankTaco(
                    x = x,
                    y = y,
                    vx = (Random.nextFloat() - 0.5f) * 140f,
                    vy = -120f + Random.nextFloat() * 90f,
                    rot = Random.nextFloat() * 6.28f,
                    vrot = (Random.nextFloat() - 0.5f) * 12f,
                    life = 5.5f,
                )
            )
        }
        spawnSplash(x, y, 6, 0)
        callbacks.onPlaySfx(SynthSfx.SPLASH)
    }

    fun whipYoYo() {
        yoyoHuntActive = !yoyoHuntActive
        callbacks.onPlaySfx(SynthSfx.YOYO_WHIP)
        callbacks.onHapticPulse(false)
    }

    fun toggleFreeze() {
        isFrozen = !isFrozen
        callbacks.onPlaySfx(SynthSfx.FREEZE)
        callbacks.onHapticPulse(false)
    }
}
