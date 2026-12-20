package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.simulation.AudioBandGains
import com.example.ui.theme.ChaosPalette
import com.example.ui.theme.DeepLabNavy
import com.example.ui.theme.ElevatedDeckNavy
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.MeepCoreUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TunerBottomSheet(
    uiState: MeepCoreUiState,
    onDismiss: () -> Unit,
    onSelectPalette: (ChaosPalette) -> Unit,
    onUpdateGains: ((AudioBandGains) -> AudioBandGains) -> Unit,
    onToggleMic: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = uiState.palette

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepLabNavy,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Banner Header with Generated Lab Artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_tuner_banner_1796869961444),
                    contentDescription = stringResource(R.string.cd_tuner_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.25f), VoidObsidian.copy(alpha = 0.88f))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.tuner_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.primary,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_tuner_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_tuner),
                            tint = Color.White,
                        )
                    }
                }
            }

            // Section 1: Live 4-Theme Palette Selector
            Text(
                text = stringResource(R.string.tuner_section_palettes),
                style = MaterialTheme.typography.titleSmall,
                color = palette.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (theme in ChaosPalette.entries) {
                    val selected = theme == palette
                    Surface(
                        color = if (selected) theme.primary.copy(alpha = 0.22f) else ElevatedDeckNavy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Color.White else theme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectPalette(theme) }
                            .testTag("palette_option_${theme.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(theme.primary))
                                Box(Modifier.size(10.dp).clip(CircleShape).background(theme.secondary))
                                Box(Modifier.size(10.dp).clip(CircleShape).background(theme.tertiary))
                            }
                            Text(
                                text = stringResource(theme.labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Section 2: Real-Time Mic FFT Frequency Band Sliders
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.tuner_section_fft),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.secondary,
                )
                Surface(
                    color = if (uiState.isMicActive) palette.primary.copy(alpha = 0.25f) else ElevatedDeckNavy,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, palette.primary),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleMic)
                        .testTag("tuner_mic_toggle"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = stringResource(R.string.btn_mic),
                            tint = palette.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (uiState.isMicActive) "MIC LIVE" else "ENABLE MIC",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }

            if (!uiState.isMicActive) {
                Text(
                    text = stringResource(R.string.tuner_mic_inactive_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            BandGainSliderRow(
                label = stringResource(R.string.tuner_bass_label),
                value = uiState.audioGains.bassToPoolGain,
                liveLevel = uiState.micBass,
                valueRange = 0f..2.5f,
                accentColor = palette.poolWave,
                testTagName = "slider_bass_gain",
                onValueChange = { v -> onUpdateGains { it.copy(bassToPoolGain = v) } },
            )

            BandGainSliderRow(
                label = stringResource(R.string.tuner_mid_label),
                value = uiState.audioGains.midToChaosGain,
                liveLevel = uiState.micMid,
                valueRange = 0f..2.5f,
                accentColor = palette.secondary,
                testTagName = "slider_mid_gain",
                onValueChange = { v -> onUpdateGains { it.copy(midToChaosGain = v) } },
            )

            BandGainSliderRow(
                label = stringResource(R.string.tuner_treble_label),
                value = uiState.audioGains.trebleToLightningGain,
                liveLevel = uiState.micTreble,
                valueRange = 0f..2.5f,
                accentColor = palette.tertiary,
                testTagName = "slider_treble_gain",
                onValueChange = { v -> onUpdateGains { it.copy(trebleToLightningGain = v) } },
            )

            // Section 3: Tilt Physics & Gestures
            Text(
                text = stringResource(R.string.tuner_section_physics),
                style = MaterialTheme.typography.titleSmall,
                color = palette.tertiary,
            )

            BandGainSliderRow(
                label = stringResource(R.string.tuner_tilt_label),
                value = uiState.audioGains.tiltStrength,
                liveLevel = kotlin.math.abs(uiState.tiltX).coerceIn(0f, 1f),
                valueRange = 0f..2.0f,
                accentColor = palette.accentGreen,
                testTagName = "slider_tilt_strength",
                onValueChange = { v -> onUpdateGains { it.copy(tiltStrength = v) } },
            )

            Surface(
                color = ElevatedDeckNavy,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(stringResource(R.string.tuner_gesture_1), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.tuner_gesture_2), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.tuner_gesture_3), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.tuner_gesture_4), style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun BandGainSliderRow(
    label: String,
    value: Float,
    liveLevel: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    testTagName: String,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.tuner_gain_format, value),
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
            )
        }
        // Live real-time VU meter bar for this band
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(VoidObsidian),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(liveLevel.coerceIn(0.02f, 1f))
                    .height(5.dp)
                    .background(accentColor),
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accentColor,
                inactiveTrackColor = VoidObsidian,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTagName),
        )
    }
}
