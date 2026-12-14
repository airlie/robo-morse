package com.robomorse.app.ui.game

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.robomorse.app.AppContainer
import com.robomorse.app.data.Settings
import com.robomorse.core.Curriculum
import com.robomorse.core.JammerGame
import com.robomorse.core.MorseTiming
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val LOG_TAG = "RoboMorse"

enum class JammerPhase { LOADING, READY, PLAYING, PAUSED, OVER }

/** Who is firing: nobody, our robot (a right answer) or the Jammer (a miss). */
enum class Shot { NONE, HERO, JAMMER }

data class JammerUiState(
    val phase: JammerPhase = JammerPhase.LOADING,
    val chars: Set<Char> = emptySet(),
    val level: Int = 1,
    val hp: Int = JammerGame.maxHp(1),
    val maxHp: Int = JammerGame.maxHp(1),
    val shields: Int = JammerGame.SHIELDS,
    val hits: Int = 0,
    val beaten: Int = 0,
    val best: Int = 0,
    val newBest: Boolean = false,
    /** Uptime when the Jammer started charging (0: not charging), and how long it takes. */
    val chargeStart: Long = 0,
    val chargeMs: Long = 0,
    val accepting: Boolean = false,
    val shot: Shot = Shot.NONE,
    /** Changes with every shot so the screen animates each one. */
    val shotId: Int = 0,
    /** The character just played, shown once answered. */
    val reveal: Char? = null,
    val message: String? = null,
    val haptics: Boolean = true,
)

class JammerViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(JammerUiState())
    val state: StateFlow<JammerUiState> = _state

    private lateinit var settings: Settings
    private lateinit var chars: List<Char>
    private var game: JammerGame? = null
    private var loopJob: Job? = null
    private var answer: CompletableDeferred<Char?>? = null

    init {
        viewModelScope.launch {
            settings = c.settings.current()
            val learned = Curriculum.learned(settings.kochOrder, settings.learnedCount.coerceAtLeast(2))
            chars = learned.filter { it !in settings.restingChars }.takeIf { it.size >= 2 } ?: learned
            _state.update {
                it.copy(phase = JammerPhase.READY, chars = chars.toSet(), best = settings.jammerBest, haptics = settings.haptics)
            }
        }
    }

    fun start() {
        val p = _state.value.phase
        if (p != JammerPhase.READY && p != JammerPhase.OVER) return
        val g = JammerGame(chars)
        game = g
        _state.update {
            it.copy(
                phase = JammerPhase.PLAYING, level = g.level, hp = g.hp, maxHp = g.maxHp, shields = g.shields,
                hits = 0, beaten = 0, newBest = false, reveal = null, shot = Shot.NONE,
                message = "Here comes the Jammer!",
            )
        }
        loopJob = viewModelScope.launch {
            delay(1200)
            _state.update { it.copy(message = null) }
            loop(g)
        }
    }

    fun key(ch: Char) {
        if (!_state.value.accepting) return
        _state.update { it.copy(accepting = false) }
        answer?.complete(ch)
    }

    fun pause() {
        if (_state.value.phase != JammerPhase.PLAYING) return
        loopJob?.cancel()
        c.player.stop()
        _state.update { it.copy(phase = JammerPhase.PAUSED, accepting = false, chargeStart = 0, shot = Shot.NONE) }
    }

    fun resume() {
        val g = game ?: return
        if (_state.value.phase != JammerPhase.PAUSED) return
        _state.update { it.copy(phase = JammerPhase.PLAYING, reveal = null) }
        loopJob = viewModelScope.launch {
            delay(800)
            loop(g)
        }
    }

    fun stop() {
        loopJob?.cancel()
        c.player.stop()
    }

    private suspend fun loop(g: JammerGame) {
        // The game uses your character speed, with the usual gap before each signal.
        val timing = MorseTiming(settings.charWpm.toDouble(), settings.charWpm.toDouble())
        while (!g.over) {
            val target = g.next()
            // For development only: off unless enabled with `adb shell setprop log.tag.RoboMorse DEBUG`.
            if (android.util.Log.isLoggable(LOG_TAG, android.util.Log.DEBUG)) android.util.Log.d(LOG_TAG, "jammer=$target")
            val d = CompletableDeferred<Char?>()
            answer = d
            _state.update { it.copy(reveal = null, shot = Shot.NONE, chargeStart = 0) }
            c.player.play(target.toString(), timing, settings.pitchHz, settings.volume) {
                // Keys count only once the signal has started.
                if (!d.isCompleted) _state.update { s -> s.copy(accepting = true) }
            }
            if (!d.isCompleted) {
                _state.update { it.copy(chargeStart = SystemClock.uptimeMillis(), chargeMs = g.chargeMs) }
            }
            val typed = withTimeoutOrNull(g.chargeMs) { d.await() }
            val right = typed == target
            val outcome = g.answer(target, typed)
            _state.update {
                it.copy(
                    accepting = false, chargeStart = 0, reveal = target,
                    shot = if (right) Shot.HERO else Shot.JAMMER, shotId = it.shotId + 1,
                    level = g.level, hp = if (outcome == JammerGame.Outcome.BEATEN) 0 else g.hp,
                    maxHp = if (outcome == JammerGame.Outcome.BEATEN) it.maxHp else g.maxHp,
                    shields = g.shields, hits = g.hits, beaten = g.beaten,
                )
            }
            if (settings.answerSounds) viewModelScope.launch { c.player.cue(right, settings.volume) }
            delay(1100)
            when (outcome) {
                JammerGame.Outcome.BEATEN -> {
                    _state.update {
                        it.copy(
                            message = "Jammer ${g.beaten} is off the air! Jammer ${g.level} is tougher and charges faster.",
                            hp = g.hp, maxHp = g.maxHp, reveal = null, shot = Shot.NONE,
                        )
                    }
                    delay(2600)
                    _state.update { it.copy(message = null) }
                }
                JammerGame.Outcome.OVER -> {
                    val best = maxOf(settings.jammerBest, g.hits)
                    val newBest = g.hits > settings.jammerBest
                    if (newBest) {
                        c.settings.update { it.copy(jammerBest = best) }
                        settings = settings.copy(jammerBest = best)
                    }
                    _state.update { it.copy(phase = JammerPhase.OVER, best = best, newBest = newBest) }
                    return
                }
                else -> delay(300)
            }
        }
    }

    override fun onCleared() {
        stop()
    }
}
