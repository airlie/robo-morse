package com.robomorse.app.data

import kotlinx.datetime.LocalDate
import com.robomorse.core.ItemStats
import com.robomorse.core.PracticeMode
import com.robomorse.core.SessionSummary
import com.robomorse.core.SpeedPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

fun ItemStatsEntity.toCore() = ItemStats(
    symbol = symbol.first(),
    acc = acc,
    rtMs = rtMs,
    bestRtMs = bestRtMs,
    attempts = attempts,
    correct = correct,
    srsStabilityDays = srsStabilityDays,
    srsDueMs = srsDueMs,
)

fun ItemStats.toEntity() = ItemStatsEntity(
    symbol = symbol.toString(),
    acc = acc,
    rtMs = rtMs,
    bestRtMs = bestRtMs,
    attempts = attempts,
    correct = correct,
    srsStabilityDays = srsStabilityDays,
    srsDueMs = srsDueMs,
)


/** One answered character, as logged during a session. */
data class LoggedAttempt(
    val expected: Char,
    val answered: Char?,
    val correct: Boolean,
    val rtMs: Double?,
    val timestamp: Long,
    val inputMethod: String,
)

data class SaveResult(val sessionId: Long, val newEffWpm: Int?, val oldEffWpm: Int)

class Repository(private val dao: MorseStore, val settings: SettingsRepository) {
    val stats: Flow<Map<Char, ItemStats>> =
        dao.statsFlow().map { list -> list.associate { it.symbol.first() to it.toCore() } }
    val sessions: Flow<List<SessionEntity>> = dao.sessionsFlow()
    val confusions: Flow<List<ConfusionEntity>> = dao.confusionFlow()

    suspend fun loadStats(): Map<Char, ItemStats> = dao.allStats().associate { it.symbol.first() to it.toCore() }

    suspend fun session(id: Long) = dao.session(id)

    suspend fun charHistory(c: Char) = dao.charHistory(c.toString())

    /** The latest [limit] character answers as (sent, typed) pairs, newest first. */
    suspend fun recentAnswers(limit: Int = 150): List<Pair<Char, Char?>> =
        dao.recentAttempts(limit).map { it.expected.first() to it.answered?.firstOrNull() }

    /**
     * All practice data as JSON: a backup the learner can restore with [importJson], or
     * share with a developer if they choose to. Settings (all but the callsign),
     * character stats, mix-ups, sessions and every answer.
     */
    suspend fun exportJson(appVersion: String): String {
        val root = buildJsonObject {
            put("format", EXPORT_FORMAT)
            put("appVersion", appVersion)
            put("exportedAt", nowMs())
            put("timeZone", timeZoneId())
            put("preferences", settings.exportPreferences())
            putJsonArray("stats") {
                dao.allStats().forEach {
                    add(
                        buildJsonObject {
                            put("symbol", it.symbol); put("acc", it.acc); put("rtMs", it.rtMs); put("bestRtMs", it.bestRtMs)
                            put("attempts", it.attempts); put("correct", it.correct)
                            put("srsStabilityDays", it.srsStabilityDays); put("srsDueMs", it.srsDueMs)
                        },
                    )
                }
            }
            putJsonArray("confusions") {
                dao.allConfusions().forEach {
                    add(buildJsonObject { put("sent", it.expected); put("typed", it.answered); put("count", it.count) })
                }
            }
            putJsonArray("sessions") {
                dao.allSessions().forEach {
                    add(
                        buildJsonObject {
                            put("id", it.id); put("mode", it.mode); put("startedAt", it.startedAt); put("endedAt", it.endedAt)
                            put("charWpm", it.charWpm); put("effWpm", it.effWpm); put("attempts", it.attempts)
                            put("correct", it.correct); put("learnedCount", it.learnedCount); put("unlocked", it.unlocked)
                        },
                    )
                }
            }
            // Answers as compact rows: [session, sent, typed, correct, response ms, time, input].
            putJsonArray("attemptColumns") { listOf("sessionId", "sent", "typed", "correct", "rtMs", "timestamp", "input").forEach { add(it) } }
            putJsonArray("attempts") {
                dao.allAttempts().forEach {
                    addJsonArray {
                        add(it.sessionId); add(it.expected); add(it.answered); add(it.correct)
                        add(it.rtMs?.roundToLong()); add(it.timestamp); add(it.inputMethod)
                    }
                }
            }
        }
        return root.toString()
    }

