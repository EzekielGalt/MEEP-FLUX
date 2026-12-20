package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalChaosPalette = staticCompositionLocalOf { ChaosPalette.CYBER_NEON }

@Composable
fun MeepCoreTheme(
    palette: ChaosPalette = ChaosPalette.CYBER_NEON,
    content: @Composable () -> Unit,
) {
    val animPrimary by animateColorAsState(palette.primary, tween(280), label = "primary")
    val animSecondary by animateColorAsState(palette.secondary, tween(280), label = "secondary")
    val animTertiary by animateColorAsState(palette.tertiary, tween(280), label = "tertiary")

    val colorScheme = darkColorScheme(
        primary = animPrimary,
        onPrimary = VoidObsidian,
        primaryContainer = ElevatedDeckNavy,
        onPrimaryContainer = animPrimary,
        secondary = animSecondary,
        onSecondary = VoidObsidian,
        secondaryContainer = DeckSurfaceBright,
        onSecondaryContainer = animSecondary,
        tertiary = animTertiary,
        onTertiary = VoidObsidian,
        background = VoidObsidian,
        onBackground = SoftIceWhite,
        surface = DeepLabNavy,
        onSurface = SoftIceWhite,
        surfaceVariant = ElevatedDeckNavy,
        onSurfaceVariant = MutedHudCyan,
        outline = animPrimary.copy(alpha = 0.65f),
        outlineVariant = Color(0xFF28345C),
    )

    CompositionLocalProvider(LocalChaosPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MeepCoreTypography,
            content = content,
        )
    }
}

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    MeepCoreTheme(palette = ChaosPalette.CYBER_NEON, content = content)
}
