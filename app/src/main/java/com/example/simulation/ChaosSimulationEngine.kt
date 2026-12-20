package com.example.simulation

import androidx.compose.ui.geometry.Offset
import com.example.audio.AudioSpectrumSnapshot
import com.example.audio.SynthSfx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real-time 60 FPS Chaos Brain simulation engine for Cluster Flux.
 * Features the Neon Yo-Yo thought-catching arcade goal alongside MEEP=FLUX math,
 * live FFT audio reactivity, tilt physics, and Taco Meteor Rain.
 */
class ChaosSimulationEngine(
    private val callbacks: ChaosEventCallbacks,
) {
    var worldWidth: Float = 720f
        private set
    var worldHeight: Float = 860f
        private set

    // Slightly wider right capture zone so catching Escaped Thoughts with the Yo-Yo feels super fun!
    val gateX: Float get() = worldWidth * 0.72f
    val poolHeight: Float get() = 68f
    val poolTopY: Float get() = (worldHeight - poolHeight - 14f).coerceAtLeast(180f)
    val brainCx: Float get() = worldWidth * 0.36f
    val brainCy: Float get() = worldHeight * 0.45f
    val brainRx: Float get() = min(worldWidth * 0.25f, 195f)
    val brainRy: Float get() = min(worldHeight * 0.24f, 215f)

    // Core simulation scalars
    var time: Float = 0f
        private set
    var frameIndex: Int = 0
        private set
    var chaos: Float = 0.25f
        private set
    val targetEntropy: Float = 0.28f
    private val kReversion: Float = 3.4f

    var antiEntropyPulse: Float = 0f
        private set
    var thirdEyeOpen: Float = 0.55f
        private set
    var poolSplash: Float = 0.25f
        private set
    var meepFlux: Float = 0f
        private set

    // Yo-Yo Thought Catching Arcade Goal State
    val yoyo = YoYoState()
    var autoYoYoEnabled: Boolean = false
    var caughtCount: Int = 0
        private set
    var comboStreak: Int = 0
        private set
    var bestStreak: Int = 0
        private set
    var score: Int = 0
        private set

    // Modes & timers
    var overdriveTimer: Float = 0f
        private set
    var tacoRainTimer: Float = 0f
        private set
    var freezeTimer: Float = 0f
        private set
    var freezeDuration: Float = 0f
        private set
    var shakeMag: Float = 0f
        private set
    var escapedCount: Int = 0
        private set

    var acidTrails: Boolean = false
    var tiltEnabled: Boolean = true
    var micReactiveActive: Boolean = false

    // Live sensor & FFT values
    var poolTiltSlope: Float = 0f
        private set
    var currentTiltX: Float = 0f
        private set
    var latestSpectrum: AudioSpectrumSnapshot = AudioSpectrumSnapshot()
        private set
    var audioGains: AudioBandGains = AudioBandGains()

    // Internal cooldowns & combo tracking
    private var jamCooldown: Float = 0f
    private var cravingCooldown: Float = 4.0f
    private var tacoSpawnAccum: Float = 0f
    private var bassKickCooldown: Float = 0f
    private var trebleSpikeCooldown: Float = 0f
    private var lastOverdriveBtnTime: Float = -10f
    private var lastTacoBtnTime: Float = -10f
    private var autoWhipCooldown: Float = 0f
    private var thoughtSpawnTimer: Float = 0.8f

    // Nodes
    var coreX: Float = 240f
        private set
    var coreY: Float = 390f
        private set
    var slitCenterY: Float = 420f
        private set
    val slitHalf: Float = 56f

    val ping = BouncingPing(
        x = 460f,
        y = 380f,
        vx = 180f,
        vy = 140f,
        jamTimer = 0f,
        colorIndex = 0,
    )

    val craving = BouncingCraving(
        x = 220f,
        y = 260f,
        vx = -195f,
        vy = 155f,
        label = CRAVING_PINGS.random(),
    )

    // Render pools
    val currentBolts = mutableListOf<BoltPath>()
    val trailBoltHistory = ArrayDeque<List<BoltPath>>()
    val scribbles = mutableListOf<ScribbleLoop>()
    val deathSparks = mutableListOf<DeathSpark>()
    val outSparks = mutableListOf<OutSpark>()
    val escapedThoughts = mutableListOf<EscapedThought>()
    val scorePopups = mutableListOf<FloatingScorePopup>()
    val collisions = mutableListOf<CollisionNode>()
    val tacoMeteors = mutableListOf<TacoMeteor>()
    val poolDroplets = mutableListOf<PoolDroplet>()
    val shockwaves = mutableListOf<Shockwave>()
    val meepHistory = ArrayDeque<Float>(90)

    // Multi-touch state in world coordinates
    private val activeTouches = LinkedHashMap<Long, ActiveTouchPoint>()
    private var touchZapCooldown: Float = 0f

    val isFrozen: Boolean get() = freezeTimer > 0f
    val isYoYoWhipping: Boolean get() = yoyo.whipTimer > 0f

    init {
        repeat(90) { meepHistory.addLast(0f) }
    }

    fun updateWorldAspect(canvasWidthPx: Float, canvasHeightPx: Float) {
        if (canvasWidthPx <= 1f || canvasHeightPx <= 1f) return
        val newHeight = (720f * (canvasHeightPx / canvasWidthPx)).coerceIn(420f, 1300f)
        worldWidth = 720f
        worldHeight = newHeight
        ping.x = ping.x.coerceIn(worldWidth * 0.18f, gateX - 12f)
        ping.y = ping.y.coerceIn(28f, poolTopY - 12f)
        craving.x = craving.x.coerceIn(28f, gateX - 14f)
        craving.y = craving.y.coerceIn(28f, poolTopY - 12f)
        yoyo.x = yoyo.x.coerceIn(20f, worldWidth - 20f)
        yoyo.y = yoyo.y.coerceIn(24f, worldHeight - 24f)
    }

    fun onPointerDown(pointerId: Long, wx: Float, wy: Float) {
        if (isFrozen) {
            breakFreeze()
            return
        }
        activeTouches[pointerId] = ActiveTouchPoint(wx, wy, 0f)

        // Whip the Neon Yo-Yo straight toward where the player tapped!
        slingYoYoToward(wx, wy, playWhipSfx = wx >= gateX - 40f)

        val colIdx = Random.nextInt(6)
        spawnCollision(wx, wy, 1.15f + chaos, 0.90f, colIdx)
        shockwaves.add(Shockwave(wx, wy, 10f, 200f, colIdx))
        chaos = min(1f, chaos + 0.18f)
        shakeMag = min(15f, shakeMag + 6.5f)
        callbacks.onPlaySfx(SynthSfx.BOING)
        callbacks.onHapticPulse(heavy = false)

        if (wy >= poolTopY - 24f && wx < gateX) {
            spawnPoolSplashBurst(wx, strength = 1.3f)
        }
    }

    fun onPointerMove(pointerId: Long, wx: Float, wy: Float) {
        val existing = activeTouches[pointerId] ?: return
        activeTouches[pointerId] = existing.copy(x = wx, y = wy)
        // Guide the Yo-Yo continuously as the player drags their finger!
        yoyo.targetX = wx.coerceIn(18f, worldWidth - 18f)
        yoyo.targetY = wy.coerceIn(24f, worldHeight - 24f)
        yoyo.hasManualTarget = true
        yoyo.whipTimer = max(yoyo.whipTimer, 0.25f)
    }

    fun onPointerUp(pointerId: Long) {
        activeTouches.remove(pointerId)
        if (activeTouches.isEmpty()) {
            yoyo.hasManualTarget = false
        }
    }

    fun clearAllPointers() {
        activeTouches.clear()
        yoyo.hasManualTarget = false
    }

    fun getActiveTouchList(): List<ActiveTouchPoint> = activeTouches.values.toList()

    /** Launches a snappy Yo-Yo whip aimed at the closest Escaped Thought (or sweeps the gate!). */
    fun whipYoYo() {
        val targetThought = escapedThoughts.minByOrNull { th ->
            hypot((th.x - yoyo.x).toDouble(), (th.y - yoyo.y).toDouble())
        }
        if (targetThought != null) {
            slingYoYoToward(targetThought.x + 22f, targetThought.y, playWhipSfx = true)
        } else {
            // Do a slick sweeping trick across the Output Gate!
            val tx = (gateX + (worldWidth - gateX) * 0.55f).coerceAtMost(worldWidth - 28f)
            val ty = slitCenterY + Random.nextFloat() * 140f - 70f
            slingYoYoToward(tx, ty, playWhipSfx = true)
        }
        callbacks.onHapticPulse(heavy = false)
    }

    private fun slingYoYoToward(tx: Float, ty: Float, playWhipSfx: Boolean) {
        yoyo.targetX = tx.coerceIn(20f, worldWidth - 20f)
        yoyo.targetY = ty.coerceIn(24f, worldHeight - 24f)
        yoyo.whipTimer = 0.55f
        val dx = yoyo.targetX - yoyo.x
        val dy = yoyo.targetY - yoyo.y
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
        val launchSpeed = (dist * 5.2f).coerceIn(480f, 1350f)
        yoyo.vx = (dx / dist) * launchSpeed
        yoyo.vy = (dy / dist) * launchSpeed
        if (playWhipSfx) {
            callbacks.onPlaySfx(SynthSfx.YOYO_WHIP)
        }
    }

    fun triggerOverdrive() {
        lastOverdriveBtnTime = time
        if (abs(lastOverdriveBtnTime - lastTacoBtnTime) < 0.35f) {
            triggerTacoRain()
            return
        }
        freezeTimer = 0f
        overdriveTimer = 3.2f
        chaos = 1f
        thirdEyeOpen = 1f
        shakeMag = 16f
        callbacks.onPlaySfx(SynthSfx.OVERDRIVE)
        callbacks.onHapticPulse(heavy = true)
        spawnPoolSplashBurst(gateX * 0.5f, strength = 1.45f)
        repeat(5) {
            val rx = Random.nextFloat() * (gateX - 110f) + 50f
            val ry = Random.nextFloat() * (poolTopY - 120f) + 60f
            val col = Random.nextInt(6)
            spawnCollision(rx, ry, 1.4f, 1.0f, col)
            shockwaves.add(Shockwave(rx, ry, 10f, 210f, col))
        }
    }

    fun triggerTacoRain() {
        freezeTimer = 0f
        tacoRainTimer = 3.6f
        overdriveTimer = max(overdriveTimer, 3.6f)
        chaos = 1f
        shakeMag = 16f
        callbacks.onPlaySfx(SynthSfx.TACO_RAIN)
        callbacks.onHapticPulse(heavy = true)
        repeat(3) { launchTacoMeteor(silent = true) }
    }

    fun launchTacoMeteor(silent: Boolean = false) {
        if (!silent) {
            lastTacoBtnTime = time
            if (abs(lastOverdriveBtnTime - lastTacoBtnTime) < 0.35f) {
                triggerTacoRain()
                return
            }
        }
        if (tacoMeteors.size > 22) return
        val mx = Random.nextFloat() * (gateX - 80f) + 40f
        val ent = listOf(
            CollisionEntity.TACO,
            CollisionEntity.TACO,
            CollisionEntity.CHEESE,
            CollisionEntity.PIZZA,
            CollisionEntity.ANVIL,
        ).random()
        tacoMeteors.add(
            TacoMeteor(
                x = mx,
                y = -18f,
                vx = Random.nextFloat() * 150f - 75f,
                vy = Random.nextFloat() * 200f + 560f,
                entity = ent,
            )
        )
        if (!silent) {
            callbacks.onPlaySfx(SynthSfx.ZAP)
            callbacks.onHapticPulse(heavy = false)
        }
    }

    fun toggleFreeze() {
        if (freezeTimer > 0f) {
            breakFreeze()
        } else {
            freezeDuration = rollCravingFreezeDuration()
            freezeTimer = freezeDuration
            craving.label = CRAVING_PINGS.random()
            callbacks.onPlaySfx(SynthSfx.FREEZE)
            callbacks.onHapticPulse(heavy = true)
        }
    }

    fun breakFreeze() {
        freezeTimer = 0f
        callbacks.onPlaySfx(SynthSfx.BOING)
        callbacks.onHapticPulse(heavy = false)
    }

    fun step(dtRaw: Float, spectrum: AudioSpectrumSnapshot, tiltXRaw: Float) {
        val dt = dtRaw.coerceIn(0.001f, 0.05f)
        time += dt
        frameIndex++
        latestSpectrum = spectrum

        for (key in activeTouches.keys.toList()) {
            val pt = activeTouches[key] ?: continue
            activeTouches[key] = pt.copy(holdDuration = pt.holdDuration + dt)
        }

        if (freezeTimer > 0f) {
            freezeTimer = max(0f, freezeTimer - dt)
            return
        }

        // Cooldowns & decays
        cravingCooldown = max(0f, cravingCooldown - dt)
        jamCooldown = max(0f, jamCooldown - dt)
        antiEntropyPulse = max(0f, antiEntropyPulse - dt * 2.2f)
        overdriveTimer = max(0f, overdriveTimer - dt)
        shakeMag = max(0f, shakeMag - dt * 26f)
        poolSplash = max(0.15f, poolSplash - dt * 0.65f)
        bassKickCooldown = max(0f, bassKickCooldown - dt)
        trebleSpikeCooldown = max(0f, trebleSpikeCooldown - dt)
        touchZapCooldown = max(0f, touchZapCooldown - dt)
        autoWhipCooldown = max(0f, autoWhipCooldown - dt)
        thoughtSpawnTimer = max(0f, thoughtSpawnTimer - dt)

        // Smooth tilt physics
        val effectiveTilt = if (tiltEnabled) tiltXRaw * audioGains.tiltStrength else 0f
        currentTiltX = effectiveTilt.coerceIn(-2f, 2f)
        poolTiltSlope += (currentTiltX * 22f - poolTiltSlope) * 0.14f

        // Real-time Microphone FFT modulation (Bass -> Pool, Mid -> Chaos/Flux, Treble -> Lightning)
        val bassBoost = if (micReactiveActive) spectrum.bass * audioGains.bassToPoolGain else 0f
        val midBoost = if (micReactiveActive) spectrum.mid * audioGains.midToChaosGain else 0f
        val trebleBoost = if (micReactiveActive) spectrum.treble * audioGains.trebleToLightningGain else 0f

        if (micReactiveActive) {
            if (bassBoost > 0.12f) {
                poolSplash = max(poolSplash, (0.20f + bassBoost * 0.85f).coerceAtMost(1.45f))
            }
            if (spectrum.bassKick && audioGains.bassToPoolGain > 0.25f && bassKickCooldown <= 0f) {
                bassKickCooldown = 0.28f
                val splashX = Random.nextFloat() * (gateX - 90f) + 45f
                spawnPoolSplashBurst(splashX, strength = (0.75f + bassBoost * 0.5f).coerceAtMost(1.5f), silent = true)
            }
            if (spectrum.trebleSpike && audioGains.trebleToLightningGain > 0.35f && trebleSpikeCooldown <= 0f) {
                trebleSpikeCooldown = 0.55f
                thirdEyeOpen = 1f
                if (trebleBoost > 0.7f) {
                    launchTacoMeteor(silent = true)
                }
            }
        }

        // Taco Rain spawner
        if (tacoRainTimer > 0f) {
            tacoRainTimer = max(0f, tacoRainTimer - dt)
            tacoSpawnAccum += dt
            if (tacoSpawnAccum >= 0.14f) {
                tacoSpawnAccum = 0f
                launchTacoMeteor(silent = true)
            }
        }

        // Overdrive vs normal third-eye breathing
        if (overdriveTimer > 0f) {
            chaos = min(1f, chaos + dt * 1.5f)
            thirdEyeOpen = 1f
            shakeMag = max(shakeMag, 6.5f)
        } else {
            val audioEyeLift = (trebleBoost * 0.35f + midBoost * 0.2f).coerceAtMost(0.45f)
            thirdEyeOpen = (0.52f + 0.44f * sin(time * 1.9f + chaos * 3f) + audioEyeLift).coerceIn(0.1f, 1f)
        }

        // Update falling Taco Meteors (curved by phone tilt!)
        val meteorIter = tacoMeteors.iterator()
        while (meteorIter.hasNext()) {
            val m = meteorIter.next()
            m.vx += currentTiltX * 520f * dt
            m.x = (m.x + m.vx * dt).coerceIn(22f, gateX - 22f)
            m.y += m.vy * dt
            m.vy += 420f * dt
            if (m.y >= poolTopY + 4f) {
                spawnPoolSplashBurst(m.x, strength = 1.35f)
                spawnCollision(m.x, poolTopY - 8f, 1.3f, 1.0f, 2, entity = m.entity)
                shockwaves.add(Shockwave(m.x, poolTopY, 12f, 220f, 0))
                meteorIter.remove()
            }
        }

        // Update Craving node
        craving.vx += currentTiltX * 65f * dt
        craving.vx = craving.vx.coerceIn(-300f, 300f)
        craving.x += craving.vx * dt
        craving.y += craving.vy * dt
        var cravingHitWall = false
        if (craving.x < 24f) {
            craving.x = 24f
            craving.vx = abs(craving.vx)
            cravingHitWall = true
        } else if (craving.x > gateX - 16f) {
            craving.x = gateX - 16f
            craving.vx = -abs(craving.vx)
            cravingHitWall = true
        }
        if (craving.y < 28f) {
            craving.y = 28f
            craving.vy = abs(craving.vy)
            cravingHitWall = true
        } else if (craving.y > poolTopY - 10f) {
            craving.y = poolTopY - 10f
            craving.vy = -abs(craving.vy)
            cravingHitWall = true
            spawnPoolSplashBurst(craving.x, strength = 0.8f)
        }

        if (cravingHitWall) {
            spawnCollision(craving.x, craving.y, 0.8f + chaos, 0.7f, 2)
            if (cravingCooldown <= 0f && overdriveTimer <= 0f && Random.nextFloat() < 0.16f) {
                freezeDuration = rollCravingFreezeDuration()
                freezeTimer = freezeDuration
                cravingCooldown = 9.0f
                craving.label = CRAVING_PINGS.random()
                callbacks.onPlaySfx(SynthSfx.FREEZE)
                callbacks.onHapticPulse(heavy = true)
                return
            }
        }

        // Update Ping node & Anti-Entropy Chaos dynamics
        ping.vx += currentTiltX * 55f * dt
        ping.vx = ping.vx.coerceIn(-440f, 440f)
        ping.x += ping.vx * dt
        ping.y += ping.vy * dt
        if (ping.y < 28f) {
            ping.y = 28f
            ping.vy = abs(ping.vy)
            spawnCollision(ping.x, ping.y, 0.6f + chaos, 0.55f, ping.colorIndex)
        } else if (ping.y > poolTopY - 10f) {
            ping.y = poolTopY - 10f
            ping.vy = -abs(ping.vy)
            spawnPoolSplashBurst(ping.x, strength = 0.6f)
            spawnCollision(ping.x, ping.y, 0.6f + chaos, 0.55f, ping.colorIndex)
        }
        if (ping.x > gateX - 10f) {
            ping.x = gateX - 10f
            ping.vx = -abs(ping.vx) * (0.85f + Random.nextFloat() * 0.35f)
            spawnCollision(ping.x, ping.y, 0.7f + chaos, 0.55f, ping.colorIndex)
            if (jamCooldown <= 0f && Random.nextFloat() < 0.28f) {
                ping.vx = Random.nextFloat() * 50f - 25f
                ping.vy = Random.nextFloat() * 50f - 25f
                ping.jamTimer = 0.45f
            }
        } else if (ping.x < worldWidth * 0.16f) {
            ping.x = worldWidth * 0.16f
            ping.vx = abs(ping.vx) * (0.9f + Random.nextFloat() * 0.35f)
        }

        if (ping.jamTimer > 0f) {
            ping.jamTimer -= dt
            chaos = min(1f, chaos + dt * 2.4f)
            if (chaos >= 0.82f && antiEntropyPulse <= 0f) {
                antiEntropyPulse = 1f
                jamCooldown = 1.1f
                ping.jamTimer = 0f
                ping.colorIndex = Random.nextInt(6)
                ping.vx = 410f
                ping.vy = Random.nextFloat() * 180f - 90f
                shakeMag = max(shakeMag, 8f)
                callbacks.onPlaySfx(SynthSfx.ZAP)
            }
        } else if (overdriveTimer <= 0f) {
            val dynamicTarget = (targetEntropy + midBoost * 0.58f).coerceIn(0.15f, 0.96f)
            val deltaChaos = antiEntropyDiceFormula(chaos, dynamicTarget, kReversion)
            chaos = (chaos + deltaChaos * dt).coerceIn(0f, 1f)
        }

        // MEEP = FLUX formula
        meepFlux = meepFluxFormula(chaos, time, poolSplash, midBoost)
        if (meepHistory.size >= 90) meepHistory.removeFirst()
        meepHistory.addLast(meepFlux)

        // Core & Output Slit coordinates
        val cx = brainCx
        val cy = brainCy
        coreX = cx - 18f + sin(time * (4f + chaos * 5f)) * (15f + chaos * 15f)
        coreY = cy + cos(time * (3.2f + chaos * 4f)) * (32f + chaos * 22f)
        slitCenterY = worldHeight * 0.48f + sin(time * 7.2f) * 68f

        // ---- UPDATE NEON YO-YO PHYSICS & THOUGHT CATCHING ----
        stepYoYoAndThoughtCatching(dt)

        // Acid trails ring buffer
        if (acidTrails) {
            if (currentBolts.isNotEmpty()) {
                trailBoltHistory.addLast(currentBolts.toList())
                while (trailBoltHistory.size > 6) trailBoltHistory.removeFirst()
            }
        } else {
            trailBoltHistory.clear()
        }

        // Generate fresh frame lightning bolts (Chaos + Treble FFT)
        currentBolts.clear()

        val trebleExtraBranches = (trebleBoost * 9f).toInt()
        val maxBranches = (10 + (chaos * 8f).toInt() + trebleExtraBranches + if (overdriveTimer > 0f) 5 else 0)
            .coerceAtMost(26)
        val branchCount = Random.nextInt(6, max(7, maxBranches + 1))
        val candidateColorIndices = mutableListOf<Int>()

        for (b in 0 until branchCount) {
            val colIdx = Random.nextInt(6)
            candidateColorIndices.add(colIdx)
            val angle = Random.nextFloat() * (PI.toFloat() * 1.8f) - PI.toFloat() * 0.9f
            val maxDist = Random.nextFloat() * 210f + 90f
            val pruneProb = if (antiEntropyPulse <= 0f) 0.74f else 0.35f
            val diesEarly = Random.nextFloat() < pruneProb
            val reach = if (diesEarly) Random.nextFloat() * 0.57f + 0.25f else 1f

            val tx = (coreX + cos(angle) * maxDist * reach).coerceIn(14f, gateX - 8f)
            val ty = (coreY + sin(angle) * maxDist * reach).coerceIn(20f, poolTopY - 8f)
            val disp = 46f + chaos * 34f + trebleBoost * 24f
            val pts = generateBolt(coreX, coreY, tx, ty, disp, 4, chaos * 0.8f + trebleBoost * 0.3f)
            currentBolts.add(
                BoltPath(
                    points = pts,
                    colorIndex = colIdx,
                    strokeWidth = listOf(1.5f, 2.2f, 3.0f).random(),
                )
            )

            if (diesEarly && pts.isNotEmpty()) {
                val end = pts.last()
                if (Random.nextFloat() < 0.08f) {
                    spawnCollision(end.x, end.y, 0.5f + chaos * 0.6f, 0.5f, colIdx)
                }
                val sparkCount = Random.nextInt(2, 4)
                repeat(sparkCount) {
                    if (deathSparks.size < 140) {
                        val spAng = Random.nextFloat() * (2f * PI.toFloat())
                        val spSpd = Random.nextFloat() * 165f + 45f
                        val life = Random.nextFloat() * 0.22f + 0.14f
                        deathSparks.add(
                            DeathSpark(
                                x = end.x,
                                y = end.y,
                                vx = cos(spAng) * spSpd,
                                vy = sin(spAng) * spSpd,
                                life = life,
                                maxLife = life,
                                colorIndex = colIdx,
                            )
                        )
                    }
                }
            }
        }

        // Multi-touch held/dragged rainbow lightning storms straight to every fingertip!
        for (touch in activeTouches.values) {
            if (touch.holdDuration > 0.09f) {
                repeat(3) {
                    val pts = generateBolt(coreX, coreY, touch.x, touch.y, 50f, 4, 0.65f)
                    currentBolts.add(
                        BoltPath(
                            points = pts,
                            colorIndex = Random.nextInt(7),
                            isRainbow = true,
                            strokeWidth = 2.4f,
                        )
                    )
                }
                if (touchZapCooldown <= 0f) {
                    touchZapCooldown = 0.16f
                    spawnCollision(touch.x, touch.y, 0.85f, 0.55f, Random.nextInt(6))
                    callbacks.onPlaySfx(SynthSfx.ZAP)
                }
            }
        }

        // Scribble loops
        if (Random.nextFloat() < (0.12f + chaos * 0.18f) && scribbles.size < 14) {
            scribbles.add(spawnScribbleLoop(cx, cy, brainRx, brainRy, chaos))
        }
        val scIter = scribbles.iterator()
        while (scIter.hasNext()) {
            val sc = scIter.next()
            sc.life -= dt
            if (sc.life <= 0f) scIter.remove()
        }

        // Output slit sparks & juicy catchable Escaped Thoughts!
        val outProb = 0.28f + (if (overdriveTimer > 0f) 0.22f else 0f) + trebleBoost * 0.15f
        if (Random.nextFloat() < outProb && outSparks.size < 40) {
            val winIdx = if (candidateColorIndices.isNotEmpty()) candidateColorIndices.random() else Random.nextInt(6)
            val sy = slitCenterY + Random.nextFloat() * (slitHalf * 1.6f) - slitHalf * 0.8f
            outSparks.add(OutSpark(gateX + 4f, sy, Random.nextFloat() * 110f + 190f, winIdx))
        }

        // Periodic guaranteed Escaped Thought emitter so the Yo-Yo ALWAYS has targets to hunt!
        if (thoughtSpawnTimer <= 0f && escapedThoughts.size < 5) {
            thoughtSpawnTimer = (1.35f - chaos * 0.45f).coerceIn(0.65f, 1.5f)
            val colIdx = if (candidateColorIndices.isNotEmpty()) candidateColorIndices.random() else Random.nextInt(6)
            spawnEscapedThought(slitCenterY + Random.nextFloat() * 90f - 45f, colIdx)
        }

        // Update Death Sparks
        val dIter = deathSparks.iterator()
        while (dIter.hasNext()) {
            val sp = dIter.next()
            sp.x += sp.vx * dt
            sp.y += sp.vy * dt
            sp.vx *= 0.90f
            sp.vy = sp.vy * 0.90f + 250f * dt
            sp.life -= dt
            if (sp.life <= 0f || sp.y > worldHeight) dIter.remove()
        }

        // Update Out Sparks
        val oIter = outSparks.iterator()
        while (oIter.hasNext()) {
            val osp = oIter.next()
            osp.x += osp.vx * dt
            if (osp.x >= worldWidth) {
                escapedCount++
                oIter.remove()
            }
        }

        // Update Floating Score Popups
        val popIter = scorePopups.iterator()
        while (popIter.hasNext()) {
            val pop = popIter.next()
            pop.y += pop.vy * dt
            pop.life -= dt
            if (pop.life <= 0f) popIter.remove()
        }

        // Update Shockwaves
        val swIter = shockwaves.iterator()
        while (swIter.hasNext()) {
            val sw = swIter.next()
            sw.radius += 480f * dt
            if (sw.radius >= sw.maxRadius) swIter.remove()
        }

        // Update Collisions
        val colIter = collisions.iterator()
        while (colIter.hasNext()) {
            val col = colIter.next()
            col.life -= dt
            if (col.life <= 0f) colIter.remove()
        }

        // Update Pool Droplets (curved by phone tilt!)
        val dropIter = poolDroplets.iterator()
        while (dropIter.hasNext()) {
            val d = dropIter.next()
            d.vx += currentTiltX * 480f * dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.vy += 760f * dt
            d.life -= dt
            if (d.life <= 0f || d.y > worldHeight - 8f) dropIter.remove()
        }
    }

    private fun spawnEscapedThought(startY: Float, colorIndex: Int) {
        escapedThoughts.add(
            EscapedThought(
                x = gateX + 10f,
                y = startY.coerceIn(58f, worldHeight - 95f),
                vx = Random.nextFloat() * 34f + 36f, // Catchable drifting pace across the right zone!
                vy = Random.nextFloat() * 76f - 38f,
                life = 5.4f,
                maxLife = 5.4f,
                text = ESCAPED_THOUGHTS.random(),
                colorIndex = colorIndex,
                bobPhase = Random.nextFloat() * 6.28f,
            )
        )
        if (Random.nextFloat() < 0.25f) callbacks.onPlaySfx(SynthSfx.ESCAPE)
    }

    private fun stepYoYoAndThoughtCatching(dt: Float) {
        // Auto-Yo trick mode automatically whips at nearby Escaped Thoughts!
        if (autoYoYoEnabled && autoWhipCooldown <= 0f && !yoyo.hasManualTarget && escapedThoughts.isNotEmpty()) {
            val target = escapedThoughts.maxByOrNull { it.x } // Snag the one closest to escaping!
            if (target != null) {
                slingYoYoToward(target.x + 24f, target.y, playWhipSfx = true)
                autoWhipCooldown = 0.42f
            }
        }

        yoyo.whipTimer = max(0f, yoyo.whipTimer - dt)

        // Elastic spring-damper physics: pull toward manual/whip target, or orbit smoothly around Brain Core!
        val desiredX: Float
        val desiredY: Float
        val stiffness: Float
        val damping: Float

        if (yoyo.hasManualTarget || yoyo.whipTimer > 0f) {
            desiredX = yoyo.targetX
            desiredY = yoyo.targetY
            stiffness = 38f
            damping = 7.2f
        } else {
            // Playful figure-8 / pendulum swing beside the brain & gate, shifted by phone tilt!
            desiredX = (coreX + 115f + cos(time * 2.1f) * 85f + currentTiltX * 110f)
                .coerceIn(32f, worldWidth - 32f)
            desiredY = (coreY + sin(time * 3.1f) * 95f)
                .coerceIn(48f, poolTopY - 24f)
            stiffness = 14f
            damping = 4.6f
        }

        val ax = (desiredX - yoyo.x) * stiffness - yoyo.vx * damping
        val ay = (desiredY - yoyo.y) * stiffness - yoyo.vy * damping
        yoyo.vx += ax * dt
        yoyo.vy += ay * dt
        yoyo.x = (yoyo.x + yoyo.vx * dt).coerceIn(16f, worldWidth - 16f)
        yoyo.y = (yoyo.y + yoyo.vy * dt).coerceIn(22f, worldHeight - 22f)

        // Spin Yo-Yo disc proportionally to string speed + whip energy
        val speed = hypot(yoyo.vx.toDouble(), yoyo.vy.toDouble()).toFloat()
        yoyo.spinAngle += (5.5f + speed * 0.028f) * dt

        // Keep short glowing motion trail
        if (yoyo.trail.size >= 11) yoyo.trail.removeFirst()
        yoyo.trail.addLast(Offset(yoyo.x, yoyo.y))

        // Update Escaped Thoughts & check Yo-Yo catch collisions!
        val catchRadius = 56f
        val thIter = escapedThoughts.iterator()
        while (thIter.hasNext()) {
            val th = thIter.next()
            th.x += th.vx * dt
            th.y += (th.vy + sin(time * 4.5f + th.bobPhase) * 44f) * dt
            if (th.y < 42f) {
                th.y = 42f
                th.vy = abs(th.vy)
            } else if (th.y > worldHeight - 58f) {
                th.y = worldHeight - 58f
                th.vy = -abs(th.vy)
            }
            th.life -= dt

            // Distance from Yo-Yo to the center of the floating emoji thought orb
            val badgeCx = th.x + 22f
            val badgeCy = th.y
            val dist = hypot((yoyo.x - badgeCx).toDouble(), (yoyo.y - badgeCy).toDouble()).toFloat()

            if (dist <= catchRadius) {
                // CAUGHT AN ESCAPED THOUGHT!!
                caughtCount++
                comboStreak++
                if (comboStreak > bestStreak) bestStreak = comboStreak
                val pointsEarned = 100 * comboStreak.coerceAtMost(10)
                score += pointsEarned

                val popText = if (comboStreak >= 2) "+$pointsEarned 🔥x$comboStreak" else "+$pointsEarned"
                scorePopups.add(
                    FloatingScorePopup(
                        x = badgeCx.coerceAtMost(worldWidth - 110f),
                        y = badgeCy - 18f,
                        vy = -78f,
                        life = 1.0f,
                        maxLife = 1.0f,
                        text = popText,
                        colorIndex = th.colorIndex,
                    )
                )
                shockwaves.add(Shockwave(badgeCx, badgeCy, 10f, 145f, th.colorIndex))
                spawnCollision(badgeCx, badgeCy, 1.0f, 0.7f, th.colorIndex)
                shakeMag = min(14f, shakeMag + 4.5f)
                callbacks.onPlaySfx(SynthSfx.CATCH)
                callbacks.onHapticPulse(heavy = comboStreak % 5 == 0)

                // Every 5-catch streak fires a celebration bonus Taco Meteor + Golden Shockwave!
                if (comboStreak % 5 == 0) {
                    launchTacoMeteor(silent = true)
                    shockwaves.add(Shockwave(yoyo.x, yoyo.y, 14f, 240f, 2))
                    scorePopups.add(
                        FloatingScorePopup(
                            x = (worldWidth * 0.5f - 40f),
                            y = 88f,
                            vy = -42f,
                            life = 1.3f,
                            maxLife = 1.3f,
                            text = "🌮 x$comboStreak!",
                            colorIndex = 2,
                        )
                    )
                }

                // Yo-Yo bounces back triumphantly toward core on catch
                yoyo.whipTimer = 0f
                yoyo.vx = (coreX - yoyo.x) * 2.4f
                yoyo.vy = (coreY - yoyo.y) * 2.4f
                thIter.remove()
            } else if (th.x > worldWidth + 24f || th.life <= 0f) {
                // Thought escaped uncaught -> resets streak!
                escapedCount++
                comboStreak = 0
                thIter.remove()
            }
        }
    }

    private fun spawnCollision(
        cx: Float,
        cy: Float,
        intensity: Float,
        life: Float,
        colorIndex: Int,
        entity: CollisionEntity? = null,
    ) {
        if (collisions.size > 20) collisions.removeAt(0)
        val ent = entity ?: CollisionEntity.entries.random()
        collisions.add(CollisionNode(cx, cy, intensity, life, life, ent, colorIndex))
    }

    private fun spawnPoolSplashBurst(x: Float, strength: Float, silent: Boolean = false) {
        poolSplash = min(1.45f, poolSplash + 0.45f * strength)
        shakeMag = min(16f, shakeMag + 5.2f * strength)
        if (!silent) callbacks.onPlaySfx(SynthSfx.SPLASH)
        val count = (11 * strength).toInt().coerceIn(5, 22)
        repeat(count) {
            if (poolDroplets.size < 115) {
                val ang = -(Random.nextFloat() * 0.76f + 0.12f) * PI.toFloat()
                val spd = (Random.nextFloat() * 310f + 150f) * strength
                poolDroplets.add(
                    PoolDroplet(
                        x = x.coerceIn(22f, gateX - 22f),
                        y = poolTopY + 4f,
                        vx = cos(ang) * spd + currentTiltX * 90f,
                        vy = sin(ang) * spd,
                        life = Random.nextFloat() * 0.65f + 0.45f,
                        colorIndex = Random.nextInt(6),
                    )
                )
            }
        }
    }

    private fun spawnScribbleLoop(cx: Float, cy: Float, rx: Float, ry: Float, chaos: Float): ScribbleLoop {
        val colorIdx = Random.nextInt(6)
        val pts = mutableListOf<Offset>()
        var curX = cx + (Random.nextFloat() * 2f - 1f) * rx * 0.55f
        var curY = cy + (Random.nextFloat() * 2f - 1f) * ry * 0.55f
        val segments = Random.nextInt(12, 20)
        for (i in 0 until segments) {
            val ang = Random.nextFloat() * (2f * PI.toFloat()) + i * 0.45f
            val stepLen = Random.nextFloat() * (26f + chaos * 28f) + 12f
            curX = (curX + cos(ang) * stepLen).coerceIn(18f, gateX - 14f)
            curY = (curY + sin(ang) * stepLen * 0.85f).coerceIn(24f, poolTopY - 12f)
            pts.add(Offset(curX, curY))
        }
        return ScribbleLoop(pts, colorIdx, life = 1.4f, maxLife = 1.4f)
    }

    private fun generateBolt(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        displacement: Float,
        generations: Int,
        tangle: Float,
    ): List<Offset> {
        var pts = mutableListOf(Offset(startX, startY), Offset(endX, endY))
        var disp = displacement
        repeat(generations) {
            val next = ArrayList<Offset>(pts.size * 2)
            next.add(pts[0])
            val effectiveDisp = disp * (1f + tangle * 1.9f)
            for (i in 0 until pts.size - 1) {
                val p1 = pts[i]
                val p2 = pts[i + 1]
                val mx = ((p1.x + p2.x) * 0.5f + (Random.nextFloat() * 2f - 1f) * effectiveDisp)
                    .coerceIn(2f, worldWidth - 2f)
                val my = ((p1.y + p2.y) * 0.5f + (Random.nextFloat() * 2f - 1f) * effectiveDisp)
                    .coerceIn(4f, worldHeight - 4f)
                next.add(Offset(mx, my))
                next.add(p2)
            }
            pts = next
            disp *= 0.52f
        }
        return pts
    }

    companion object {
        fun meepFluxFormula(chaos: Float, t: Float, poolSplash: Float, midAudioBoost: Float = 0f): Float {
            val raw = (1.0 + chaos * 3.7) * sin(t * 2.3 + chaos * 6.28) +
                (poolSplash * 1.45) +
                (midAudioBoost * 1.35 * cos(t * 5.2))
            return (Math.round(raw * 1000.0) / 1000.0).toFloat()
        }

        fun antiEntropyDiceFormula(chaos: Float, target: Float, k: Float): Float {
            val diceRoll = (Random.nextInt(1, 21) - 10.5f) / 10.5f
            return -k * (chaos - target) + diceRoll * 0.42f
        }

        fun rollCravingFreezeDuration(): Float {
            val u = Random.nextDouble()
            val wave = abs(sin((Random.nextDouble() * (PI - 0.2) + 0.2) + ln1p(Random.nextDouble() * 10.0)))
            val raw = 1.5 + 3.5 * (0.65 * wave + 0.35 * (1.0 - exp(-2.2 * u)))
            return (Math.round(raw.coerceIn(1.5, 5.0) * 100.0) / 100.0).toFloat()
        }
    }
}
