package com.robomorse.app

/**
 * What differs between the Android app and the web app, beyond sound, speech and storage
 * (see [AppContainer]). Each platform supplies one.
 */
interface Platform {
    /** True in the browser. Some things (daily reminders, Listen along with the screen locked) are Android only. */
    val isWeb: Boolean
    val appVersion: String

    /** Daily reminders, where the platform has them. */
    val reminders: Reminders?

    /** Saves all practice data ([json]) to a file the learner chooses where to keep, or shares it. */
    suspend fun shareData(json: String, fileName: String)

    /** A development log line, off unless turned on (on Android, `setprop log.tag.RoboMorse DEBUG`). */
    fun debug(message: String)

    /** Listen along started or stopped: on Android, keeps it running with the screen locked. */
    fun listenStarted()
    fun listenStopped()
}

interface Reminders {
    /** False if the reminder would need a permission the learner hasn't granted yet. */
    fun canNotify(): Boolean
    fun schedule(enabled: Boolean, hour: Int, minute: Int)
}

/** Permissions a screen may need to ask for. */
enum class AppPermission { NOTIFICATIONS, MICROPHONE }

/** The project's home page, linked from the web app and Settings. */
const val PROJECT_PAGE = "https://github.com/airlie/robo-morse"
