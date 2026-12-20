package com.robomorse.app.data

import com.robomorse.core.Curriculum
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.Flow as KFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class Settings(
    val onboarded: Boolean = false,
    val charWpm: Int = 20,
    val effWpm: Int = 10,
    val pitchHz: Int = 600,
    val volume: Float = 1f,
    val dailyGoalMinutes: Int = 15,
    val weeklyGoalDays: Int = 5,
    val learnedCount: Int = Curriculum.STARTING_CHARACTERS,
    val kochOrder: String = Curriculum.KOCH_ORDER_LCWO,
    val hardMode: Boolean = false,
    val haptics: Boolean = true,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val practicePlan: String = "",
    val speedChangeAfterSessionId: Long = 0,
    /** ALWAYS, NEW (only the newest character), or NEVER. */
    val replayMissed: String = "NEW",
    /** Silence after feedback before the next group starts. */
    val groupGapMs: Int = 1200,
    /** Offer a short break every N groups (0 = never). */
    val breatherEvery: Int = 10,
    /** Echo sending practice: current level, automatic progression, and character set. */
    val echoLevel: String = "LETTERS",
    val echoAuto: Boolean = true,
    val echoAllChars: Boolean = false,
    /** Show a small, faint dot-dash pattern under characters you missed. */
    val showPatternOnMiss: Boolean = true,
    /** Word and callsign copy: current level, and whether to use characters not yet learned. */
    val copyLevel: String = "SHORT_WORDS",
    val copyAllChars: Boolean = false,
    /** Your own callsign, used in on-air practice (blank: make one up). */
    val myCall: String = "",
    /** Callsign ladder: starting speed (0: your character speed), and best run. */
    val ladderStartWpm: Int = 0,
    val ladderBest: Int = 0,
    val ladderBestPeak: Int = 0,
    /** Beat the Jammer: most hits in one game. */
    val jammerBest: Int = 0,
    /** Head copy: current level, and whether to use characters not yet learned. */
    val headLevel: String = "SHORT",
    val headAllChars: Boolean = false,
    /** Say it (voice answers): current level, and whether to use characters not yet learned. */
    val voiceLevel: String = "CHARACTERS",
    val voiceAllChars: Boolean = false,
    /** Koch lessons: group length reached last time (the next lesson starts a step below). */
    val kochGroupLength: Int = 1,
    /** A short sound for right and wrong answers in lessons, ICR and the refresher. */
    val answerSounds: Boolean = true,
    /** Soft-clip the tone so it carries in a noisy room (less pure, but much louder on a phone speaker). */
    val louderTone: Boolean = false,
    /** Lessons: space the characters of a group to match how fast you answer. */
    val pacedGroups: Boolean = true,
    /** The gap between characters that pacing reached last time, in ms (0: not measured yet). */
    val kochPaceMs: Int = 0,
    /** Listen along: 0 sound then name, 1 name then sound, 2 sound only (name shown, not said). */
    val listenOrder: Int = 0,
    /** Listen along: what to play, ListenKind names joined with commas. */
    val listenKinds: String = "CHARACTERS",
    /** Listen along: characters per item (1 to 3). */
    val listenSize: Int = 1,
    /** Learned characters set aside for now, left out of lessons (see PracticeSession). */
    val restingChars: String = "",
    /** Look for a newer release on GitHub now and then. */
    val updateCheck: Boolean = true,
    /** When the last automatic update check ran (ms). */
    val lastUpdateCheckMs: Long = 0,
    /** The latest release version the last check found, and one the learner dismissed on Home. */
    val latestVersion: String = "",
    val dismissedUpdate: String = "",
)

/**
 * Where settings are kept: name to value, each a Boolean, Int, Long, Float or String.
 * DataStore on Android, the browser's storage on the web.
 */
interface PrefStore {
    val data: KFlow<Map<String, Any>>

    /** Changes the stored values in one step. */
    suspend fun edit(block: (MutableMap<String, Any>) -> Unit)
}

/** A stored setting's name and how to read its value. */
class Pref<T : Any>(val name: String, val read: (Any) -> T?)

