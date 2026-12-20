@file:OptIn(ExperimentalWasmJsInterop::class)

package com.robomorse.app.audio

import com.robomorse.app.uptimeMs
import com.robomorse.core.MorseRenderer
import com.robomorse.core.MorseTiming
import kotlinx.coroutines.delay

// Small bridges to the Web Audio API. One AudioContext serves the whole page; browsers let
// it make sound once the learner has clicked or pressed a key on the page.

private fun audioContext(): JsAny =
    js("(globalThis.__roboMorseAudio ||= new (globalThis.AudioContext || globalThis.webkitAudioContext)({ latencyHint: 'interactive' }))")

private fun resumeContext(ctx: JsAny) {
    js("if (ctx.state !== 'running') ctx.resume().catch(() => {})")
}

private fun currentTime(ctx: JsAny): Double = js("ctx.currentTime")
private fun sampleRate(ctx: JsAny): Int = js("ctx.sampleRate")

/** Output delay in ms: what the device adds after the context's clock. */
private fun latencyMs(ctx: JsAny): Double = js("((ctx.outputLatency || 0) + (ctx.baseLatency || 0)) * 1000")

private fun newBuffer(ctx: JsAny, frames: Int, rate: Int): JsAny = js("ctx.createBuffer(1, frames, rate)")
private fun channelData(buffer: JsAny): JsAny = js("buffer.getChannelData(0)")
private fun setSample(data: JsAny, i: Int, v: Float) {
    js("data[i] = v")
}

private fun startBuffer(ctx: JsAny, buffer: JsAny, at: Double): JsAny =
    js("(() => { const s = ctx.createBufferSource(); s.buffer = buffer; s.connect(ctx.destination); s.start(at); return s; })()")

private fun stopSource(source: JsAny) {
    js("try { source.stop(); source.disconnect(); } catch (e) {}")
}

private fun FloatArray.toBuffer(ctx: JsAny, rate: Int): JsAny {
    val buffer = newBuffer(ctx, size.coerceAtLeast(1), rate)
    val data = channelData(buffer)
    for (i in indices) setSample(data, i, this[i])
    return buffer
}

/** Plays Morse and cues from buffers made by [Tones], the same sound as on Android. */
class WebMorsePlayer : MorsePlayer {
    override var louder: Boolean = false
    private var current: JsAny? = null

    // A lower rate than the device's keeps the buffers quick to fill; the browser resamples.
    private val rate = 24_000

    override suspend fun play(
        text: String,
        timing: MorseTiming,
        pitchHz: Int,
        volume: Float,
        onStarted: (MorsePlayer.Playback) -> Unit,
    ): MorsePlayer.Playback {
        val ctx = audioContext()
        resumeContext(ctx)
        val rendered = MorseRenderer.render(text, timing)
        val buffer = Tones.morse(rendered, pitchHz, volume, louder, rate).toBuffer(ctx, rate)
        current?.let(::stopSource)
        // Start a moment ahead, so the start time is exact, and work out when that is on the page's clock.
        val lead = 0.04
        val now = currentTime(ctx)
        val source = startBuffer(ctx, buffer, now + lead)
        current = source
        val startMs = uptimeMs() + (lead * 1000 + latencyMs(ctx)).toLong()
        try {
            val playback = MorsePlayer.Playback(rendered, rendered.charEndMs.map { startMs + it.toLong() })
            onStarted(playback)
            val remaining = startMs + rendered.totalMs.toLong() - uptimeMs()
            if (remaining > 0) delay(remaining + 30)
            return playback
        } finally {
            stopSource(source)
            if (current === source) current = null
        }
    }

    override suspend fun cue(right: Boolean, volume: Float) {
        val ctx = audioContext()
        resumeContext(ctx)
        val pcm = Tones.cue(right, volume, rate)
        current?.let(::stopSource)
        val source = startBuffer(ctx, pcm.toBuffer(ctx, rate), currentTime(ctx))
        current = source
        try {
            delay(pcm.size * 1000L / rate + 30)
        } finally {
            stopSource(source)
            if (current === source) current = null
        }
    }

    override fun stop() {
        current?.let(::stopSource)
        current = null
    }
}

private fun newSidetone(ctx: JsAny, curve: JsAny): JsAny = js(
    """(() => {
        const osc = ctx.createOscillator();
        const shaper = ctx.createWaveShaper();
        shaper.curve = curve;
        const gain = ctx.createGain();
        gain.gain.value = 0;
        osc.connect(shaper); shaper.connect(gain); gain.connect(ctx.destination);
        osc.start();
        return { osc, shaper, gain };
    })()""",
)

private fun setSidetonePitch(ctx: JsAny, tone: JsAny, hz: Int) {
    js("tone.osc.frequency.setValueAtTime(hz, ctx.currentTime)")
}

/** Ramps to [level] with a ~5 ms edge (a time constant of 1.5 ms), so keying doesn't click. */
private fun setSidetoneLevel(ctx: JsAny, tone: JsAny, level: Double) {
    js("{ const g = tone.gain.gain; g.cancelScheduledValues(ctx.currentTime); g.setTargetAtTime(level, ctx.currentTime, 0.0015); }")
}

private fun setSidetoneCurve(tone: JsAny, curve: JsAny) {
    js("tone.shaper.curve = curve")
}

private fun closeSidetone(tone: JsAny) {
    js("try { tone.osc.stop(); tone.gain.disconnect(); } catch (e) {}")
}

private fun newCurve(n: Int): JsAny = js("new Float32Array(n)")

/**
 * The key's tone: an oscillator that runs while sending, with its level switched by [keyed].
 * A wave shaper applies the same "louder" shaping as the Android tone.
 */
class WebSidetone : Sidetone {
    private var tone: JsAny? = null

    override var keyed: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            apply()
        }
    override var pitchHz: Int = 600
        set(value) {
            field = value
            tone?.let { setSidetonePitch(audioContext(), it, value) }
        }
    override var volume: Float = 0.8f
        set(value) {
            field = value
            apply()
        }
    override var louder: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            tone?.let { setSidetoneCurve(it, curve()) }
        }

    override val bufferMs: Int
        get() = latencyMs(audioContext()).toInt()

    private fun curve(): JsAny {
        val n = 1025
        val c = newCurve(n)
        for (i in 0 until n) {
            val x = i * 2.0 / (n - 1) - 1.0
            setSample(c, i, Loudness.shape(x, louder).toFloat())
        }
        return c
    }

    private fun apply() {
        val t = tone ?: return
        setSidetoneLevel(audioContext(), t, if (keyed) Loudness.gain(volume) else 0.0)
    }

    override fun start() {
        if (tone != null) return
        val ctx = audioContext()
        resumeContext(ctx)
        tone = newSidetone(ctx, curve()).also { setSidetonePitch(ctx, it, pitchHz) }
    }

    override fun stop() {
        keyed = false
        tone?.let(::closeSidetone)
        tone = null
    }
}
