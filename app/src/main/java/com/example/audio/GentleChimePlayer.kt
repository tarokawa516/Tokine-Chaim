package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.model.ChimeTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Synthesizes warm, gentle, stereo PCM chime tones with soft raised-cosine attacks
 * and natural acoustic overtone decay so chimes sound serene and never harsh.
 */
class GentleChimePlayer(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private var currentJob: Job? = null
    private var activeTrack: AudioTrack? = null

    fun playChime(
        tone: ChimeTone,
        volume: Float,
        isHourlyAccent: Boolean,
        vibrate: Boolean,
    ) {
        val clampedVolume = volume.coerceIn(0.05f, 1.0f)
        if (vibrate) {
            triggerGentleVibration(isHourlyAccent)
        }

        synchronized(lock) {
            currentJob?.cancel()
            stopAndReleaseActiveTrackLocked()
            currentJob = scope.launch {
                try {
                    val pcmData = synthesizeTone(tone, clampedVolume, isHourlyAccent)
                    playPcmBuffer(pcmData)
                } catch (_: CancellationException) {
                    // Normal cancellation when superseded by another chime/preview
                } catch (_: Throwable) {
                    // Fail safely if audio hardware is temporarily unavailable
                }
            }
        }
    }

    fun release() {
        synchronized(lock) {
            currentJob?.cancel()
            currentJob = null
            stopAndReleaseActiveTrackLocked()
        }
    }

    private fun stopAndReleaseActiveTrackLocked() {
        activeTrack?.let { track ->
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
            } catch (_: IllegalStateException) {
            } finally {
                try {
                    track.release()
                } catch (_: Throwable) {
                }
            }
        }
        activeTrack = null
    }

    private suspend fun playPcmBuffer(stereoPcm: ShortArray) {
        val byteSize = stereoPcm.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(maxOf(byteSize, minBuf))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return
        }

        synchronized(lock) {
            stopAndReleaseActiveTrackLocked()
            activeTrack = track
        }

        track.write(stereoPcm, 0, stereoPcm.size)
        track.play()

        val durationMs = ((stereoPcm.size / 2) * 1000L / SAMPLE_RATE) + 120L
        try {
            delay(durationMs)
        } finally {
            synchronized(lock) {
                if (activeTrack === track) {
                    stopAndReleaseActiveTrackLocked()
                } else {
                    try {
                        track.release()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    private data class NoteSpec(
        val freqHz: Double,
        val startSec: Double,
        val durationSec: Double,
        val gain: Double,
        val pan: Double, // -1.0 (left) to +1.0 (right)
        val attackSec: Double,
        val decayRate: Double,
        val partials: List<Pair<Double, Double>>, // (ratio, amplitude)
        val shimmerBeatHz: Double = 0.0,
    )

    private fun synthesizeTone(
        tone: ChimeTone,
        volume: Float,
        isHourlyAccent: Boolean,
    ): ShortArray {
        val notes = when (tone) {
            ChimeTone.FURIN -> buildFurinNotes(isHourlyAccent)
            ChimeTone.MOKKIN -> buildMokkinNotes(isHourlyAccent)
            ChimeTone.ORIN -> buildOrinNotes(isHourlyAccent)
            ChimeTone.SHIZUKU -> buildShizukuNotes(isHourlyAccent)
        }

        val totalSec = notes.maxOf { it.startSec + it.durationSec } + 0.15
        val totalFrames = (totalSec * SAMPLE_RATE).toInt()
        val leftMix = DoubleArray(totalFrames)
        val rightMix = DoubleArray(totalFrames)

        for (note in notes) {
            val startFrame = (note.startSec * SAMPLE_RATE).toInt().coerceAtLeast(0)
            val frameCount = (note.durationSec * SAMPLE_RATE).toInt()
            val endFrame = (startFrame + frameCount).coerceAtMost(totalFrames)
            val leftGain = cos((note.pan + 1.0) * PI / 4.0) * note.gain
            val rightGain = sin((note.pan + 1.0) * PI / 4.0) * note.gain

            for (frame in startFrame until endFrame) {
                val t = (frame - startFrame).toDouble() / SAMPLE_RATE
                val attackEnv = if (t < note.attackSec) {
                    0.5 * (1.0 - cos(PI * t / note.attackSec))
                } else {
                    1.0
                }
                val tailFadeStart = (note.durationSec - 0.12).coerceAtLeast(0.0)
                val tailFade = if (t > tailFadeStart) {
                    val u = ((t - tailFadeStart) / 0.12).coerceIn(0.0, 1.0)
                    0.5 * (1.0 + cos(PI * u))
                } else {
                    1.0
                }

                var sampleL = 0.0
                var sampleR = 0.0
                for ((idx, partial) in note.partials.withIndex()) {
                    val (ratio, amp) = partial
                    // Higher partials decay faster for a realistic, warm acoustic chime
                    val partialDecay = exp(-t * note.decayRate * (1.0 + idx * 0.55))
                    val freq = note.freqHz * ratio
                    val phase = 2.0 * PI * freq * t
                    val shimmer = if (note.shimmerBeatHz > 0.0 && idx == 0) {
                        val beatPhase = 2.0 * PI * (freq + note.shimmerBeatHz) * t
                        0.72 * sin(phase) + 0.28 * sin(beatPhase)
                    } else {
                        sin(phase)
                    }
                    // Subtle stereo spread on upper partials
                    val stereoDetune = if (idx > 0) sin(phase + 0.35 * idx) else shimmer
                    sampleL += amp * partialDecay * shimmer
                    sampleR += amp * partialDecay * stereoDetune
                }

                val env = attackEnv * tailFade
                leftMix[frame] += sampleL * env * leftGain
                rightMix[frame] += sampleR * env * rightGain
            }
        }

        val masterScale = volume.toDouble() * 0.68
        val pcm = ShortArray(totalFrames * 2)
        for (i in 0 until totalFrames) {
            // Soft tanh limiter keeps audio velvety smooth without hard clipping
            val l = tanh(leftMix[i] * masterScale)
            val r = tanh(rightMix[i] * masterScale)
            pcm[i * 2] = (l * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            pcm[i * 2 + 1] = (r * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return pcm
    }

    private fun buildFurinNotes(isHourly: Boolean): List<NoteSpec> {
        val glassPartials = listOf(1.0 to 1.0, 2.756 to 0.28, 5.404 to 0.08)
        return if (isHourly) {
            listOf(
                NoteSpec(659.25, 0.00, 2.2, 0.52, -0.22, 0.012, 1.85, glassPartials, 1.4),
                NoteSpec(880.00, 0.28, 2.4, 0.58, 0.12, 0.010, 1.75, glassPartials, 1.8),
                NoteSpec(1318.51, 0.58, 2.6, 0.46, 0.28, 0.010, 1.65, glassPartials, 2.1),
            )
        } else {
            listOf(
                NoteSpec(880.00, 0.00, 2.1, 0.56, -0.15, 0.010, 1.9, glassPartials, 1.6),
                NoteSpec(1318.51, 0.24, 2.2, 0.42, 0.20, 0.010, 1.8, glassPartials, 1.9),
            )
        }
    }

    private fun buildMokkinNotes(isHourly: Boolean): List<NoteSpec> {
        val woodPartials = listOf(1.0 to 1.0, 3.98 to 0.16, 2.0 to 0.08)
        return if (isHourly) {
            listOf(
                NoteSpec(523.25, 0.00, 1.4, 0.65, -0.25, 0.008, 3.1, woodPartials),
                NoteSpec(659.25, 0.20, 1.5, 0.62, -0.05, 0.008, 2.9, woodPartials),
                NoteSpec(783.99, 0.40, 1.7, 0.64, 0.15, 0.008, 2.7, woodPartials),
                NoteSpec(1046.50, 0.62, 2.0, 0.55, 0.28, 0.008, 2.4, woodPartials),
            )
        } else {
            listOf(
                NoteSpec(523.25, 0.00, 1.4, 0.65, -0.18, 0.008, 3.0, woodPartials),
                NoteSpec(783.99, 0.22, 1.7, 0.58, 0.18, 0.008, 2.6, woodPartials),
            )
        }
    }

    private fun buildOrinNotes(isHourly: Boolean): List<NoteSpec> {
        val bowlPartials = listOf(1.0 to 1.0, 2.0 to 0.34, 2.99 to 0.14, 4.18 to 0.06)
        return if (isHourly) {
            listOf(
                NoteSpec(440.00, 0.00, 3.0, 0.60, -0.12, 0.028, 1.05, bowlPartials, 1.5),
                NoteSpec(528.00, 0.72, 3.2, 0.58, 0.14, 0.028, 0.95, bowlPartials, 1.8),
            )
        } else {
            listOf(
                NoteSpec(528.00, 0.00, 2.9, 0.62, 0.0, 0.028, 1.05, bowlPartials, 1.6),
            )
        }
    }

    private fun buildShizukuNotes(isHourly: Boolean): List<NoteSpec> {
        val harpPartials = listOf(1.0 to 1.0, 2.0 to 0.22, 3.0 to 0.07)
        return if (isHourly) {
            listOf(
                NoteSpec(587.33, 0.00, 1.8, 0.58, -0.28, 0.015, 2.2, harpPartials, 0.8),
                NoteSpec(739.99, 0.18, 1.9, 0.56, -0.08, 0.015, 2.1, harpPartials, 0.9),
                NoteSpec(880.00, 0.36, 2.1, 0.58, 0.12, 0.015, 1.95, harpPartials, 1.0),
                NoteSpec(1174.66, 0.56, 2.4, 0.48, 0.28, 0.015, 1.8, harpPartials, 1.1),
            )
        } else {
            listOf(
                NoteSpec(587.33, 0.00, 1.7, 0.58, -0.16, 0.015, 2.2, harpPartials, 0.8),
                NoteSpec(880.00, 0.20, 2.0, 0.52, 0.16, 0.015, 1.95, harpPartials, 1.0),
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun triggerGentleVibration(isHourlyAccent: Boolean) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (isHourlyAccent) {
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 65L, 110L, 85L),
                        intArrayOf(0, 75, 0, 95),
                        -1,
                    )
                } else {
                    VibrationEffect.createOneShot(60L, 70)
                }
                vibrator.vibrate(effect)
            } else {
                vibrator.vibrate(if (isHourlyAccent) 110L else 60L)
            }
        } catch (_: Throwable) {
            // Ignore vibration failures on devices without haptic support
        }
    }

    companion object {
        private const val SAMPLE_RATE = 44_100
    }
}