private fun boolPref(name: String) = Pref(name) { it as? Boolean }
private fun intPref(name: String) = Pref(name) { (it as? Number)?.toInt() }
private fun longPref(name: String) = Pref(name) { (it as? Number)?.toLong() }
private fun floatPref(name: String) = Pref(name) { (it as? Number)?.toFloat() }
private fun stringPref(name: String) = Pref(name) { it as? String }

private operator fun <T : Any> Map<String, Any>.get(k: Pref<T>): T? = this[k.name]?.let(k.read)
private operator fun <T : Any> MutableMap<String, Any>.set(k: Pref<T>, v: T) {
    this[k.name] = v
}

class SettingsRepository(private val store: PrefStore) {
    private object K {
        val onboarded = boolPref("onboarded")
        val charWpm = intPref("charWpm")
        val effWpm = intPref("effWpm")
        val pitchHz = intPref("pitchHz")
        val volume = floatPref("volume")
        val dailyGoal = intPref("dailyGoalMinutes")
        val weeklyGoal = intPref("weeklyGoalDays")
        val learnedCount = intPref("learnedCount")
        val kochOrder = stringPref("kochOrder")
        val hardMode = boolPref("hardMode")
        val haptics = boolPref("haptics")
        val reminderEnabled = boolPref("reminderEnabled")
        val reminderHour = intPref("reminderHour")
        val reminderMinute = intPref("reminderMinute")
        val practicePlan = stringPref("practicePlan")
        val speedChangeAfter = longPref("speedChangeAfterSessionId")
        val replayMissed = stringPref("replayMissed")
        val groupGapMs = intPref("groupGapMs")
        val breatherEvery = intPref("breatherEvery")
        val echoLevel = stringPref("echoLevel")
        val echoAuto = boolPref("echoAuto")
        val echoAllChars = boolPref("echoAllChars")
        val showPatternOnMiss = boolPref("showPatternOnMiss")
        val copyLevel = stringPref("copyLevel")
        val copyAllChars = boolPref("copyAllChars")
        val myCall = stringPref("myCall")
        val ladderStartWpm = intPref("ladderStartWpm")
        val ladderBest = intPref("ladderBest")
        val ladderBestPeak = intPref("ladderBestPeak")
        val jammerBest = intPref("jammerBest")
        val headLevel = stringPref("headLevel")
        val headAllChars = boolPref("headAllChars")
        val voiceLevel = stringPref("voiceLevel")
        val voiceAllChars = boolPref("voiceAllChars")
        val kochGroupLength = intPref("kochGroupLength")
        val answerSounds = boolPref("answerSounds")
        val louderTone = boolPref("louderTone")
        val pacedGroups = boolPref("pacedGroups")
        val kochPaceMs = intPref("kochPaceMs")
        val listenOrder = intPref("listenOrder")
        val listenKinds = stringPref("listenKinds")
        val listenSize = intPref("listenSize")
        val restingChars = stringPref("restingChars")
        val updateCheck = boolPref("updateCheck")
        val lastUpdateCheckMs = longPref("lastUpdateCheckMs")
        val latestVersion = stringPref("latestVersion")
        val dismissedUpdate = stringPref("dismissedUpdate")
    }

    val settings: Flow<Settings> = store.data.map { p -> p.toSettings() }

    suspend fun current(): Settings = settings.first()

    /**
     * Every stored preference except the callsign, as {name: {"t": type, "v": value}},
     * so a backup carries settings this file adds later without changes here.
     */
    suspend fun exportPreferences(): JsonObject = encodePrefs(store.data.first().filterKeys { it != K.myCall.name })

    /**
     * Replaces all preferences with [prefs] (from [exportPreferences]), keeping this
     * device's callsign; with [replace] false, only the given ones change. Values without
     * a type tag (older exports) are taken as they are.
     */
    suspend fun importPreferences(prefs: JsonObject, replace: Boolean = true) {
        val values = decodePrefs(prefs).filterKeys { it != K.myCall.name }
        store.edit { p ->
            val call = p[K.myCall]
            if (replace) p.clear()
            call?.let { p[K.myCall] = it }
            p[K.onboarded] = true // restored from Settings, so past the welcome screens
            p.putAll(values)
        }
    }

