package com.robomorse.app

import com.robomorse.app.audio.MorsePlayer
import com.robomorse.app.audio.Sidetone
import com.robomorse.app.audio.Speaker
import com.robomorse.app.audio.VoiceListener
import com.robomorse.app.data.MorseStore
import com.robomorse.app.data.Repository
import com.robomorse.app.data.SettingsRepository
import com.robomorse.app.listen.ListenAlong
import com.robomorse.app.update.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Everything the screens use, put together by each platform (simple manual injection). */
class AppContainer(
    val platform: Platform,
    val settings: SettingsRepository,
    store: MorseStore,
    val player: MorsePlayer,
    val sidetone: Sidetone,
    /** Text-to-speech, started on first use. */
    speaker: () -> Speaker,
    val voice: VoiceListener,
    /** Checks GitHub for a newer release: null where updates come by themselves (the web app). */
    val updates: Updates?,
) {
    val repository = Repository(store, settings)
    val speaker by lazy(speaker)

    /** Listen along, which outlives its screen. */
    val listen by lazy { ListenAlong(this) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        // Tone settings that every player reads as it makes sound.
        scope.launch { settings.settings.collect { player.louder = it.louderTone; sidetone.louder = it.louderTone } }
        updates?.let { u -> scope.launch { u.checkIfDue() } }
    }

    /** Hand-off from the practice screen to the summary screen. */
    var lastResult: PracticeResult? = null
}

data class PracticeResult(
    val summary: com.robomorse.core.SessionSummary,
    val save: com.robomorse.app.data.SaveResult,
    val mode: com.robomorse.core.PracticeMode,
    val durationMs: Long,
    val learnedCount: Int,
    val fatigue: Boolean,
)
