package com.robomorse.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import com.robomorse.core.MorseRenderer
import com.robomorse.core.MorseTiming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Plays Morse with sample-accurate timing and reports, on the monotonic clock
 * (the same clock as touch events' uptime), when each character's sound ended.
 */
class AndroidMorsePlayer : MorsePlayer {

    private val sampleRate = 48_000

    @Volatile private var current: AudioTrack? = null

    @Volatile override var louder: Boolean = false

    private fun FloatArray.toPcm(): ShortArray = ShortArray(size) { i -> (this[i] * Short.MAX_VALUE).toInt().toShort() }

    /**
     * Plays [text] and suspends until it finishes. [onStarted] receives the playback
     * with character end times as soon as they are known (shortly after playback
     * starts), so the UI can accept answers while the sound is still playing.
     */
    override suspend fun play(
        text: String,
        timing: MorseTiming,
        pitchHz: Int,
        volume: Float,
        onStarted: (MorsePlayer.Playback) -> Unit,
    ): MorsePlayer.Playback = withContext(Dispatchers.Default) {
        val rendered = MorseRenderer.render(text, timing)
        val pcm = Tones.morse(rendered, pitchHz, volume, louder, sampleRate).toPcm()
        val track = newTrack(pcm.size)
        current?.let { runCatching { it.stop() } }
        current = track
        try {
            track.write(pcm, 0, pcm.size)
            val playCalledNs = System.nanoTime()
            track.play()
            val found = findStartNanos(track)
            val startNs = found ?: playCalledNs
            val ends = rendered.charEndMs.map { ms -> (startNs / 1_000_000L) + ms.toLong() }
            val playback = MorsePlayer.Playback(rendered, ends)
            withContext(Dispatchers.Main) { onStarted(playback) }
            val remaining = (startNs / 1_000_000L + rendered.totalMs.toLong()) - System.nanoTime() / 1_000_000L
            if (remaining > 0) delay(remaining + 30)
            playback
        } finally {
            runCatching { track.stop() }
            track.release()
            if (current === track) current = null
        }
    }

    /**
     * A short sound for a right answer (two quick rising notes) or a wrong one (two low
     * falling notes), pitched well away from the Morse tone so it isn't mistaken for it.
     * Phone speakers play the high notes much louder than the Morse tone, so those are quieter.
     */
    override suspend fun cue(right: Boolean, volume: Float) = withContext(Dispatchers.Default) {
        val pcm = Tones.cue(right, volume, sampleRate).toPcm()
        val track = newTrack(pcm.size)
        current?.let { runCatching { it.stop() } }
        current = track
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            delay(pcm.size * 1000L / sampleRate + 30)
        } finally {
            runCatching { track.stop() }
            track.release()
            if (current === track) current = null
        }
    }

    private fun newTrack(samples: Int): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(samples * 2)
        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        .build()

    override fun stop() {
        current?.let { runCatching { it.pause(); it.flush() } }
    }

    /** Uses AudioTimestamp to find when frame 0 was (or will be) presented. */
    private suspend fun findStartNanos(track: AudioTrack): Long? {
        val ts = AudioTimestamp()
        repeat(40) {
            if (track.getTimestamp(ts) && ts.framePosition > 0) {
                return ts.nanoTime - ts.framePosition * 1_000_000_000L / sampleRate
            }
            delay(5)
        }
        return null
    }
}
