package com.example.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.canvas.ChaosBrainCanvas
import com.example.ui.canvas.ProcTerrariumCanvas
import com.example.ui.components.TelemetryHud
import com.example.ui.components.ThumbChaosDeck
import com.example.ui.components.TunerBottomSheet
import com.example.ui.theme.VoidObsidian
import com.example.viewmodel.AppMode
import com.example.viewmodel.MeepCoreUiState
import com.example.viewmodel.MeepCoreViewModel

@Composable
fun MeepCoreScreen(
    viewModel: MeepCoreViewModel,
    uiState: MeepCoreUiState,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val micDeniedMsg = stringResource(R.string.mic_permission_denied)

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onMicPermissionResult(granted)
    }

    val onToggleMic = remember(viewModel, micPermissionLauncher) {
        {
            val handledDirectly = viewModel.requestToggleMic()
            if (!handledDirectly) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    // Bind accelerometer, mic FFT, and synth pause/resume to Activity lifecycle
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onLifecycleResume()
                Lifecycle.Event.ON_PAUSE -> viewModel.onLifecyclePause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onLifecyclePause()
        }
    }

    // 60 FPS frame choreography loop
    LaunchedEffect(viewModel) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    viewModel.stepFrame(dt)
                }
                lastNanos = frameNanos
            }
        }
    }

    // Show non-blocking snackbar if microphone permission was denied
    LaunchedEffect(uiState.micPermissionDeniedNotice) {
        if (uiState.micPermissionDeniedNotice) {
            snackbarHostState.showSnackbar(micDeniedMsg)
            viewModel.dismissMicPermissionNotice()
        }
    }

    Scaffold(
        containerColor = VoidObsidian,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(VoidObsidian)
                .padding(innerPadding),
        ) {
            val isExpandedWide = maxWidth >= 720.dp && maxWidth > maxHeight

            Column(modifier = Modifier.fillMaxSize()) {
                TelemetryHud(
                    uiState = uiState,
                    scopeHistory = if (uiState.appMode == AppMode.PROC_TANK) {
                        viewModel.terrariumEngine.meepHistory
                    } else {
                        viewModel.engine.meepHistory
                    },
                    frameTick = viewModel.frameTick,
                    onToggleMode = viewModel::toggleAppMode,
                    onCyclePalette = viewModel::cyclePalette,
                    onOpenTuner = { viewModel.setTunerOpen(true) },
                )

                if (isExpandedWide) {
                    // Wide/Tablet Canonical Layout: Full-height Brain Field + Side Control Rail
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        PlayfieldWithFreezeOverlay(
                            viewModel = viewModel,
                            uiState = uiState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        Box(
                            modifier = Modifier
                                .width(310.dp)
                                .fillMaxHeight()
                                .navigationBarsPadding(),
                            contentAlignment = Alignment.Center,
                        ) {
                            ThumbChaosDeck(
                                uiState = uiState,
                                onOverdrive = viewModel::triggerOverdrive,
                                onTacoRain = viewModel::triggerTacoRain,
                                onLaunchTaco = viewModel::launchTacoMeteor,
                                onToggleTrails = viewModel::toggleTrails,
                                onWhipYoYo = viewModel::whipYoYo,
                                onToggleMic = onToggleMic,
                                onToggleTilt = viewModel::toggleTilt,
                                onToggleAutoYoYo = viewModel::toggleAutoYoYo,
                                onToggleFreeze = viewModel::toggleFreeze,
                                onToggleMute = viewModel::toggleMute,
                                isSideRail = true,
                            )
                        }
                    }
                } else {
                    // Mobile Portrait Layout: Full-bleed Canvas + Bottom Thumb Chaos Deck
                    PlayfieldWithFreezeOverlay(
                        viewModel = viewModel,
                        uiState = uiState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    ThumbChaosDeck(
                        uiState = uiState,
                        onOverdrive = viewModel::triggerOverdrive,
                        onTacoRain = viewModel::triggerTacoRain,
                        onLaunchTaco = viewModel::launchTacoMeteor,
                        onToggleTrails = viewModel::toggleTrails,
                        onWhipYoYo = viewModel::whipYoYo,
                        onToggleMic = onToggleMic,
                        onToggleTilt = viewModel::toggleTilt,
                        onToggleAutoYoYo = viewModel::toggleAutoYoYo,
                        onToggleFreeze = viewModel::toggleFreeze,
                        onToggleMute = viewModel::toggleMute,
                        isSideRail = false,
                    )
                }
            }

            if (uiState.isTunerOpen) {
                TunerBottomSheet(
                    uiState = uiState,
                    onDismiss = { viewModel.setTunerOpen(false) },
                    onSelectPalette = viewModel::selectPalette,
                    onUpdateGains = viewModel::updateAudioGains,
                    onToggleMic = onToggleMic,
                )
            }
        }
    }
}

@Composable
private fun PlayfieldWithFreezeOverlay(
    viewModel: MeepCoreViewModel,
    uiState: MeepCoreUiState,
    modifier: Modifier = Modifier,
) {
    val palette = uiState.palette
    Box(modifier = modifier) {
        if (uiState.appMode == AppMode.PROC_TANK) {
            ProcTerrariumCanvas(
                engine = viewModel.terrariumEngine,
                frameTick = viewModel.frameTick,
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ChaosBrainCanvas(
                engine = viewModel.engine,
                frameTick = viewModel.frameTick,
                palette = palette,
                modifier = Modifier.fillMaxSize(),
            )
        }

        AnimatedVisibility(
            visible = uiState.isFrozen && uiState.appMode == AppMode.BRAIN,
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                color = Color(0xEE100B22),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.5.dp, palette.tertiary),
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = viewModel::breakFreeze)
                    .testTag("craving_freeze_banner"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.freeze_title_format, uiState.cravingLabel),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.tertiary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(
                            R.string.freeze_subtitle_format,
                            uiState.freezeRemaining,
                            uiState.freezeTotal,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
