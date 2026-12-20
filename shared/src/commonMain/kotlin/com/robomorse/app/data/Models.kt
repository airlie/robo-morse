package com.robomorse.app.data

import kotlinx.serialization.Serializable

/*
 * Stored practice data. On Android these are kept in a Room database (with their own
 * table classes); on the web, in the browser's storage.
 */

@Serializable
data class ItemStatsEntity(
    val symbol: String,
    val acc: Double,
    val rtMs: Double?,
    val bestRtMs: Double?,
    val attempts: Int,
    val correct: Int,
    val srsStabilityDays: Double,
    val srsDueMs: Long,
)

@Serializable
data class ConfusionEntity(
    val expected: String,
    val answered: String,
    val count: Int,
)

@Serializable
data class SessionEntity(
    val id: Long = 0,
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

@Serializable
data class AttemptEntity(
    val id: Long = 0,
    val sessionId: Long,
    val expected: String,
    val answered: String?,
    val correct: Boolean,
    val rtMs: Double?,
    val timestamp: Long,
    val inputMethod: String,
)

/** Accuracy and response time for one character in one session (for trend charts). */
data class CharSessionPoint(
    val sessionId: Long,
    val startedAt: Long,
    val attempts: Int,
    val correct: Int,
    val avgRtMs: Double?,
)
