package com.robomorse.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/** Where practice data is kept: a database on Android, the browser's storage on the web. */
interface MorseStore {
    suspend fun allStats(): List<ItemStatsEntity>
    fun statsFlow(): Flow<List<ItemStatsEntity>>
    fun confusionFlow(): Flow<List<ConfusionEntity>>
    /** Newest first. */
    fun sessionsFlow(): Flow<List<SessionEntity>>
    suspend fun session(id: Long): SessionEntity?
    /** The latest character answers, newest first. */
    suspend fun recentAttempts(limit: Int): List<AttemptEntity>
    suspend fun allSessions(): List<SessionEntity>
    suspend fun allAttempts(): List<AttemptEntity>
    suspend fun allConfusions(): List<ConfusionEntity>
    suspend fun sessionsAfter(afterId: Long, mode: String): List<SessionEntity>
    /** Per-session accuracy and response time for one character, oldest first. */
    suspend fun charHistory(symbol: String): List<CharSessionPoint>

    /** Saves a session with its answers, the updated stats and new mix-ups. Returns the session's id. */
    suspend fun saveSession(
        session: SessionEntity,
        attempts: List<AttemptEntity>,
        stats: List<ItemStatsEntity>,
        confusions: Map<Pair<String, String>, Int>,
    ): Long

    /** Replaces everything with a restored backup. Session ids are kept so answers stay linked. */
    suspend fun replaceAll(
        sessions: List<SessionEntity>,
        attempts: List<AttemptEntity>,
        stats: List<ItemStatsEntity>,
        confusions: List<ConfusionEntity>,
    )

    suspend fun clearAll()
}

/** Everything a [MemoryMorseStore] holds, as saved. */
@Serializable
data class StoredData(
    val stats: List<ItemStatsEntity> = emptyList(),
    val confusions: List<ConfusionEntity> = emptyList(),
    val sessions: List<SessionEntity> = emptyList(),
    val attempts: List<AttemptEntity> = emptyList(),
)

/**
 * A [MorseStore] kept in memory and handed to [save] after every change: the web app
 * writes it to the browser's storage.
 */
class MemoryMorseStore(initial: StoredData = StoredData(), private val save: (StoredData) -> Unit = {}) : MorseStore {
    private val data = MutableStateFlow(initial)
    private val lock = Mutex()
    private val now get() = data.value

    private suspend fun change(f: (StoredData) -> StoredData) = lock.withLock {
        data.value = f(data.value)
        save(data.value)
    }

    override suspend fun allStats() = now.stats
    override fun statsFlow() = data.map { it.stats }
    override fun confusionFlow() = data.map { it.confusions }
    override fun sessionsFlow() = data.map { d -> d.sessions.sortedByDescending { it.startedAt } }
    override suspend fun session(id: Long) = now.sessions.firstOrNull { it.id == id }
    override suspend fun recentAttempts(limit: Int) = now.attempts.sortedByDescending { it.id }.take(limit)
    override suspend fun allSessions() = now.sessions.sortedBy { it.id }
    override suspend fun allAttempts() = now.attempts.sortedBy { it.id }
    override suspend fun allConfusions() = now.confusions
    override suspend fun sessionsAfter(afterId: Long, mode: String) =
        now.sessions.filter { it.id > afterId && it.mode == mode }.sortedBy { it.id }

    override suspend fun charHistory(symbol: String): List<CharSessionPoint> {
        val d = now
        val sessions = d.sessions.associateBy { it.id }
        return d.attempts.filter { it.expected == symbol }.groupBy { it.sessionId }
            .mapNotNull { (id, list) ->
                val s = sessions[id] ?: return@mapNotNull null
                val times = list.mapNotNull { it.rtMs }
                CharSessionPoint(id, s.startedAt, list.size, list.count { it.correct }, times.takeIf { it.isNotEmpty() }?.average())
            }
            .sortedBy { it.startedAt }
    }

    override suspend fun saveSession(
        session: SessionEntity,
        attempts: List<AttemptEntity>,
        stats: List<ItemStatsEntity>,
        confusions: Map<Pair<String, String>, Int>,
    ): Long {
        var id = 0L
        change { d ->
            id = (d.sessions.maxOfOrNull { it.id } ?: 0) + 1
            var nextAttempt = (d.attempts.maxOfOrNull { it.id } ?: 0) + 1
            val newAttempts = attempts.map { it.copy(id = nextAttempt++, sessionId = id) }
            val statsBySymbol = d.stats.associateBy { it.symbol } + stats.associateBy { it.symbol }
            val counts = d.confusions.associate { (it.expected to it.answered) to it.count }.toMutableMap()
            confusions.forEach { (k, n) -> counts[k] = (counts[k] ?: 0) + n }
            d.copy(
                sessions = d.sessions + session.copy(id = id),
                attempts = d.attempts + newAttempts,
                stats = statsBySymbol.values.toList(),
                confusions = counts.map { (k, n) -> ConfusionEntity(k.first, k.second, n) },
            )
        }
        return id
    }

    override suspend fun replaceAll(
        sessions: List<SessionEntity>,
        attempts: List<AttemptEntity>,
        stats: List<ItemStatsEntity>,
        confusions: List<ConfusionEntity>,
    ) {
        var nextAttempt = 1L
        change { StoredData(stats, confusions, sessions, attempts.map { it.copy(id = nextAttempt++) }) }
    }

    override suspend fun clearAll() = change { StoredData() }
}
