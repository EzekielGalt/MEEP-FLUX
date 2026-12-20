package com.example.simulation

import androidx.compose.ui.geometry.Offset

enum class CollisionEntity(val label: String, val emoji: String) {
    BIRD("BIRD", "🐦"),
    TACO("TACO", "🌮"),
    CHEESE("CHEESE", "🧀"),
    ANVIL("ANVIL", "⚓"),
    DISCO_BALL("DISCO_BALL", "🪩"),
    FROG("FROG", "🐸"),
    WIZARD("WIZARD", "🧙"),
    PIZZA("PIZZA", "🍕"),
    RACCOON("RACCOON", "🦝"),
    LASER_CAT("LASER_CAT", "🐱"),
    GLITCH_TOASTER("GLITCH_TOASTER", "🍞"),
    SQUID("SQUID", "🦑"),
}

val CRAVING_PINGS = listOf("CHEESE", "TACOS", "QUESO", "TAQUITO")

fun cravingEmojiFor(label: String): String = when (label) {
    "CHEESE" -> "🧀"
    "TACOS" -> "🌮"
    "QUESO" -> "🫕"
    "TAQUITO" -> "🌯"
    else -> "🌮"
}

val ESCAPED_THOUGHTS = listOf(
    "💭",
    "🌮",
    "🧀",
    "🍕",
    "⚡",
    "🧠",
    "🪩",
    "🐸",
    "🦑",
    "🧙",
    "🦝",
    "🔥",
)

data class AudioBandGains(
    val bassToPoolGain: Float = 1.25f,
    val midToChaosGain: Float = 1.15f,
    val trebleToLightningGain: Float = 1.20f,
    val tiltStrength: Float = 1.15f,
)

data class YoYoState(
    var x: Float = 360f,
    var y: Float = 380f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var spinAngle: Float = 0f,
    var whipTimer: Float = 0f,
    var targetX: Float = 360f,
    var targetY: Float = 380f,
    var hasManualTarget: Boolean = false,
    val trail: ArrayDeque<Offset> = ArrayDeque(12),
)

data class FloatingScorePopup(
    var x: Float,
    var y: Float,
    val vy: Float,
    var life: Float,
    val maxLife: Float,
    val text: String,
    val colorIndex: Int,
)

data class BoltPath(
    val points: List<Offset>,
    val colorIndex: Int,
    val isRainbow: Boolean = false,
    val isGold: Boolean = false,
    val strokeWidth: Float = 2f,
    val alpha: Float = 1f,
)

data class ScribbleLoop(
    val points: List<Offset>,
    val colorIndex: Int,
    var life: Float,
    val maxLife: Float,
)

data class DeathSpark(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val colorIndex: Int,
)

data class OutSpark(
    var x: Float,
    var y: Float,
    val vx: Float,
    val colorIndex: Int,
)

data class EscapedThought(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val text: String,
    val colorIndex: Int,
    val bobPhase: Float,
)

data class CollisionNode(
    val x: Float,
    val y: Float,
    val intensity: Float,
    var life: Float,
    val maxLife: Float,
    val entity: CollisionEntity,
    val colorIndex: Int,
)

data class TacoMeteor(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val entity: CollisionEntity,
)

data class PoolDroplet(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val colorIndex: Int,
)

data class Shockwave(
    val x: Float,
    val y: Float,
    var radius: Float,
    val maxRadius: Float,
    val colorIndex: Int,
)

data class BouncingPing(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var jamTimer: Float,
    var colorIndex: Int,
)

data class BouncingCraving(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var label: String,
)

data class ActiveTouchPoint(
    val x: Float,
    val y: Float,
    val holdDuration: Float,
)

interface ChaosEventCallbacks {
    fun onPlaySfx(sfx: com.example.audio.SynthSfx)
    fun onHapticPulse(heavy: Boolean)
}