    /**
     * Saves a finished session, records newly unlocked characters, and applies the
     * between-session speed policy for Koch sessions.
     */
    suspend fun saveSession(
        mode: PracticeMode,
        startedAt: Long,
        endedAt: Long,
        learnedCount: Int,
        summary: SessionSummary,
        attempts: List<LoggedAttempt>,
    ): SaveResult {
        val s = settings.current()
        val id = dao.saveSession(
            session = SessionEntity(
                mode = mode.name,
                startedAt = startedAt,
                endedAt = endedAt,
                charWpm = s.charWpm,
                effWpm = s.effWpm,
                attempts = summary.attempts,
                correct = summary.correct,
                learnedCount = learnedCount,
                unlocked = summary.unlocked.joinToString(""),
            ),
            attempts = attempts.map {
                AttemptEntity(
                    sessionId = 0,
                    expected = it.expected.toString(),
                    answered = it.answered?.toString(),
                    correct = it.correct,
                    rtMs = it.rtMs,
                    timestamp = it.timestamp,
                    inputMethod = it.inputMethod,
                )
            },
            stats = summary.finalStats.values.map { it.toEntity() },
            confusions = summary.confusions.mapKeys { (k, _) -> k.first.toString() to k.second.toString() },
        )

        var newEff: Int? = null
        if (mode == PracticeMode.KOCH && summary.attempts >= 50) {
            val recent = dao.sessionsAfter(s.speedChangeAfterSessionId, PracticeMode.KOCH.name)
                .filter { it.attempts >= 50 }
                .map { it.correct.toDouble() / it.attempts }
            val next = SpeedPolicy.next(s.effWpm, s.charWpm, recent)
            if (next != s.effWpm) newEff = next
        }
        settings.update { cur ->
            cur.copy(
                learnedCount = maxOf(cur.learnedCount, learnedCount),
                effWpm = newEff ?: cur.effWpm,
                speedChangeAfterSessionId = if (newEff != null) id else cur.speedChangeAfterSessionId,
            )
        }
        return SaveResult(id, newEff, s.effWpm)
    }

    /**
     * Saves a word and callsign copy session. It counts toward practice time and streaks,
     * but its words aren't character attempts, so it leaves character stats alone.
     */
    suspend fun saveCopySession(startedAt: Long, endedAt: Long, items: Int, correct: Int, mode: String = COPY_MODE) {
        val s = settings.current()
        dao.saveSession(
            session = SessionEntity(
                mode = mode,
                startedAt = startedAt,
                endedAt = endedAt,
                charWpm = s.charWpm,
                effWpm = s.effWpm,
                attempts = items,
                correct = correct,
                learnedCount = s.learnedCount,
                unlocked = "",
            ),
            attempts = emptyList(),
            stats = emptyList(),
            confusions = emptyMap(),
        )
    }

    /** What a backup file holds, read before restoring it, or why it can't be used. */
    data class BackupInfo(
        val sessions: Int,
        val answers: Int,
        val learnedCount: Int?,
        val exportedAt: Long?,
        val appVersion: String?,
        val error: String? = null,
    )

    fun inspectBackup(text: String): BackupInfo = runCatching {
        val root = Json.parseToJsonElement(text).jsonObject
        if (root.str("format") !in IMPORT_FORMATS) {
            return BackupInfo(0, 0, null, null, null, "This isn't a Robo Morse data file.")
        }
        val prefs = (root["preferences"] ?: root["settings"]) as? JsonObject
        val learned = prefs?.get("learnedCount")?.let { e -> ((e as? JsonObject)?.get("v") ?: e).jsonPrimitive.intOrNull }
        BackupInfo(
            sessions = (root["sessions"] as? JsonArray)?.size ?: 0,
            answers = (root["attempts"] as? JsonArray)?.size ?: 0,
            learnedCount = learned,
            exportedAt = root.long("exportedAt")?.takeIf { it > 0 },
            appVersion = root.str("appVersion")?.takeIf { it.isNotBlank() },
        )
    }.getOrElse { BackupInfo(0, 0, null, null, null, "This file couldn't be read as a Robo Morse data file.") }

