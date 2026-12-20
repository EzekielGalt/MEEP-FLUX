package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

enum class SynthSfx {
    BOING,
    ZAP,
    SPLASH,
    OVERDRIVE,
    FREEZE,
    ESCAPE,
    TACO_RAIN,
    YOYO_WHIP,
    CATCH,
}

/**
 * Low-latency 44.1 kHz Stereo polyphonic PCM software mixer backed by a single persistent
 * AudioTrack in MODE_STREAM. Avoids per-tap MODE_STATIC buffer rejections and guarantees
 * punchy, overlapping glitch synth playback across all Android devices and emulators.
 */
class GlitchSynthEngine {

    companion object {
        private const val TAG = "GlitchSynthEngine"
        private const val SAMPLE_RATE = 44_100
        private const val CHUNK_FRAMES = 512 // ~11.6ms per stereo mix chunk
        private const val MAX_VOICES = 16
    }

    private class ActiveVoice(
        val samples: FloatArray,
        val panLeft: Float,
        val panRight: Float,
        var cursor: Int = 0,
    )

    private enum class WaveType { SINE, SAW, SQUARE }

    @Volatile
    var muted: Boolean = false
        set(value) {
            field = value
            if (value) voices.clear()
        }

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var released: Boolean = false

    private val voices = CopyOnWriteArrayList<ActiveVoice>()
    private val lifecycleLock = Any()
    private var mixerThread: Thread? = null

    private val buffers: Map<SynthSfx, FloatArray> = mapOf(
        SynthSfx.BOING to makeSweep(260.0, 780.0, 0.13, WaveType.SINE, 0.62),
        SynthSfx.ZAP to makeSweep(1050.0, 180.0, 0.16, WaveType.SAW, 0.55),
        SynthSfx.SPLASH to makeSplashNoise(0.22, 0.62),
        SynthSfx.OVERDRIVE to makeSweep(140.0, 46.0, 0.45, WaveType.SQUARE, 0.72),
        SynthSfx.FREEZE to makeSweep(660.0, 220.0, 0.30, WaveType.SINE, 0.58),
        SynthSfx.ESCAPE to makeSweep(540.0, 1120.0, 0.11, WaveType.SINE, 0.45),
        SynthSfx.TACO_RAIN to makeArpeggio(doubleArrayOf(330.0, 440.0, 554.37, 659.25, 880.0), 0.065, 0.65),
        SynthSfx.YOYO_WHIP to makeSweep(210.0, 920.0, 0.14, WaveType.SAW, 0.52),
        SynthSfx.CATCH to makeArpeggio(doubleArrayOf(587.33, 880.0, 1174.66), 0.048, 0.62),
    )

    fun start() {
        synchronized(lifecycleLock) {
            if (running || released) return
            running = true
            val thread = Thread({ runMixerLoop() }, "MeepGlitchSynthMixer").apply {
                priority = Thread.MAX_PRIORITY
                isDaemon = true
            }
            mixerThread = thread
            thread.start()
        }
    }

    fun play(sfx: SynthSfx) {
        if (muted || released) return
        if (!running) start()
        val buf = buffers[sfx] ?: return
        while (voices.size >= MAX_VOICES) {
            runCatching { voices.removeAt(0) }
        }
        // Subtle stereo spread so rapid Taco Rain & zap bursts sound wide and lively
        val pan = Random.nextFloat() * 0.4f - 0.2f
        val left = (1f - pan).coerceIn(0.6f, 1.0f)
        val right = (1f + pan).coerceIn(0.6f, 1.0f)
        voices.add(ActiveVoice(samples = buf, panLeft = left, panRight = right))
    }

    fun pauseAll() {
        voices.clear()
        synchronized(lifecycleLock) {
            running = false
            mixerThread?.interrupt()
            mixerThread = null
        }
    }

    fun release() {
        released = true
        pauseAll()
    }

