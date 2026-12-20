package com.robomorse.app.audio

import com.robomorse.core.MorseTiming
import com.robomorse.core.RenderedText
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Plays Morse and reports, on the [com.robomorse.app.uptimeMs] clock, when each
 * character's sound ended, so answers can be timed against it.
 */
interface MorsePlayer {
    data class Playback(val rendered: RenderedText, val charEndUptimeMs: List<Long>)

    /** Soft-clipped "louder" tone for noisy places (a setting). */
    var louder: Boolean

    /**
     * Plays [text] and suspends until it finishes. [onStarted] receives the playback with
     * character end times as soon as they are known, so answers can be taken while the
     * sound is still playing.
     */
    suspend fun play(
        text: String,
        timing: MorseTiming,
        pitchHz: Int,
        volume: Float,
        onStarted: (Playback) -> Unit = {},
    ): Playback

    /** A short sound for a right or wrong answer. */
    suspend fun cue(right: Boolean, volume: Float)

    fun stop()
}

/** A continuous tone that follows a key: set [keyed] and it starts or stops at once. */
interface Sidetone {
    var keyed: Boolean
    var pitchHz: Int
    var volume: Float
    var louder: Boolean

    /** Approximate output delay, for display. */
    val bufferMs: Int
    fun start()
    fun stop()
}

/** Text-to-speech. */
interface Speaker {
    /** Says [text] and suspends until it has been said. False if it can't speak. */
    suspend fun say(text: String): Boolean
    fun stop()
    fun shutdown()
}

/** What came of one turn of listening. */
sealed interface Heard {
    /** The recognizer's guesses, best first. */
    data class Words(val guesses: List<String>) : Heard
    /** Nothing was said before the recognizer gave up. */
    data object Silence : Heard
    /** Something was said but not understood. */
    data object NoMatch : Heard
    data class Failed(val code: Int, val kind: VoiceError = VoiceError.OTHER) : Heard
}

/** Why speech recognition failed, in terms every platform can report. */
enum class VoiceError { NETWORK, PERMISSION, BUSY, CLIENT, OTHER }

/** Listens for one spoken answer. */
interface VoiceListener {
    /** Whether speech recognition can work here at all. */
    val available: Boolean
    /** True if recognition happens on the device, not on a server. */
    val onDevice: Boolean
    suspend fun listen(onReady: () -> Unit = {}, acceptEarly: (List<String>) -> Boolean = { false }): Heard
    fun stop()
    fun release()
}

/** The sounds themselves, as samples from -1 to 1, shared by every platform's player. */
object Tones {
    private const val RAMP_MS = 5.0

    /** [rendered] Morse at [pitchHz], with raised-cosine edges to avoid clicks, plus 50 ms of silence. */
    fun morse(rendered: RenderedText, pitchHz: Int, volume: Float, louder: Boolean, sampleRate: Int): FloatArray {
        val totalSamples = (rendered.totalMs * sampleRate / 1000).roundToInt() + sampleRate / 20
        val pcm = FloatArray(totalSamples)
        val rampSamples = (RAMP_MS * sampleRate / 1000).roundToInt().coerceAtLeast(1)
        val amp = Loudness.gain(volume)
        var t = 0.0
        for (seg in rendered.segments) {
            val start = (t * sampleRate / 1000).roundToInt()
            val end = ((t + seg.durationMs) * sampleRate / 1000).roundToInt().coerceAtMost(totalSamples)
            if (seg.on) {
                val n = end - start
                for (i in 0 until n) {
                    val env = when {
                        i < rampSamples -> 0.5 * (1 - cos(PI * i / rampSamples))
                        i >= n - rampSamples -> 0.5 * (1 - cos(PI * (n - i) / rampSamples))
                        else -> 1.0
                    }
                    val s = Loudness.shape(sin(2 * PI * pitchHz * (start + i) / sampleRate), louder)
                    pcm[start + i] = (amp * env * s).toFloat()
                }
            }
            t += seg.durationMs
        }
        return pcm
    }

    /**
     * Two quick rising notes for a right answer, two low falling ones for a wrong one,
     * pitched well away from the Morse tone. Phone speakers play the high notes much
     * louder, so those are quieter.
     */
    fun cue(right: Boolean, volume: Float, sampleRate: Int): FloatArray {
        val notes = if (right) listOf(988 to 70, 1319 to 110) else listOf(330 to 130, 220 to 200)
        val amp = Loudness.gain(volume) * (if (right) 0.35 else 0.7)
        val ramp = (RAMP_MS * sampleRate / 1000).roundToInt()
        val gap = sampleRate * 25 / 1000
        val pcm = FloatArray(notes.sumOf { (_, ms) -> ms * sampleRate / 1000 + gap } + sampleRate / 20)
        var pos = 0
        for ((hz, ms) in notes) {
            val n = ms * sampleRate / 1000
            for (i in 0 until n) {
                val env = when {
                    i < ramp -> 0.5 * (1 - cos(PI * i / ramp))
                    i >= n - ramp -> 0.5 * (1 - cos(PI * (n - i) / ramp))
                    else -> 1.0
                }
                pcm[pos + i] = (amp * env * sin(2 * PI * hz * i / sampleRate)).toFloat()
            }
            pos += n + gap
        }
        return pcm
    }
}