    /**
     * Replaces all progress and settings (except this device's callsign) with the
     * contents of a file from [exportJson]. Throws if the file is unusable; nothing is
     * changed in that case.
     */
    suspend fun importJson(text: String) {
        val root = Json.parseToJsonElement(text).jsonObject
        require(root.str("format") in IMPORT_FORMATS) { "Not a Robo Morse data file" }
        val stats = root.objects("stats").map {
            ItemStatsEntity(
                symbol = it.str("symbol")!!, acc = it.double("acc")!!, rtMs = it.double("rtMs"),
                bestRtMs = it.double("bestRtMs"), attempts = it.long("attempts")!!.toInt(), correct = it.long("correct")!!.toInt(),
                srsStabilityDays = it.double("srsStabilityDays") ?: 0.0, srsDueMs = it.long("srsDueMs") ?: 0L,
            )
        }
        val confusions = root.objects("confusions").map {
            ConfusionEntity(it.str("sent")!!, it.str("typed")!!, it.long("count")!!.toInt())
        }
        val sessions = root.objects("sessions").map {
            SessionEntity(
                id = it.long("id")!!, mode = it.str("mode")!!, startedAt = it.long("startedAt")!!,
                endedAt = it.long("endedAt")!!, charWpm = it.long("charWpm")!!.toInt(), effWpm = it.long("effWpm")!!.toInt(),
                attempts = it.long("attempts")!!.toInt(), correct = it.long("correct")!!.toInt(),
                learnedCount = it.long("learnedCount")!!.toInt(), unlocked = it.str("unlocked") ?: "",
            )
        }
        val attempts = ((root["attempts"] as? JsonArray) ?: JsonArray(emptyList())).map { row ->
            val r = row.jsonArray
            fun p(i: Int) = r.getOrNull(i) as? JsonPrimitive
            AttemptEntity(
                sessionId = p(0)!!.longOrNull!!, expected = p(1)!!.content,
                answered = p(2)?.takeIf { it !is JsonNull }?.content, correct = p(3)!!.booleanOrNull!!,
                rtMs = p(4)?.doubleOrNull, timestamp = p(5)!!.longOrNull!!, inputMethod = p(6)?.contentOrNull ?: "touch",
            )
        }
        val prefs = root["preferences"] as? JsonObject
        val oldSettings = root["settings"] as? JsonObject // first format: a few settings only
        // Everything is parsed before anything is changed.
        dao.replaceAll(sessions, attempts, stats, confusions)
        when {
            prefs != null -> settings.importPreferences(prefs)
            oldSettings != null -> settings.importPreferences(oldSettings, replace = false)
        }
    }

    private fun JsonObject.objects(key: String): List<JsonObject> = (this[key] as? JsonArray)?.map { it.jsonObject } ?: emptyList()

    suspend fun resetProgress() {
        dao.clearAll()
        settings.update {
            val d = Settings()
            it.copy(learnedCount = d.learnedCount, effWpm = d.effWpm, speedChangeAfterSessionId = 0)
        }
    }
}

/** Session mode stored for word and callsign copy. */
const val COPY_MODE = "COPY"
const val HEAD_COPY_MODE = "HEAD"
const val LADDER_MODE = "LADDER"
const val ON_AIR_MODE = "ONAIR"
const val VOICE_MODE = "VOICE"

/** Modes scored by word or field rather than by character: kept out of accuracy and speed charts. */
val WHOLE_ITEM_MODES = setOf(COPY_MODE, HEAD_COPY_MODE, LADDER_MODE, ON_AIR_MODE, VOICE_MODE)

/** Minutes practiced on each day, from the session log. */
fun minutesByDay(sessions: List<SessionEntity>): Map<LocalDate, Double> =
    sessions.groupBy { it.startedAt.toLocalDate() }
        .mapValues { (_, list) -> list.sumOf { (it.endedAt - it.startedAt) / 60_000.0 } }

/** Days that count toward the streak: at least two minutes of practice. */
fun practiceDays(sessions: List<SessionEntity>): Set<LocalDate> =
    minutesByDay(sessions).filterValues { it >= 2.0 }.keys

/** The data file format written now, and the ones that can be restored. */
const val EXPORT_FORMAT = "robo-morse-export-2"
val IMPORT_FORMATS = setOf("robo-morse-export-1", EXPORT_FORMAT)

private fun JsonObject.prim(key: String): JsonPrimitive? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }
private fun JsonObject.str(key: String): String? = prim(key)?.content
private fun JsonObject.long(key: String): Long? = prim(key)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
private fun JsonObject.double(key: String): Double? = prim(key)?.doubleOrNull
