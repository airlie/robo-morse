package com.robomorse.app.update

import com.robomorse.app.data.SettingsRepository
import com.robomorse.app.data.nowMs

data class Release(val version: String, val url: String)

/**
 * Looks for a newer release on GitHub. The only thing sent is a plain request for the
 * latest release; nothing about the learner or their practice. Automatic checks run at
 * most once a day and only if the setting is on; a manual check always runs.
 */
class Updates(
    private val settings: SettingsRepository,
    /** This app's version. */
    val installed: String,
    /** Asks GitHub for the latest release (see [API]). */
    private val fetchLatest: suspend () -> Release,
) {

    /** A newer version than this one, from the last check that found one, unless dismissed. */
    fun newer(latestVersion: String, dismissed: String): String? =
        latestVersion.takeIf { it.isNotEmpty() && it != dismissed && isNewer(it, installed) }

    /** Checks if it is on and hasn't run in the last day. Failures are silent. */
    suspend fun checkIfDue() {
        val s = settings.current()
        if (!s.updateCheck || nowMs() - s.lastUpdateCheckMs < DAY_MS) return
        settings.update { it.copy(lastUpdateCheckMs = nowMs()) }
        runCatching { check() }
    }

    /** Asks GitHub now. The newer release, or null if this is the latest. Throws if it can't find out. */
    suspend fun check(): Release? {
        val latest = fetchLatest()
        settings.update { it.copy(latestVersion = latest.version) }
        return latest.takeIf { isNewer(it.version, installed) }
    }

    companion object {
        const val RELEASES_PAGE = "https://github.com/airlie/robo-morse/releases/latest"
        const val API = "https://api.github.com/repos/airlie/robo-morse/releases/latest"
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
