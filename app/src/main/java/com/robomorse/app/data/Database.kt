package com.robomorse.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "item_stats")
data class ItemStatsRow(
    @PrimaryKey val symbol: String,
    val acc: Double,
    val rtMs: Double?,
    val bestRtMs: Double?,
    val attempts: Int,
    val correct: Int,
    val srsStabilityDays: Double,
    val srsDueMs: Long,
)

@Entity(tableName = "confusion", primaryKeys = ["expected", "answered"])
data class ConfusionRow(
    val expected: String,
    val answered: String,
    val count: Int,
)

@Entity(tableName = "session")
data class SessionRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String,
    val startedAt: Long,
    val endedAt: Long,
    val charWpm: Int,
    val effWpm: Int,
    val attempts: Int,
    val correct: Int,
    val learnedCount: Int,
    val unlocked: String,
)

@Entity(tableName = "attempt")
data class AttemptRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val expected: String,
    val answered: String?,
    val correct: Boolean,
    val rtMs: Double?,
    val timestamp: Long,
    val inputMethod: String,
)

/** Accuracy and response time for one character in one session (for trend charts). */
data class CharSessionPointRow(
    val sessionId: Long,
    val startedAt: Long,
    val attempts: Int,
    val correct: Int,
    val avgRtMs: Double?,
)

@Dao
interface MorseDao {
    @Query("SELECT * FROM item_stats")
    suspend fun allStats(): List<ItemStatsRow>

    @Query("SELECT * FROM item_stats")
    fun statsFlow(): Flow<List<ItemStatsRow>>

    @Upsert
    suspend fun upsertStats(stats: List<ItemStatsRow>)

    @Query("SELECT * FROM confusion")
    fun confusionFlow(): Flow<List<ConfusionRow>>

    @Query("SELECT * FROM confusion WHERE expected = :expected AND answered = :answered")
    suspend fun confusion(expected: String, answered: String): ConfusionRow?

    @Upsert
    suspend fun upsertConfusion(c: ConfusionRow)

    @Insert
    suspend fun insertSession(s: SessionRow): Long

    @Insert
    suspend fun insertAttempts(a: List<AttemptRow>)

    @Query("SELECT * FROM session ORDER BY startedAt DESC")
    fun sessionsFlow(): Flow<List<SessionRow>>

    @Query("SELECT * FROM session WHERE id = :id")
    suspend fun session(id: Long): SessionRow?

    /** The latest character answers, newest first. */
    @Query("SELECT * FROM attempt ORDER BY id DESC LIMIT :limit")
    suspend fun recentAttempts(limit: Int): List<AttemptRow>

    // Everything, for exporting.
    @Query("SELECT * FROM session ORDER BY id") suspend fun allSessions(): List<SessionRow>
    @Query("SELECT * FROM attempt ORDER BY id") suspend fun allAttempts(): List<AttemptRow>
    @Query("SELECT * FROM confusion") suspend fun allConfusions(): List<ConfusionRow>

    @Query("SELECT * FROM session WHERE id > :afterId AND mode = :mode ORDER BY id")
    suspend fun sessionsAfter(afterId: Long, mode: String): List<SessionRow>

    @Query(
        """
        SELECT a.sessionId AS sessionId, s.startedAt AS startedAt, COUNT(*) AS attempts,
               SUM(CASE WHEN a.correct THEN 1 ELSE 0 END) AS correct, AVG(a.rtMs) AS avgRtMs
        FROM attempt a JOIN session s ON s.id = a.sessionId
        WHERE a.expected = :symbol
        GROUP BY a.sessionId ORDER BY s.startedAt
        """,
    )
    suspend fun charHistory(symbol: String): List<CharSessionPointRow>

    @Transaction
    suspend fun saveSession(
        session: SessionRow,
        attempts: List<AttemptRow>,
        stats: List<ItemStatsRow>,
        confusions: Map<Pair<String, String>, Int>,
    ): Long {
        val id = insertSession(session)
        insertAttempts(attempts.map { it.copy(sessionId = id) })
        upsertStats(stats)
        confusions.forEach { (k, n) ->
            val existing = confusion(k.first, k.second)?.count ?: 0
            upsertConfusion(ConfusionRow(k.first, k.second, existing + n))
        }
        return id
    }

    @Insert suspend fun insertSessions(s: List<SessionRow>)
    @Insert suspend fun insertConfusions(c: List<ConfusionRow>)

