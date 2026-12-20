package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ChaosPalette
import com.example.ui.theme.DeepLabNavy
import com.example.ui.theme.ElevatedDeckNavy
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.AppMode
import com.example.viewmodel.HudModeState
import com.example.viewmodel.MeepCoreUiState

@Composable
fun TelemetryHud(
    uiState: MeepCoreUiState,
    scopeHistory: Collection<Float>,
    frameTick: Long,
    onToggleMode: () -> Unit,
    onCyclePalette: () -> Unit,
    onOpenTuner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = uiState.palette
    val stateLabel = when (uiState.modeState) {
        HudModeState.TACO_RAIN -> stringResource(R.string.hud_state_taco_rain)
        HudModeState.OVERDRIVE -> stringResource(R.string.hud_state_overdrive)
        HudModeState.MIC_RAVE -> stringResource(R.string.hud_state_mic_rave)
        HudModeState.NOMINAL -> stringResource(R.string.hud_state_nominal)
    }
    val stateColor = when (uiState.modeState) {
        HudModeState.TACO_RAIN -> palette.tertiary
        HudModeState.OVERDRIVE -> palette.secondary
        HudModeState.MIC_RAVE -> palette.accentGreen
        HudModeState.NOMINAL -> palette.primary
    }

    Surface(
        color = DeepLabNavy.copy(alpha = 0.96f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            // Row 1: Title + State Badge + Live Palette Pill + Tuner Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.hud_title_meep_core),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        color = stateColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, stateColor),
                    ) {
                        Text(
                            text = stateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = stateColor,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PaletteCyclePill(
                        palette = palette,
                        onClick = onCyclePalette,
                    )
                    ModeSwitchPill(
                        mode = uiState.appMode,
                        palette = palette,
                        onClick = onToggleMode,
                    )
                    IconButton(
                        onClick = onOpenTuner,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_tuner_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.cd_open_tuner),
                            tint = palette.primary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Row 2: Telemetry Readouts + Live MEEP=FLUX Oscilloscope
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (uiState.appMode == AppMode.PROC_TANK) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.hud_cpu_format, uiState.cpuPct),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondary,
                            )
                            Text(
                                text = stringResource(R.string.hud_ram_format, uiState.ramPct),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.poolWave,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.hud_entities_format, uiState.entityCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accentGreen,
                            )
                            Text(
                                text = stringResource(R.string.hud_bonks_format, uiState.tankBonkCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.tertiary,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.hud_chaos_format, uiState.chaos),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.hud_flux_format, uiState.meepFlux),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondary,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.hud_score_format, uiState.score),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.tertiary,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.hud_caught_format, uiState.caughtCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.accentGreen,
                                )
                                if (uiState.comboStreak >= 2) {
                                    Surface(
                                        color = palette.tertiary.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(4.dp),
                                        border = BorderStroke(1.dp, palette.tertiary),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.hud_combo_format, uiState.comboStreak),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.tertiary,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.isMicActive) {
                        MiniAudioBandBar(
                            bass = uiState.micBass,
                            mid = uiState.micMid,
                            treble = uiState.micTreble,
                            palette = palette,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 3.dp),
                        )
                    }
                }

                MeepOscilloscopeCard(
                    scopeHistory = scopeHistory,
                    frameTick = frameTick,
                    palette = palette,
                    modifier = Modifier
                        .width(120.dp)
                        .height(48.dp),
                )
            }
        }
    }
}

@Composable
private fun PaletteCyclePill(
    palette: ChaosPalette,
    onClick: () -> Unit,
) {
    Surface(
        color = ElevatedDeckNavy,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.7f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("palette_cycle_button"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(palette.primary))
            Box(Modifier.size(7.dp).clip(CircleShape).background(palette.secondary))
            Box(Modifier.size(7.dp).clip(CircleShape).background(palette.tertiary))
        }
    }
}

@Composable
private fun ModeSwitchPill(
    mode: AppMode,
    palette: ChaosPalette,
    onClick: () -> Unit,
) {
    val isTank = mode == AppMode.PROC_TANK
    val accent = if (isTank) palette.accentGreen else palette.secondary
    Surface(
        color = if (isTank) accent.copy(alpha = 0.22f) else ElevatedDeckNavy,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.2.dp, accent),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("mode_switch_button"),
    ) {
        Text(
            text = stringResource(if (isTank) R.string.mode_tank else R.string.mode_brain),
            style = MaterialTheme.typography.labelSmall,
            color = if (isTank) Color.White else accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MiniAudioBandBar(
    bass: Float,
    mid: Float,
    treble: Float,
    palette: ChaosPalette,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BandSegment("B", bass, palette.poolWave, Modifier.weight(1f))
        BandSegment("M", mid, palette.secondary, Modifier.weight(1f))
        BandSegment("T", treble, palette.tertiary, Modifier.weight(1f))
    }
}

@Composable
private fun BandSegment(label: String, value: Float, color: Color, modifier: Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(VoidObsidian),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value.coerceIn(0.04f, 1f))
                    .height(6.dp)
                    .background(color),
            )
        }
    }
}

@Composable
private fun MeepOscilloscopeCard(
    scopeHistory: Collection<Float>,
    frameTick: Long,
    palette: ChaosPalette,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = VoidObsidian,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.2.dp, palette.primary.copy(alpha = 0.8f)),
        modifier = modifier,
    ) {
        Box(modifier = Modifier.padding(4.dp)) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val unused = frameTick
                if (unused < 0L) return@Canvas
                val midY = size.height * 0.5f
                drawLine(
                    color = palette.primary.copy(alpha = 0.25f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1f,
                )
                val history = scopeHistory
                if (history.size > 1) {
                    val path = Path()
                    val lastIdx = (history.size - 1).toFloat()
                    var idx = 0
                    for (v in history) {
                        val px = (idx / lastIdx) * size.width
                        val clamped = v.coerceIn(-5.5f, 5.5f)
                        val py = midY - (clamped / 5.5f) * (size.height * 0.44f)
                        if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        idx++
                    }
                    drawPath(
                        path = path,
                        color = palette.oscilloscopeTrace,
                        style = Stroke(width = 2.2f, cap = StrokeCap.Round),
                    )
                }
            }
            Text(
                text = stringResource(R.string.hud_meep_scope),
                style = MaterialTheme.typography.labelSmall,
                color = palette.primary.copy(alpha = 0.78f),
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }
}
