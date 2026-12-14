package com.robomorse.app.update

import android.content.Context
import com.robomorse.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Release(val version: String, val url: String)

/**
 * Looks for a newer release on GitHub. The only thing sent is a plain request for the
 * latest release; nothing about the learner or their practice. Automatic checks run at
 * most once a day and only if the setting is on; a manual check always runs.
 */
class Updates(private val context: Context, private val settings: SettingsRepository) {
    val installed: String by lazy {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"
    }

    /** A newer version than this one, from the last check that found one, unless dismissed. */
    fun newer(latestVersion: String, dismissed: String): String? =
        latestVersion.takeIf { it.isNotEmpty() && it != dismissed && isNewer(it, installed) }

    /** Checks if it is on and hasn't run in the last day. Failures are silent. */
    suspend fun checkIfDue() {
        val s = settings.current()
        if (!s.updateCheck || System.currentTimeMillis() - s.lastUpdateCheckMs < DAY_MS) return
        settings.update { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
        runCatching { check() }
    }

    /** Asks GitHub now. The newer release, or null if this is the latest. Throws if it can't find out. */
    suspend fun check(): Release? {
        val latest = fetchLatest()
        settings.update { it.copy(latestVersion = latest.version) }
        return latest.takeIf { isNewer(it.version, installed) }
    }

    private suspend fun fetchLatest(): Release = withContext(Dispatchers.IO) {
        val conn = URL(API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "RoboMorse")
            check(conn.responseCode == 200) { "GitHub answered ${conn.responseCode}" }
            val json = JSONObject(conn.inputStream.use { it.readBytes().decodeToString() })
            Release(json.getString("tag_name").removePrefix("v"), json.optString("html_url", RELEASES_PAGE))
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val RELEASES_PAGE = "https://github.com/airlie/robo-morse/releases/latest"
        private const val API = "https://api.github.com/repos/airlie/robo-morse/releases/latest"
        private const val DAY_MS = 24 * 60 * 60 * 1000L

        /** True if version [a] is later than [b] ("0.1.12" > "0.1.9"); anything after a "-" is ignored. */
        fun isNewer(a: String, b: String): Boolean {
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val x = parts(a)
            val y = parts(b)
            for (i in 0 until maxOf(x.size, y.size)) {
                val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
                if (d != 0) return d > 0
            }
            return false
        }
    }
}
