package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

data class AudioSpectrumSnapshot(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val overall: Float = 0f,
    val bassKick: Boolean = false,
    val trebleSpike: Boolean = false,
    val haloBins: FloatArray = FloatArray(18),
)

/**
 * Live microphone AudioRecord + 512-point Cooley-Tukey Radix-2 FFT analyzer.
 * Splits live microphone/music input into Bass (20-250 Hz), Mid (250-2000 Hz),
 * and Treble (2000-8000 Hz) plus 18 log-spaced halo bins for real-time chaos modulation.
 */
class MicFftAnalyzer(private val context: Context) {

    companion object {
        private const val SAMPLE_RATE = 22_050
        private const val FFT_SIZE = 512 // ~43 Hz per bin, ~23ms frame window
        private const val HALO_BAND_COUNT = 18
    }

    @Volatile
    var latestSpectrum: AudioSpectrumSnapshot = AudioSpectrumSnapshot()
        private set

    @Volatile
    var isRunning: Boolean = false
        private set

    private var job: Job? = null

    private val hannWindow = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))
    }

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun start(scope: CoroutineScope): Boolean {
        if (isRunning) return true
        if (!hasRecordPermission()) return false

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return false

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, FFT_SIZE * 4),
            )
        } catch (_: SecurityException) {
            return false
        } catch (_: Throwable) {
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return false
        }

        isRunning = true
        job = scope.launch(Dispatchers.Default) {
            val pcm = ShortArray(FFT_SIZE)
            val real = DoubleArray(FFT_SIZE)
            val imag = DoubleArray(FFT_SIZE)
            val mag = FloatArray(FFT_SIZE / 2)
            val smoothHalo = FloatArray(HALO_BAND_COUNT)

            var smoothBass = 0f
            var smoothMid = 0f
            var smoothTreble = 0f
            var avgBass = 0.08f
            var avgTreble = 0.08f

            try {
                recorder.startRecording()
                while (isActive && isRunning) {
                    val read = recorder.read(pcm, 0, FFT_SIZE)
                    if (read <= 0) continue

                    for (i in 0 until FFT_SIZE) {
                        val s = if (i < read) pcm[i] / 32768.0 else 0.0
                        real[i] = s * hannWindow[i]
                        imag[i] = 0.0
                    }

                    fftRadix2(real, imag)

                    val half = FFT_SIZE / 2
                    for (k in 0 until half) {
                        val m = sqrt(real[k] * real[k] + imag[k] * imag[k]).toFloat() / (FFT_SIZE * 0.18f)
                        mag[k] = m
                    }

                    // Bin frequency = k * (22050 / 512) ≈ k * 43.07 Hz
                    // Bass: bins 1..6 (~43–258 Hz)
                    // Mid:  bins 7..46 (~300–1980 Hz)
                    // Treble: bins 47..186 (~2020–8010 Hz)
                    val rawBass = normalizeEnergy(averageRange(mag, 1, 6), 1.45f)
                    val rawMid = normalizeEnergy(averageRange(mag, 7, 46), 1.85f)
                    val rawTreble = normalizeEnergy(averageRange(mag, 47, 186), 2.40f)

                    smoothBass = smooth(smoothBass, rawBass)
                    smoothMid = smooth(smoothMid, rawMid)
                    smoothTreble = smooth(smoothTreble, rawTreble)

                    val bassKick = rawBass > (avgBass * 1.65f + 0.22f) && rawBass > 0.34f
                    val trebleSpike = rawTreble > (avgTreble * 1.70f + 0.20f) && rawTreble > 0.32f
                    avgBass = avgBass * 0.94f + rawBass * 0.06f
                    avgTreble = avgTreble * 0.94f + rawTreble * 0.06f

                    // 18 log-spaced bins from bin 1..185 for the glowing brain FFT halo
                    val haloCopy = FloatArray(HALO_BAND_COUNT)
                    val minBin = 1.0
                    val maxBin = 185.0
                    for (b in 0 until HALO_BAND_COUNT) {
                        val u0 = b.toDouble() / HALO_BAND_COUNT
                        val u1 = (b + 1).toDouble() / HALO_BAND_COUNT
                        val startBin = (minBin * Math.pow(maxBin / minBin, u0)).toInt().coerceIn(1, half - 1)
                        val endBin = (minBin * Math.pow(maxBin / minBin, u1)).toInt().coerceIn(startBin, half - 1)
                        val bandRaw = normalizeEnergy(averageRange(mag, startBin, endBin), 1.9f)
                        smoothHalo[b] = smooth(smoothHalo[b], bandRaw)
                        haloCopy[b] = smoothHalo[b]
                    }

                    val overall = ((smoothBass + smoothMid + smoothTreble) / 3f).coerceIn(0f, 1f)
                    latestSpectrum = AudioSpectrumSnapshot(
                        bass = smoothBass,
                        mid = smoothMid,
                        treble = smoothTreble,
                        overall = overall,
                        bassKick = bassKick,
                        trebleSpike = trebleSpike,
                        haloBins = haloCopy,
                    )
                }
            } catch (_: Throwable) {
                // Gracefully stop on audio interruption
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                isRunning = false
                latestSpectrum = AudioSpectrumSnapshot()
            }
        }
        return true
    }

    fun stop() {
        isRunning = false
        job?.cancel()
        job = null
        latestSpectrum = AudioSpectrumSnapshot()
    }

    private fun averageRange(arr: FloatArray, start: Int, end: Int): Float {
        val s = start.coerceIn(0, arr.lastIndex)
        val e = end.coerceIn(s, arr.lastIndex)
        var sum = 0f
        for (i in s..e) sum += arr[i]
        return sum / (e - s + 1)
    }

    private fun normalizeEnergy(raw: Float, boost: Float): Float {
        // Gentle log-like compression with noise gate so quiet rooms stay calm and music pops
        val gated = (raw - 0.012f).coerceAtLeast(0f) * boost
        return (ln(1.0 + gated * 6.5) / ln(7.5)).toFloat().coerceIn(0f, 1f)
    }

    private fun smooth(prev: Float, target: Float): Float {
        val alpha = if (target > prev) 0.48f else 0.16f
        return prev + (target - prev) * alpha
    }

    /** Standard in-place iterative Cooley-Tukey Radix-2 FFT. */
    private fun fftRadix2(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            var i = 0
            while (i < n) {
                var wR = 1.0
                var wI = 0.0
                val half = len shr 1
                for (k in 0 until half) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + half] * wR - imag[i + k + half] * wI
                    val vI = real[i + k + half] * wI + imag[i + k + half] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + half] = uR - vR
                    imag[i + k + half] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