    /** Replaces everything with a restored backup. Session ids are kept so answers stay linked. */
    @Transaction
    suspend fun replaceAll(
        sessions: List<SessionRow>,
        attempts: List<AttemptRow>,
        stats: List<ItemStatsRow>,
        confusions: List<ConfusionRow>,
    ) {
        clearAll()
        insertSessions(sessions)
        insertAttempts(attempts)
        upsertStats(stats)
        insertConfusions(confusions)
    }

    @Query("DELETE FROM item_stats") suspend fun clearStats()
    @Query("DELETE FROM confusion") suspend fun clearConfusion()
    @Query("DELETE FROM session") suspend fun clearSessions()
    @Query("DELETE FROM attempt") suspend fun clearAttempts()

    @Transaction
    suspend fun clearAll() {
        clearStats(); clearConfusion(); clearSessions(); clearAttempts()
    }
}

@Database(
    entities = [ItemStatsRow::class, ConfusionRow::class, SessionRow::class, AttemptRow::class],
    version = 1,
    exportSchema = true,
)
abstract class MorseDatabase : RoomDatabase() {
    abstract fun dao(): MorseDao

    companion object {
        fun create(context: Context): MorseDatabase =
            Room.databaseBuilder(context, MorseDatabase::class.java, "robo-morse.db").build()
    }
}

/** The shared app's [MorseStore], kept in this Room database. Tables and columns are unchanged. */
class RoomMorseStore(private val dao: MorseDao) : MorseStore {
    override suspend fun allStats() = dao.allStats().map { it.toModel() }
    override fun statsFlow() = dao.statsFlow().map { list -> list.map { it.toModel() } }
    override fun confusionFlow() = dao.confusionFlow().map { list -> list.map { it.toModel() } }
    override fun sessionsFlow() = dao.sessionsFlow().map { list -> list.map { it.toModel() } }
    override suspend fun session(id: Long) = dao.session(id)?.toModel()
    override suspend fun recentAttempts(limit: Int) = dao.recentAttempts(limit).map { it.toModel() }
    override suspend fun allSessions() = dao.allSessions().map { it.toModel() }
    override suspend fun allAttempts() = dao.allAttempts().map { it.toModel() }
    override suspend fun allConfusions() = dao.allConfusions().map { it.toModel() }
    override suspend fun sessionsAfter(afterId: Long, mode: String) = dao.sessionsAfter(afterId, mode).map { it.toModel() }
    override suspend fun charHistory(symbol: String) =
        dao.charHistory(symbol).map { CharSessionPoint(it.sessionId, it.startedAt, it.attempts, it.correct, it.avgRtMs) }

    override suspend fun saveSession(
        session: SessionEntity,
        attempts: List<AttemptEntity>,
        stats: List<ItemStatsEntity>,
        confusions: Map<Pair<String, String>, Int>,
    ): Long = dao.saveSession(session.toRow(), attempts.map { it.toRow() }, stats.map { it.toRow() }, confusions)

    override suspend fun replaceAll(
        sessions: List<SessionEntity>,
        attempts: List<AttemptEntity>,
        stats: List<ItemStatsEntity>,
        confusions: List<ConfusionEntity>,
    ) = dao.replaceAll(sessions.map { it.toRow() }, attempts.map { it.toRow() }, stats.map { it.toRow() }, confusions.map { it.toRow() })

    override suspend fun clearAll() = dao.clearAll()
}

private fun ItemStatsRow.toModel() = ItemStatsEntity(symbol, acc, rtMs, bestRtMs, attempts, correct, srsStabilityDays, srsDueMs)
private fun ItemStatsEntity.toRow() = ItemStatsRow(symbol, acc, rtMs, bestRtMs, attempts, correct, srsStabilityDays, srsDueMs)
private fun ConfusionRow.toModel() = ConfusionEntity(expected, answered, count)
private fun ConfusionEntity.toRow() = ConfusionRow(expected, answered, count)
private fun SessionRow.toModel() = SessionEntity(id, mode, startedAt, endedAt, charWpm, effWpm, attempts, correct, learnedCount, unlocked)
private fun SessionEntity.toRow() = SessionRow(id, mode, startedAt, endedAt, charWpm, effWpm, attempts, correct, learnedCount, unlocked)
private fun AttemptRow.toModel() = AttemptEntity(id, sessionId, expected, answered, correct, rtMs, timestamp, inputMethod)
private fun AttemptEntity.toRow() = AttemptRow(id, sessionId, expected, answered, correct, rtMs, timestamp, inputMethod)
