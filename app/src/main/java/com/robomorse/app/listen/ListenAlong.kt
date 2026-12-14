package com.robomorse.app.listen

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.robomorse.app.AppContainer
import com.robomorse.app.data.Settings
import com.robomorse.core.Curriculum
import com.robomorse.core.ListenDrill
import com.robomorse.core.MorseTiming
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ListenState(
    val running: Boolean = false,
    /** What is playing now, or null between items. */
    val text: String? = null,
    /** True once the name has been said (or straight away when the name comes first). */
    val revealed: Boolean = false,
    val items: Int = 0,
    val startedAt: Long = 0,
    val problem: String? = null,
)

/**
 * Listen along, run from the app rather than a screen so it keeps going with the phone
 * locked or another app in front. [ListenService] keeps the process alive meanwhile.
 */
class ListenAlong(private val app: Context, private val c: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val _state = MutableStateFlow(ListenState())
    val state: StateFlow<ListenState> = _state

    fun start() {
        if (job?.isActive == true) return
        _state.value = ListenState(running = true, startedAt = System.currentTimeMillis())
        ContextCompat.startForegroundService(app, Intent(app, ListenService::class.java))
        job = scope.launch {
            try {
                loop()
            } finally {
                _state.update { it.copy(running = false, text = null) }
                c.player.stop()
                c.speaker.stop()
                app.stopService(Intent(app, ListenService::class.java))
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun loop() {
        var settings = c.settings.current()
        val learned = Curriculum.learned(settings.kochOrder, settings.learnedCount.coerceAtLeast(2))
        // Resting characters stay out, as in lessons, unless that leaves fewer than two.
        val chars = learned.filter { it !in settings.restingChars }.takeIf { it.size >= 2 } ?: learned
        val drill = ListenDrill(chars, c.repository.loadStats())
        while (true) {
            // Settings can change while it runs (order, one or two letters, tone).
            settings = c.settings.current()
            val text = drill.next(settings.listenSize.coerceIn(1, 2))
            if (!item(text, settings)) {
                _state.update { it.copy(problem = "This phone has no text-to-speech voice, so names can't be said.") }
                return
            }
            _state.update { it.copy(items = it.items + 1, text = null, revealed = false) }
            delay(GAP_MS)
        }
    }

    /** Plays one item. False if the name couldn't be spoken. */
    private suspend fun item(text: String, s: Settings): Boolean {
        val timing = MorseTiming(s.charWpm.toDouble(), s.effWpm.toDouble())
        suspend fun sound() = c.player.play(text, timing, s.pitchHz, s.volume)
        suspend fun name(): Boolean {
            _state.update { it.copy(revealed = true) }
            text.forEach { ch -> if (!c.speaker.say(ListenDrill.spokenName(ch))) return false }
            return true
        }
        _state.update { it.copy(text = text, revealed = false) }
        if (s.listenSoundFirst) {
            sound()
            delay(ListenDrill.thinkMs(text.length))
            if (!name()) return false
            delay(400)
            sound()
        } else {
            if (!name()) return false
            delay(400)
            sound()
            delay(900)
            sound()
        }
        return true
    }

    companion object {
        const val GAP_MS = 1500L
    }
}