    private fun Map<String, Any>.toSettings(): Settings {
        val d = Settings()
        return Settings(
            onboarded = this[K.onboarded] ?: d.onboarded,
            charWpm = this[K.charWpm] ?: d.charWpm,
            effWpm = this[K.effWpm] ?: d.effWpm,
            pitchHz = this[K.pitchHz] ?: d.pitchHz,
            volume = this[K.volume] ?: d.volume,
            dailyGoalMinutes = this[K.dailyGoal] ?: d.dailyGoalMinutes,
            weeklyGoalDays = this[K.weeklyGoal] ?: d.weeklyGoalDays,
            learnedCount = this[K.learnedCount] ?: d.learnedCount,
            kochOrder = this[K.kochOrder] ?: d.kochOrder,
            hardMode = this[K.hardMode] ?: d.hardMode,
            haptics = this[K.haptics] ?: d.haptics,
            reminderEnabled = this[K.reminderEnabled] ?: d.reminderEnabled,
            reminderHour = this[K.reminderHour] ?: d.reminderHour,
            reminderMinute = this[K.reminderMinute] ?: d.reminderMinute,
            practicePlan = this[K.practicePlan] ?: d.practicePlan,
            speedChangeAfterSessionId = this[K.speedChangeAfter] ?: d.speedChangeAfterSessionId,
            replayMissed = this[K.replayMissed] ?: d.replayMissed,
            groupGapMs = this[K.groupGapMs] ?: d.groupGapMs,
            breatherEvery = this[K.breatherEvery] ?: d.breatherEvery,
            echoLevel = this[K.echoLevel] ?: d.echoLevel,
            echoAuto = this[K.echoAuto] ?: d.echoAuto,
            echoAllChars = this[K.echoAllChars] ?: d.echoAllChars,
            showPatternOnMiss = this[K.showPatternOnMiss] ?: d.showPatternOnMiss,
            copyLevel = this[K.copyLevel] ?: d.copyLevel,
            copyAllChars = this[K.copyAllChars] ?: d.copyAllChars,
            myCall = this[K.myCall] ?: d.myCall,
            ladderStartWpm = this[K.ladderStartWpm] ?: d.ladderStartWpm,
            ladderBest = this[K.ladderBest] ?: d.ladderBest,
            ladderBestPeak = this[K.ladderBestPeak] ?: d.ladderBestPeak,
            jammerBest = this[K.jammerBest] ?: d.jammerBest,
            headLevel = this[K.headLevel] ?: d.headLevel,
            headAllChars = this[K.headAllChars] ?: d.headAllChars,
            voiceLevel = this[K.voiceLevel] ?: d.voiceLevel,
            voiceAllChars = this[K.voiceAllChars] ?: d.voiceAllChars,
            kochGroupLength = this[K.kochGroupLength] ?: d.kochGroupLength,
            answerSounds = this[K.answerSounds] ?: d.answerSounds,
            louderTone = this[K.louderTone] ?: d.louderTone,
            pacedGroups = this[K.pacedGroups] ?: d.pacedGroups,
            kochPaceMs = this[K.kochPaceMs] ?: d.kochPaceMs,
            listenOrder = this[K.listenOrder] ?: d.listenOrder,
            listenKinds = this[K.listenKinds] ?: d.listenKinds,
            listenSize = this[K.listenSize] ?: d.listenSize,
            restingChars = this[K.restingChars] ?: d.restingChars,
            updateCheck = this[K.updateCheck] ?: d.updateCheck,
            lastUpdateCheckMs = this[K.lastUpdateCheckMs] ?: d.lastUpdateCheckMs,
            latestVersion = this[K.latestVersion] ?: d.latestVersion,
            dismissedUpdate = this[K.dismissedUpdate] ?: d.dismissedUpdate,
        )
    }

