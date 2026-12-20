package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioSpectrumSnapshot
import com.example.audio.GlitchSynthEngine
import com.example.audio.MicFftAnalyzer
import com.example.audio.SynthSfx
import com.example.sensors.TiltSensorController
import com.example.simulation.AudioBandGains
import com.example.simulation.ChaosEventCallbacks
import com.example.simulation.ChaosSimulationEngine
import com.example.terrarium.ProcTelemetryReader
import com.example.terrarium.TerrariumSimulationEngine
import com.example.ui.theme.ChaosPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppMode {
    BRAIN,
    PROC_TANK,
}

enum class HudModeState {
    NOMINAL,
    MIC_RAVE,
    OVERDRIVE,
    TACO_RAIN,
}

data class MeepCoreUiState(
    val appMode: AppMode = AppMode.BRAIN,
    val palette: ChaosPalette = ChaosPalette.CYBER_NEON,
    val chaos: Float = 0.25f,
    val meepFlux: Float = 0f,
    val poolSplash: Float = 0.25f,
    val thirdEyeOpen: Float = 0.55f,
    val caughtCount: Int = 0,
    val comboStreak: Int = 0,
    val bestStreak: Int = 0,
    val score: Int = 0,
    val escapedCount: Int = 0,
    val modeState: HudModeState = HudModeState.NOMINAL,
    val isOverdrive: Boolean = false,
    val isTacoRain: Boolean = false,
    val isYoYoWhipping: Boolean = false,
    val isAutoYoYo: Boolean = false,
    val isAcidTrails: Boolean = false,
    val isTiltEnabled: Boolean = true,
    val isMicActive: Boolean = false,
    val isSfxMuted: Boolean = false,
    val isFrozen: Boolean = false,
    val cravingLabel: String = "TACOS",
    val freezeRemaining: Float = 0f,
    val freezeTotal: Float = 0f,
    val isTunerOpen: Boolean = false,
    val audioGains: AudioBandGains = AudioBandGains(),
    val micBass: Float = 0f,
    val micMid: Float = 0f,
    val micTreble: Float = 0f,
    val micPermissionDeniedNotice: Boolean = false,
    val tiltX: Float = 0f,
    val cpuPct: Float = 0f,
    val ramPct: Float = 0f,
    val entityCount: Int = 0,
    val tankBonkCount: Int = 0,
)

class MeepCoreViewModel(application: Application) : AndroidViewModel(application) {

    private val synth = GlitchSynthEngine()
    private val micAnalyzer = MicFftAnalyzer(application)
    private val tiltController = TiltSensorController(application)

    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = application.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        application.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val callbacks = object : ChaosEventCallbacks {
        override fun onPlaySfx(sfx: SynthSfx) = synth.play(sfx)
        override fun onHapticPulse(heavy: Boolean) = triggerHaptic(heavy)
    }

    val engine = ChaosSimulationEngine(callbacks)
    val terrariumEngine = TerrariumSimulationEngine(callbacks)
    private val procReader = ProcTelemetryReader(application)
    private var telemetryJob: Job? = null

    /** Incremented every 60 FPS frame so only the Canvas redraws at 60Hz while HUD throttles at ~15Hz. */
    var frameTick by mutableLongStateOf(0L)
        private set

    private val _uiState = MutableStateFlow(MeepCoreUiState())
    val uiState: StateFlow<MeepCoreUiState> = _uiState.asStateFlow()

    private var hudRefreshAccum: Float = 0f
    private var wantMicEnabled: Boolean = false

    fun onLifecycleResume() {
        synth.start()
        if (_uiState.value.isTiltEnabled) {
            tiltController.start()
        }
        if (wantMicEnabled && micAnalyzer.hasRecordPermission()) {
            val started = micAnalyzer.start(viewModelScope)
            engine.micReactiveActive = started
            _uiState.update { it.copy(isMicActive = started) }
        }
        startTelemetryPollingIfNeeded()
    }

    fun onLifecyclePause() {
        stopTelemetryPolling()
        tiltController.stop()
        micAnalyzer.stop()
        engine.micReactiveActive = false
        synth.pauseAll()
        engine.clearAllPointers()
        terrariumEngine.onPointerUp()
        _uiState.update { it.copy(isMicActive = false) }
    }

    private fun startTelemetryPollingIfNeeded() {
        if (_uiState.value.appMode != AppMode.PROC_TANK || telemetryJob?.isActive == true) return
        telemetryJob = viewModelScope.launch {
            while (isActive) {
                val snapshot = withContext(Dispatchers.Default) { procReader.read() }
                terrariumEngine.applyTelemetry(snapshot)
                delay(700L)
            }
        }
    }