    private fun runMixerLoop() {
        val track = createStreamTrack()
        if (track == null) {
            running = false
            return
        }

        val outChunk = ShortArray(CHUNK_FRAMES * 2)
        try {
            track.play()
            while (running && !released && !Thread.currentThread().isInterrupted) {
                if (muted || voices.isEmpty()) {
                    outChunk.fill(0)
                } else {
                    var i = 0
                    while (i < CHUNK_FRAMES) {
                        var sumL = 0f
                        var sumR = 0f
                        val iter = voices.iterator()
                        while (iter.hasNext()) {
                            val v = iter.next()
                            val idx = v.cursor
                            if (idx < v.samples.size) {
                                val s = v.samples[idx]
                                sumL += s * v.panLeft
                                sumR += s * v.panRight
                                v.cursor = idx + 1
                            }
                        }
                        // Soft saturation prevents harsh digital clipping during Taco Rain bursts
                        val satL = tanh(sumL.toDouble()).toFloat()
                        val satR = tanh(sumR.toDouble()).toFloat()
                        outChunk[i * 2] = (satL * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                        outChunk[i * 2 + 1] = (satR * 32767f).toInt().coerceIn(-32767, 32767).toShort()
                        i++
                    }
                    // Prune finished voices
                    for (v in voices) {
                        if (v.cursor >= v.samples.size) {
                            voices.remove(v)
                        }
                    }
                }

                val written = track.write(outChunk, 0, outChunk.size, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    Log.w(TAG, "AudioTrack write error: $written")
                    break
                }
            }
        } catch (_: InterruptedException) {
            // Normal pause/shutdown
        } catch (t: Throwable) {
            Log.w(TAG, "Mixer loop stopped: ${t.message}")
        } finally {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun createStreamTrack(): AudioTrack? {
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) {
                Log.w(TAG, "Invalid AudioTrack minBufferSize: $minBuf")
                return null
            }
            val bufferSize = maxOf(minBuf * 2, CHUNK_FRAMES * 4 * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferSize)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                Log.w(TAG, "AudioTrack failed to initialize (state=${track.state})")
                track.release()
                null
            } else {
                track
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not create AudioTrack: ${t.message}")
            null
        }
    }

    private fun makeSweep(
        f0: Double,
        f1: Double,
        durationSec: Double,
        wave: WaveType,
        volume: Double,
    ): FloatArray {
        val n = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(1)
        val out = FloatArray(n)
        var phase = 0.0
        val decayRate = 4.2 / max(0.05, durationSec)
        val attackSamples = (SAMPLE_RATE * 0.004).toInt().coerceAtLeast(1)
        for (i in 0 until n) {
            val u = i.toDouble() / n
            val t = i.toDouble() / SAMPLE_RATE
            val freq = f0 + (f1 - f0) * u
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val raw = when (wave) {
                WaveType.SINE -> sin(phase) + 0.18 * sin(phase * 2.0)
                WaveType.SQUARE -> 0.72 * sign(sin(phase)) + 0.28 * sin(phase * 0.5)
                WaveType.SAW -> 2.0 * ((phase / (2.0 * PI)) % 1.0) - 1.0
            }
            val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
            val env = attack * exp(-t * decayRate)
            out[i] = (raw * env * volume).toFloat()
        }
        return out
    }

    private fun makeArpeggio(freqs: DoubleArray, stepSec: Double, volume: Double): FloatArray {
        val stepN = (SAMPLE_RATE * stepSec).toInt().coerceAtLeast(1)
        val out = FloatArray(stepN * freqs.size)
        var offset = 0
        val attackSamples = (SAMPLE_RATE * 0.003).toInt().coerceAtLeast(1)
        for (f in freqs) {
            for (i in 0 until stepN) {
                val t = i.toDouble() / SAMPLE_RATE
                val s = sin(2.0 * PI * f * t)
                val raw = s + 0.35 * sign(s)
                val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val env = attack * exp(-t * 12.0)
                out[offset++] = (raw * env * volume).toFloat()
            }
        }
        return out
    }

    private fun makeSplashNoise(durationSec: Double, volume: Double): FloatArray {
        val n = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(1)
        val raw = DoubleArray(n) { Random.nextDouble(-1.0, 1.0) }
        val out = FloatArray(n)
        val decayRate = 4.6 / max(0.05, durationSec)
        val window = 14
        for (i in 0 until n) {
            var sum = 0.0
            var count = 0
            val start = (i - window / 2).coerceAtLeast(0)
            val end = (i + window / 2).coerceAtMost(n - 1)
            for (k in start..end) {
                sum += raw[k]
                count++
            }
            val smooth = sum / count
            val t = i.toDouble() / SAMPLE_RATE
            // Subtle bubbly resonant blip mixed into the splash noise
            val bloop = 0.25 * sin(2.0 * PI * (320.0 + 480.0 * (i.toDouble() / n)) * t)
            val env = exp(-t * decayRate)
            out[i] = ((smooth * 1.4 + bloop) * env * volume).toFloat()
        }
        return out
    }
}