    suspend fun update(transform: (Settings) -> Settings) {
        store.edit { p ->
            val s = transform(p.toSettings())
            p[K.onboarded] = s.onboarded
            p[K.charWpm] = s.charWpm
            p[K.effWpm] = s.effWpm.coerceAtMost(s.charWpm)
            p[K.pitchHz] = s.pitchHz
            p[K.volume] = s.volume
            p[K.dailyGoal] = s.dailyGoalMinutes
            p[K.weeklyGoal] = s.weeklyGoalDays
            p[K.learnedCount] = s.learnedCount
            p[K.kochOrder] = s.kochOrder
            p[K.hardMode] = s.hardMode
            p[K.haptics] = s.haptics
            p[K.reminderEnabled] = s.reminderEnabled
            p[K.reminderHour] = s.reminderHour
            p[K.reminderMinute] = s.reminderMinute
            p[K.practicePlan] = s.practicePlan
            p[K.speedChangeAfter] = s.speedChangeAfterSessionId
            p[K.replayMissed] = s.replayMissed
            p[K.groupGapMs] = s.groupGapMs
            p[K.breatherEvery] = s.breatherEvery
            p[K.echoLevel] = s.echoLevel
            p[K.echoAuto] = s.echoAuto
            p[K.echoAllChars] = s.echoAllChars
            p[K.showPatternOnMiss] = s.showPatternOnMiss
            p[K.copyLevel] = s.copyLevel
            p[K.copyAllChars] = s.copyAllChars
            p[K.myCall] = s.myCall
            p[K.ladderStartWpm] = s.ladderStartWpm
            p[K.ladderBest] = s.ladderBest
            p[K.ladderBestPeak] = s.ladderBestPeak
            p[K.jammerBest] = s.jammerBest
            p[K.headLevel] = s.headLevel
            p[K.headAllChars] = s.headAllChars
            p[K.voiceLevel] = s.voiceLevel
            p[K.voiceAllChars] = s.voiceAllChars
            p[K.kochGroupLength] = s.kochGroupLength
            p[K.answerSounds] = s.answerSounds
            p[K.louderTone] = s.louderTone
            p[K.pacedGroups] = s.pacedGroups
            p[K.kochPaceMs] = s.kochPaceMs
            p[K.listenOrder] = s.listenOrder
            p[K.listenKinds] = s.listenKinds
            p[K.listenSize] = s.listenSize
            p[K.restingChars] = s.restingChars
            p[K.updateCheck] = s.updateCheck
            p[K.lastUpdateCheckMs] = s.lastUpdateCheckMs
            p[K.latestVersion] = s.latestVersion
            p[K.dismissedUpdate] = s.dismissedUpdate
        }
    }
}

/** Preferences as {name: {"t": type, "v": value}}, so a backup carries settings added later. */
fun encodePrefs(values: Map<String, Any>): JsonObject = buildJsonObject {
    values.forEach { (name, value) ->
        val (type, v) = when (value) {
            is Boolean -> "b" to JsonPrimitive(value)
            is Int -> "i" to JsonPrimitive(value)
            is Long -> "l" to JsonPrimitive(value)
            is Float -> "f" to JsonPrimitive(value)
            is String -> "s" to JsonPrimitive(value)
            else -> return@forEach
        }
        put(name, buildJsonObject { put("t", type); put("v", v) })
    }
}

/** Reads [encodePrefs] output. Untagged values (the first export format) are typed by what they look like. */
fun decodePrefs(prefs: JsonObject): Map<String, Any> = buildMap {
    for ((name, entry) in prefs) {
        val (type, v: JsonElement) = if (entry is JsonObject) {
            (entry["t"]?.jsonPrimitive?.content ?: "") to (entry["v"] ?: continue)
        } else {
            "" to entry
        }
        val p = v as? JsonPrimitive ?: continue
        val value: Any? = when (type) {
            "b" -> p.booleanOrNull
            "i" -> p.intOrNull
            "l" -> p.longOrNull
            "f" -> p.doubleOrNull?.toFloat()
            "s" -> p.content
            else -> when {
                p.isString -> p.content
                p.booleanOrNull != null -> p.booleanOrNull
                p.intOrNull != null -> p.intOrNull
                p.longOrNull != null -> p.longOrNull
                else -> p.doubleOrNull?.toFloat()
            }
        }
        if (value != null) put(name, value)
    }
}