    private fun stopTelemetryPolling() {
        telemetryJob?.cancel()
        telemetryJob = null
    }

    fun toggleAppMode() {
        val nextMode = if (_uiState.value.appMode == AppMode.BRAIN) AppMode.PROC_TANK else AppMode.BRAIN
        synth.play(SynthSfx.BOING)
        triggerHaptic(false)
        _uiState.update {
            it.copy(
                appMode = nextMode,
                isOverdrive = if (nextMode == AppMode.BRAIN) engine.overdriveTimer > 0f else terrariumEngine.overdriveTimer > 0f,
                isTacoRain = if (nextMode == AppMode.BRAIN) engine.tacoRainTimer > 0f else terrariumEngine.tacoRainTimer > 0f,
                isFrozen = if (nextMode == AppMode.BRAIN) engine.isFrozen else terrariumEngine.isFrozen,
                isAcidTrails = if (nextMode == AppMode.BRAIN) engine.acidTrails else terrariumEngine.acidTrails,
                isYoYoWhipping = if (nextMode == AppMode.BRAIN) engine.isYoYoWhipping else terrariumEngine.yoyoHuntActive,
            )
        }
        if (nextMode == AppMode.PROC_TANK) {
            startTelemetryPollingIfNeeded()
        } else {
            stopTelemetryPolling()
        }
    }

    fun stepFrame(dtSec: Float) {
        val spectrum = if (engine.micReactiveActive) {
            micAnalyzer.latestSpectrum
        } else {
            AudioSpectrumSnapshot()
        }
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.step(dtSec, spectrum, tiltController.tiltX, _uiState.value.audioGains)
        } else {
            engine.step(dtSec, spectrum, tiltController.tiltX)
        }
        frameTick++

