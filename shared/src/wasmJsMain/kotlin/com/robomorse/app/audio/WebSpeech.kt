@file:OptIn(ExperimentalWasmJsInterop::class)

package com.robomorse.app.audio

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private fun speechAvailable(): Boolean = js("typeof globalThis.speechSynthesis !== 'undefined'")

private fun speak(text: String, done: (Boolean) -> Unit) {
    js(
        """{
            const u = new SpeechSynthesisUtterance(text);
            u.lang = 'en-US';
            u.rate = 1.05;
            u.onend = () => done(true);
            u.onerror = () => done(false);
            speechSynthesis.speak(u);
        }""",
    )
}

private fun cancelSpeech() {
    js("if (globalThis.speechSynthesis) speechSynthesis.cancel()")
}

/** Speaks with the browser's own voices (the Web Speech API). */
class WebSpeaker : Speaker {
    override suspend fun say(text: String): Boolean {
        if (!speechAvailable() || text.isBlank()) return false
        return suspendCancellableCoroutine { cont ->
            speak(text) { ok -> if (cont.isActive) cont.resume(ok) }
            cont.invokeOnCancellation { cancelSpeech() }
        }
    }

    override fun stop() = cancelSpeech()
    override fun shutdown() = cancelSpeech()
}

private fun recognitionAvailable(): Boolean =
    js("typeof (globalThis.SpeechRecognition || globalThis.webkitSpeechRecognition) !== 'undefined'")

/**
 * Starts one turn of recognition. [event] gets ("ready", ""), ("partial", guesses),
 * ("final", guesses), ("error", code) and finally ("end", ""); guesses are separated by newlines.
 */
private fun startRecognition(event: (String, String) -> Unit): JsAny = js(
    """(() => {
        const R = globalThis.SpeechRecognition || globalThis.webkitSpeechRecognition;
        const r = new R();
        r.lang = 'en-US';
        r.interimResults = true;
        r.maxAlternatives = 5;
        r.continuous = false;
        r.onaudiostart = () => event('ready', '');
        r.onresult = (e) => {
            const res = e.results[e.results.length - 1];
            const list = [];
            for (let i = 0; i < res.length; i++) list.push(res[i].transcript);
            event(res.isFinal ? 'final' : 'partial', list.join('\n'));
        };
        r.onnomatch = () => event('final', '');
        r.onerror = (e) => event('error', String(e.error));
        r.onend = () => event('end', '');
        r.start();
        return r;
    })()""",
)

private fun abortRecognition(r: JsAny) {
    js("try { r.abort(); } catch (e) {}")
}

/**
 * Listens with the browser's speech recognition where it has one (Chrome and Edge do,
 * using an online service; Firefox doesn't). Say it is hidden where it isn't available.
 */
class WebVoiceListener : VoiceListener {
    private var current: JsAny? = null

    override val available: Boolean get() = recognitionAvailable()
    override val onDevice: Boolean get() = false

    override suspend fun listen(onReady: () -> Unit, acceptEarly: (List<String>) -> Boolean): Heard =
        suspendCancellableCoroutine { cont ->
            var result: Heard? = null
            fun finish(h: Heard) {
                if (cont.isActive) cont.resume(h)
            }
            val r = startRecognition { kind, data ->
                val guesses = data.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                when (kind) {
                    "ready" -> onReady()
                    "partial" -> if (guesses.isNotEmpty() && acceptEarly(guesses)) {
                        finish(Heard.Words(guesses))
                        current?.let(::abortRecognition)
                    }
                    "final" -> result = if (guesses.isEmpty()) Heard.NoMatch else Heard.Words(guesses)
                    "error" -> result = when (data) {
                        "no-speech" -> Heard.Silence
                        "aborted" -> result ?: Heard.Silence
                        "network" -> Heard.Failed(1, VoiceError.NETWORK)
                        "not-allowed", "service-not-allowed" -> Heard.Failed(2, VoiceError.PERMISSION)
                        "audio-capture" -> Heard.Failed(3, VoiceError.PERMISSION)
                        else -> Heard.Failed(4, VoiceError.OTHER)
                    }
                    "end" -> finish(result ?: Heard.Silence)
                }
            }
            current = r
            cont.invokeOnCancellation { abortRecognition(r) }
        }

    override fun stop() {
        current?.let(::abortRecognition)
        current = null
    }

    override fun release() = stop()
}
