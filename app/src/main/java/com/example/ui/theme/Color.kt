package com.example.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.R

val VoidObsidian = Color(0xFF060810)
val DeepLabNavy = Color(0xFF0B1020)
val ElevatedDeckNavy = Color(0xFF121830)
val DeckSurfaceBright = Color(0xFF1A2242)
val SoftIceWhite = Color(0xFFE6F4FF)
val MutedHudCyan = Color(0xFF93B8D8)

enum class ChaosPalette(
    @StringRes val labelRes: Int,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val accentGreen: Color,
    val brainStroke: Color,
    val poolFill: Color,
    val poolBorder: Color,
    val poolWave: Color,
    val umbraeCore: Color,
    val umbraeGlow: Color,
    val oscilloscopeTrace: Color,
    val boltPalette: List<Color>,
    val rainbow: List<Color>,
) {
    CYBER_NEON(
        labelRes = R.string.palette_cyber_neon,
        primary = Color(0xFF00F5FF),
        secondary = Color(0xFFFF28C3),
        tertiary = Color(0xFFFFD700),
        accentGreen = Color(0xFF6EFF78),
        brainStroke = Color(0xFF5ADCFF),
        poolFill = Color(0xFF0E2644),
        poolBorder = Color(0xFF00DCFF),
        poolWave = Color(0xFF46EBFF),
        umbraeCore = Color(0xFF190F2D),
        umbraeGlow = Color(0xFFC846FF),
        oscilloscopeTrace = Color(0xFFFF28C3),
        boltPalette = listOf(
            Color(0xFF00FFFF), // electric cyan
            Color(0xFFFF28C3), // neon magenta
            Color(0xFFFFD700), // high-voltage gold
            Color(0xFF6EFF78), // acid green
            Color(0xFFFF5F28), // plasma orange
            Color(0xFF9682FF), // ultraviolet
        ),
        rainbow = listOf(
            Color(0xFFFF1E3C),
            Color(0xFFFF8200),
            Color(0xFFFFEB00),
            Color(0xFF28FF64),
            Color(0xFF00D2FF),
            Color(0xFF5A5AFF),
            Color(0xFFD232FF),
        ),
    ),
    TOXIC_ACID(
        labelRes = R.string.palette_toxic_acid,
        primary = Color(0xFFA6FF00),
        secondary = Color(0xFF00FFCC),
        tertiary = Color(0xFFFFE600),
        accentGreen = Color(0xFF28FF7A),
        brainStroke = Color(0xFFB4FF2E),
        poolFill = Color(0xFF0D2E1E),
        poolBorder = Color(0xFF39FF14),
        poolWave = Color(0xFF8CFF4D),
        umbraeCore = Color(0xFF14210D),
        umbraeGlow = Color(0xFF00FFAA),
        oscilloscopeTrace = Color(0xFFA6FF00),
        boltPalette = listOf(
            Color(0xFFA6FF00), // bio lime
            Color(0xFF00FFCC), // radioactive cyan
            Color(0xFFFFE600), // hazard yellow
            Color(0xFF28FF7A), // slime emerald
            Color(0xFF00D4FF), // isotope blue
            Color(0xFFD4FF4D), // neon chartreuse
        ),
        rainbow = listOf(
            Color(0xFF39FF14),
            Color(0xFFA6FF00),
            Color(0xFFFFE600),
            Color(0xFF00FFAA),
            Color(0xFF00E5FF),
            Color(0xFF7BFF00),
            Color(0xFF00FF66),
        ),
    ),
    VAPORWAVE_SUNSET(
        labelRes = R.string.palette_vaporwave,
        primary = Color(0xFFFF3CAC),
        secondary = Color(0xFF00E5D4),
        tertiary = Color(0xFFFF9A5A),
        accentGreen = Color(0xFFA855F7),
        brainStroke = Color(0xFFFF6EC7),
        poolFill = Color(0xFF251238),
        poolBorder = Color(0xFF00E5D4),
        poolWave = Color(0xFFFF7AD9),
        umbraeCore = Color(0xFF1D0D33),
        umbraeGlow = Color(0xFFA855F7),
        oscilloscopeTrace = Color(0xFF00E5D4),
        boltPalette = listOf(
            Color(0xFFFF3CAC), // hot pink
            Color(0xFF00E5D4), // miami teal
            Color(0xFFFF7A59), // coral flame
            Color(0xFFA855F7), // electric violet
            Color(0xFFFFD166), // sunset gold
            Color(0xFF38BDF8), // synth sky
        ),
        rainbow = listOf(
            Color(0xFFFF3CAC),
            Color(0xFFFF7A59),
            Color(0xFFFFD166),
            Color(0xFF00E5D4),
            Color(0xFF38BDF8),
            Color(0xFF818CF8),
            Color(0xFFC084FC),
        ),
    ),
    CRIMSON_OVERDRIVE(
        labelRes = R.string.palette_crimson,
        primary = Color(0xFFFF2442),
        secondary = Color(0xFFFF8C00),
        tertiary = Color(0xFFFFD000),
        accentGreen = Color(0xFFFF4FA3),
        brainStroke = Color(0xFFFF4D67),
        poolFill = Color(0xFF300B14),
        poolBorder = Color(0xFFFF4500),
        poolWave = Color(0xFFFF8C42),
        umbraeCore = Color(0xFF240812),
        umbraeGlow = Color(0xFFFF2E93),
        oscilloscopeTrace = Color(0xFFFFD000),
        boltPalette = listOf(
            Color(0xFFFF2442), // laser red
            Color(0xFFFF7B00), // molten orange
            Color(0xFFFFD000), // solar gold
            Color(0xFFFF4FA3), // plasma rose
            Color(0xFFFFAA33), // ember amber
            Color(0xFFFFFFFF), // white-hot arc
        ),
        rainbow = listOf(
            Color(0xFFFF1A35),
            Color(0xFFFF5500),
            Color(0xFFFF9900),
            Color(0xFFFFD700),
            Color(0xFFFF4FA3),
            Color(0xFFFF2E63),
            Color(0xFFFFB703),
        ),
    );

    fun next(): ChaosPalette {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}