        hudRefreshAccum += dtSec
        if (hudRefreshAccum >= 0.065f) {
            hudRefreshAccum = 0f
            syncUiState(spectrum)
        }
    }

    private fun syncUiState(spectrum: AudioSpectrumSnapshot) {
        val isTank = _uiState.value.appMode == AppMode.PROC_TANK
        val overdriveOn = if (isTank) terrariumEngine.overdriveTimer > 0f else engine.overdriveTimer > 0f
        val rainOn = if (isTank) terrariumEngine.tacoRainTimer > 0f else engine.tacoRainTimer > 0f
        val mode = when {
            rainOn -> HudModeState.TACO_RAIN
            overdriveOn -> HudModeState.OVERDRIVE
            engine.micReactiveActive && spectrum.overall > 0.14f -> HudModeState.MIC_RAVE
            else -> HudModeState.NOMINAL
        }
        _uiState.update { cur ->
            cur.copy(
                chaos = engine.chaos,
                meepFlux = engine.meepFlux,
                poolSplash = engine.poolSplash,
                thirdEyeOpen = engine.thirdEyeOpen,
                caughtCount = engine.caughtCount,
                comboStreak = engine.comboStreak,
                bestStreak = engine.bestStreak,
                score = engine.score,
                escapedCount = engine.escapedCount,
                modeState = mode,
                isOverdrive = overdriveOn,
                isTacoRain = rainOn,
                isYoYoWhipping = if (isTank) terrariumEngine.yoyoHuntActive else engine.isYoYoWhipping,
                isFrozen = if (isTank) terrariumEngine.isFrozen else engine.isFrozen,
                isAcidTrails = if (isTank) terrariumEngine.acidTrails else engine.acidTrails,
                cravingLabel = engine.craving.label,
                freezeRemaining = engine.freezeTimer,
                freezeTotal = engine.freezeDuration,
                micBass = spectrum.bass,
                micMid = spectrum.mid,
                micTreble = spectrum.treble,
                tiltX = if (isTank) terrariumEngine.currentTiltX else engine.currentTiltX,
                cpuPct = terrariumEngine.telemetry.cpuTotalPct,
                ramPct = terrariumEngine.telemetry.ramPct,
                entityCount = terrariumEngine.critters.size,
                tankBonkCount = terrariumEngine.bonkCount,
            )
        }
    }

    // ---- Deck & Tuner Actions ----

    fun selectPalette(palette: ChaosPalette) {
        synth.play(SynthSfx.BOING)
        triggerHaptic(false)
        _uiState.update { it.copy(palette = palette) }
    }

    fun cyclePalette() {
        selectPalette(_uiState.value.palette.next())
    }

    fun triggerOverdrive() {
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.triggerOverdrive()
        } else {
            engine.triggerOverdrive()
        }
        syncUiState(micAnalyzer.latestSpectrum)
    }

    fun triggerTacoRain() {
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.triggerTacoRain()
        } else {
            engine.triggerTacoRain()
        }
        syncUiState(micAnalyzer.latestSpectrum)
    }

    fun launchTacoMeteor() {
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.dropTacoAt()
        } else {
            engine.launchTacoMeteor()
        }
        syncUiState(micAnalyzer.latestSpectrum)
    }

    fun toggleTrails() {
        val isTank = _uiState.value.appMode == AppMode.PROC_TANK
        if (isTank) {
            terrariumEngine.acidTrails = !terrariumEngine.acidTrails
        } else {
            engine.acidTrails = !engine.acidTrails
        }
        synth.play(SynthSfx.BOING)
        triggerHaptic(false)
        _uiState.update {
            it.copy(isAcidTrails = if (isTank) terrariumEngine.acidTrails else engine.acidTrails)
        }
    }

    fun whipYoYo() {
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.whipYoYo()
        } else {
            engine.whipYoYo()
        }
        syncUiState(micAnalyzer.latestSpectrum)
    }

    fun toggleAutoYoYo() {
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.whipYoYo()
            _uiState.update { it.copy(isAutoYoYo = terrariumEngine.yoyoHuntActive) }
            return
        }
        engine.autoYoYoEnabled = !engine.autoYoYoEnabled
        synth.play(SynthSfx.BOING)
        triggerHaptic(false)
        _uiState.update { it.copy(isAutoYoYo = engine.autoYoYoEnabled) }
    }

    fun toggleTilt() {
        val next = !_uiState.value.isTiltEnabled
        engine.tiltEnabled = next
        terrariumEngine.tiltEnabled = next
        if (next) tiltController.start() else tiltController.stop()
        synth.play(SynthSfx.BOING)
        triggerHaptic(false)
        _uiState.update { it.copy(isTiltEnabled = next) }
    }

    fun toggleFreeze() {
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.toggleFreeze()
        } else {
            engine.toggleFreeze()
        }
        syncUiState(micAnalyzer.latestSpectrum)
    }

    fun breakFreeze() {
        if (_uiState.value.appMode == AppMode.PROC_TANK) {
            terrariumEngine.isFrozen = false
        } else {
            engine.breakFreeze()
        }
        syncUiState(micAnalyzer.latestSpectrum)
    }

    fun toggleMute() {
        val nextMuted = !synth.muted
        synth.muted = nextMuted
        if (!nextMuted) synth.play(SynthSfx.BOING)
        _uiState.update { it.copy(isSfxMuted = nextMuted) }
    }

    fun setTunerOpen(open: Boolean) {
        _uiState.update { it.copy(isTunerOpen = open) }
    }

    fun updateAudioGains(transform: (AudioBandGains) -> AudioBandGains) {
        val updated = transform(_uiState.value.audioGains)
        engine.audioGains = updated
        _uiState.update { it.copy(audioGains = updated) }
    }

    /** Returns true if mic was toggled directly, or false if the Activity must request RECORD_AUDIO first. */
    fun requestToggleMic(): Boolean {
        if (_uiState.value.isMicActive) {
            wantMicEnabled = false
            micAnalyzer.stop()
            engine.micReactiveActive = false
            synth.play(SynthSfx.BOING)
            _uiState.update { it.copy(isMicActive = false) }
            return true
        }
        if (micAnalyzer.hasRecordPermission()) {
            enableMicAfterPermissionGranted()
            return true
        }
        return false
    }

    fun onMicPermissionResult(granted: Boolean) {
        if (granted) {
            enableMicAfterPermissionGranted()
        } else {
            wantMicEnabled = false
            engine.micReactiveActive = false
            _uiState.update {
                it.copy(
                    isMicActive = false,
                    micPermissionDeniedNotice = true,
                )
            }
        }
    }

    fun dismissMicPermissionNotice() {
        _uiState.update { it.copy(micPermissionDeniedNotice = false) }
    }

    private fun enableMicAfterPermissionGranted() {
        wantMicEnabled = true
        val started = micAnalyzer.start(viewModelScope)
        engine.micReactiveActive = started
        synth.play(SynthSfx.ESCAPE)
        triggerHaptic(false)
        _uiState.update {
            it.copy(
                isMicActive = started,
                micPermissionDeniedNotice = false,
            )
        }
    }

    private fun triggerHaptic(heavy: Boolean) {
        val vib = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val dur = if (heavy) 38L else 14L
                val amp = if (heavy) 210 else 95
                vib.vibrate(VibrationEffect.createOneShot(dur, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(if (heavy) 35L else 12L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopTelemetryPolling()
        tiltController.stop()
        micAnalyzer.stop()
        synth.release()
    }
}
