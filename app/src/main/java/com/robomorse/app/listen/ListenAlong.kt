package com.robomorse.app.listen

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.robomorse.app.AppContainer
import com.robomorse.app.data.Settings
import com.robomorse.core.Curriculum
import com.robomorse.core.ListenDrill
import com.robomorse.core.ListenItem
import com.robomorse.core.ListenKind
import com.robomorse.core.ListenMix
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
    /** What an abbreviation, Q code or prosign means. */
    /** A joke's setup, shown while its punchline plays. */
    val lead: String? = null,
    val meaning: String? = null,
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
                _state.update { it.copy(running = false, text = null, lead = null) }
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
        val mix = ListenMix(ListenDrill(chars, c.repository.loadStats()))
        while (true) {
            // Settings can change while it runs (order, what to play, tone).
            settings = c.settings.current()
            val next = mix.next(settings.listenKindSet, settings.listenSize.coerceIn(1, 3))
            if (!item(next, settings)) {
                _state.update { it.copy(problem = "This phone has no text-to-speech voice, so names can't be said.") }
                return
            }
            _state.update { it.copy(items = it.items + 1, text = null, meaning = null, lead = null, revealed = false) }
            delay(GAP_MS)
        }
    }

    /** Plays one item. False if the name couldn't be spoken. */
    private suspend fun item(item: ListenItem, s: Settings): Boolean {
        val timing = MorseTiming(s.charWpm.toDouble(), s.effWpm.toDouble())
        suspend fun sound() = c.player.play(item.sound, timing, s.pitchHz, s.volume)
        suspend fun name(): Boolean {
            _state.update { it.copy(revealed = true) }
            return c.speaker.say(item.spoken)
        }
        _state.update { it.copy(text = item.shown, meaning = item.meaning, lead = item.lead, revealed = false) }
        val think = ListenDrill.thinkMs(item.shown.length)
        item.lead?.let { setup ->
            // A joke: the setup first, said unless nothing is to be said, then the punchline in Morse.
            if (s.listenOrder == 2) delay(1500L + 50L * setup.length) else if (!c.speaker.say(setup)) return false
            delay(700)
        }
        // Saying a punchline before its sound would spoil it.
        val order = if (item.lead != null && s.listenOrder == 1) 0 else s.listenOrder
        when (order) {
            1 -> {
                if (!name()) return false
                delay(400)
                sound()
                delay(900)
                sound()
            }
            2 -> {
                // Sound only: the answer appears on screen after the pause, nothing is said.
                sound()
                delay(think)
                _state.update { it.copy(revealed = true) }
                delay(1200)
            }
            else -> {
                sound()
                delay(think)
                if (!name()) return false
                delay(400)
                sound()
            }
        }
        return true
    }

    companion object {
        const val GAP_MS = 1500L
    }
}

/** The kinds of thing Listen along plays, from [Settings.listenKinds]. */
val Settings.listenKindSet: Set<ListenKind>
    get() = listenKinds.split(',').mapNotNull { n -> ListenKind.entries.firstOrNull { it.name == n } }.toSet()
        .ifEmpty { setOf(ListenKind.CHARACTERS) }
