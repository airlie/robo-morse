@file:OptIn(ExperimentalWasmJsInterop::class)

package com.robomorse.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.robomorse.app.audio.WebMorsePlayer
import com.robomorse.app.audio.WebSidetone
import com.robomorse.app.audio.WebSpeaker
import com.robomorse.app.audio.WebVoiceListener
import com.robomorse.app.data.MemoryMorseStore
import com.robomorse.app.data.PrefStore
import com.robomorse.app.data.SettingsRepository
import com.robomorse.app.data.StoredData
import com.robomorse.app.data.decodePrefs
import com.robomorse.app.data.encodePrefs
import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

private const val SETTINGS_KEY = "robomorse.settings"
private const val DATA_KEY = "robomorse.data"
private val json = Json { ignoreUnknownKeys = true }

/** Settings in the browser's local storage, in the same {name: {t, v}} form as backups. */
private class LocalStoragePrefs : PrefStore {
    private val state = MutableStateFlow(load())
    override val data: StateFlow<Map<String, Any>> = state

    private fun load(): Map<String, Any> = runCatching {
        localStorage.getItem(SETTINGS_KEY)?.let { decodePrefs(Json.parseToJsonElement(it).jsonObject) }
    }.getOrNull() ?: emptyMap()

    override suspend fun edit(block: (MutableMap<String, Any>) -> Unit) {
        val next = state.value.toMutableMap().also(block).toMap()
        localStorage.setItem(SETTINGS_KEY, encodePrefs(next).toString())
        state.value = next
    }
}

private fun loadData(): StoredData = runCatching {
    localStorage.getItem(DATA_KEY)?.let { json.decodeFromString(StoredData.serializer(), it) }
}.getOrNull() ?: StoredData()

private fun saveData(data: StoredData) {
    runCatching { localStorage.setItem(DATA_KEY, json.encodeToString(StoredData.serializer(), data)) }
        .onFailure { console("Robo Morse couldn't save progress: ${it.message}") }
}

private fun console(message: String) {
    js("console.log(message)")
}

private fun download(text: String, fileName: String) {
    js(
        """{
            const url = URL.createObjectURL(new Blob([text], { type: 'application/json' }));
            const a = document.createElement('a');
            a.href = url; a.download = fileName;
            document.body.appendChild(a); a.click(); a.remove();
            setTimeout(() => URL.revokeObjectURL(url), 10000);
        }""",
    )
}

/** The browser's side of [Platform]: no reminders, and Listen along runs while the tab is open. */
private object WebPlatform : Platform {
    override val isWeb = true
    override val appVersion = BuildInfo.VERSION
    override val reminders: Reminders? = null
    override suspend fun shareData(json: String, fileName: String) = download(json, fileName)

    /** Off unless turned on with `localStorage.setItem('robomorse.debug', '1')` in the console. */
    override fun debug(message: String) {
        if (localStorage.getItem("robomorse.debug") != null) console("RoboMorse: $message")
    }

    override fun listenStarted() = Unit
    override fun listenStopped() = Unit
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val container = AppContainer(
        platform = WebPlatform,
        settings = SettingsRepository(LocalStoragePrefs()),
        store = MemoryMorseStore(loadData(), ::saveData),
        player = WebMorsePlayer(),
        sidetone = WebSidetone(),
        speaker = { WebSpeaker() },
        voice = WebVoiceListener(),
        // The web app is always the latest version, so it doesn't check for updates.
        updates = null,
    )
    window.document.getElementById("loading")?.remove()
    ComposeViewport { RoboMorseApp(container) }
}
