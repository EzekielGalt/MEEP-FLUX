package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.DeepLabNavy
import com.example.ui.theme.ElevatedDeckNavy
import com.example.viewmodel.MeepCoreUiState

@Composable
fun ThumbChaosDeck(
    uiState: MeepCoreUiState,
    onOverdrive: () -> Unit,
    onTacoRain: () -> Unit,
    onLaunchTaco: () -> Unit,
    onToggleTrails: () -> Unit,
    onWhipYoYo: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleTilt: () -> Unit,
    onToggleAutoYoYo: () -> Unit,
    onToggleFreeze: () -> Unit,
    onToggleMute: () -> Unit,
    isSideRail: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = uiState.palette

    Surface(
        color = DeepLabNavy.copy(alpha = 0.97f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!isSideRail) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Neon divider accent at top of deck
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(palette.secondary.copy(alpha = 0.85f)),
            )

            // Row 1: Big Hero Thumb Buttons (HYPER-MEEP & TACO RAIN!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChaosDeckButton(
                    label = stringResource(R.string.btn_hyper_meep),
                    icon = Icons.Filled.Bolt,
                    accentColor = palette.secondary,
                    active = uiState.isOverdrive,
                    isHero = true,
                    onClick = onOverdrive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_hyper_meep"),
                )
                ChaosDeckButton(
                    label = stringResource(R.string.btn_taco_rain),
                    icon = Icons.Filled.LocalFireDepartment,
                    accentColor = palette.tertiary,
                    active = uiState.isTacoRain,
                    isHero = true,
                    onClick = onTacoRain,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_taco_rain"),
                )
            }

            // Row 2: Core Chaos Toys (+TACO, TRAILS, UMBRAE, MIC FFT)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ChaosDeckButton(
                    label = stringResource(R.string.btn_add_taco),
                    icon = Icons.Filled.AutoAwesome,
                    accentColor = Color(0xFFFF8228),
                    active = false,
                    onClick = onLaunchTaco,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_add_taco"),
                )
                ChaosDeckButton(
                    label = stringResource(R.string.btn_trails),
                    icon = Icons.Filled.GraphicEq,
                    accentColor = palette.accentGreen,
                    active = uiState.isAcidTrails,
                    onClick = onToggleTrails,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_trails"),
                )
                ChaosDeckButton(
                    label = stringResource(R.string.btn_yoyo_whip),
                    icon = Icons.Filled.SportsEsports,
                    accentColor = palette.tertiary,
                    active = uiState.isYoYoWhipping,
                    onClick = onWhipYoYo,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_yoyo_whip"),
                )
                ChaosDeckButton(
                    label = stringResource(R.string.btn_mic),
                    icon = if (uiState.isMicActive) Icons.Filled.Mic else Icons.Filled.MicOff,
                    accentColor = palette.primary,
                    active = uiState.isMicActive,
                    onClick = onToggleMic,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_mic_fft"),
                )
            }

            // Row 3: Physics & Utility Toggles (TILT, AUTO-YO, FREEZE, SFX)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ChaosDeckButton(
                    label = stringResource(R.string.btn_tilt),
                    icon = Icons.Filled.ScreenRotation,
                    accentColor = palette.poolWave,
                    active = uiState.isTiltEnabled,
                    onClick = onToggleTilt,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_tilt"),
                )
                ChaosDeckButton(
                    label = stringResource(R.string.btn_auto_yoyo),
                    icon = Icons.Filled.AllInclusive,
                    accentColor = palette.tertiary,
                    active = uiState.isAutoYoYo,
                    onClick = onToggleAutoYoYo,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_auto_yoyo"),
                )
                ChaosDeckButton(
                    label = stringResource(R.string.btn_freeze),
                    icon = Icons.Filled.AcUnit,
                    accentColor = Color(0xFF7AD7FF),
                    active = uiState.isFrozen,
                    onClick = onToggleFreeze,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_freeze"),
                )
                ChaosDeckButton(
                    label = stringResource(if (uiState.isSfxMuted) R.string.btn_sfx_off else R.string.btn_sfx_on),
                    icon = if (uiState.isSfxMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    accentColor = palette.primary,
                    active = !uiState.isSfxMuted,
                    onClick = onToggleMute,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_sfx"),
                )
            }

            Text(
                text = stringResource(
                    if (uiState.appMode == com.example.viewmodel.AppMode.PROC_TANK) {
                        R.string.hud_tip_tank
                    } else {
                        R.string.hud_tip_gestures
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ChaosDeckButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHero: Boolean = false,
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.28f) else ElevatedDeckNavy,
        animationSpec = tween(180),
        label = "btnBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) Color.White else accentColor.copy(alpha = 0.85f),
        animationSpec = tween(180),
        label = "btnBorder",
    )

    val shape = RoundedCornerShape(if (isHero) 14.dp else 11.dp)
    Surface(
        color = bgColor,
        shape = shape,
        border = BorderStroke(if (isHero || active) 2.dp else 1.2.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(if (isHero) 54.dp else 48.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        if (isHero) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) Color.White else accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) Color.White else accentColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
