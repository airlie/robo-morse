package com.robomorse.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.robomorse.app.audio.AndroidMorsePlayer
import com.robomorse.app.audio.AndroidSidetone
import com.robomorse.app.audio.AndroidSpeaker
import com.robomorse.app.audio.AndroidVoiceListener
import com.robomorse.app.data.DataStorePrefs
import com.robomorse.app.data.MorseDatabase
import com.robomorse.app.data.RoomMorseStore
import com.robomorse.app.data.SettingsRepository
import com.robomorse.app.data.practiceDataShareIntent
import com.robomorse.app.listen.ListenService
import com.robomorse.app.update.Release
import com.robomorse.app.update.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

class RoboMorseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val settings = SettingsRepository(DataStorePrefs(this))
        val platform = AndroidPlatform(this)
        container = AppContainer(
            platform = platform,
            settings = settings,
            store = RoomMorseStore(MorseDatabase.create(this).dao()),
            player = AndroidMorsePlayer(),
            sidetone = AndroidSidetone(this),
            speaker = { AndroidSpeaker(this) },
            voice = AndroidVoiceListener(this),
            updates = Updates(settings, platform.appVersion, ::fetchLatestRelease),
        )
        com.robomorse.app.reminder.Reminders.createChannel(this)
    }
}

/** Android's side of [Platform]. */
private class AndroidPlatform(private val app: Context) : Platform {
    override val isWeb = false

    override val appVersion: String by lazy {
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?"
    }

    override val reminders = object : Reminders {
        override fun canNotify() = com.robomorse.app.reminder.Reminders.canNotify(app)
        override fun schedule(enabled: Boolean, hour: Int, minute: Int) =
            com.robomorse.app.reminder.Reminders.schedule(app, enabled, hour, minute)
    }

    override suspend fun shareData(json: String, fileName: String) {
        app.startActivity(practiceDataShareIntent(app, json, fileName))
    }

    /** Off unless enabled with `adb shell setprop log.tag.RoboMorse DEBUG`. */
    override fun debug(message: String) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, message)
    }

    override fun listenStarted() {
        ContextCompat.startForegroundService(app, Intent(app, ListenService::class.java))
    }

    override fun listenStopped() {
        app.stopService(Intent(app, ListenService::class.java))
    }

    companion object {
        const val TAG = "RoboMorse"
    }
}

/** Asks GitHub for the latest release. Only a plain request is sent; nothing about the learner. */
private suspend fun fetchLatestRelease(): Release = withContext(Dispatchers.IO) {
    val conn = URL(Updates.API).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "RoboMorse")
        check(conn.responseCode == 200) { "GitHub answered ${conn.responseCode}" }
        val json = Json.parseToJsonElement(conn.inputStream.use { it.readBytes().decodeToString() }).jsonObject
        Release(
            json.getValue("tag_name").jsonPrimitive.content.removePrefix("v"),
            json["html_url"]?.jsonPrimitive?.content ?: Updates.RELEASES_PAGE,
        )
    } finally {
        conn.disconnect()
    }
}
