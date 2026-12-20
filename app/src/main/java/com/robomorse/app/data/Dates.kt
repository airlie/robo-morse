package com.robomorse.app.data

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/** The local calendar day of an epoch-millisecond time. */
fun Long.toLocalDate(): LocalDate =
    Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.currentSystemDefault()).date

fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

fun today(): LocalDate = nowMs().toLocalDate()

fun LocalDate.minusDays(n: Int): LocalDate = minus(n, DateTimeUnit.DAY)

/** Whole days from [this] to [other]. */
fun LocalDate.daysUntil(other: LocalDate): Int = (other.toEpochDays() - toEpochDays()).toInt()

private val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "Dec 5". */
fun LocalDate.shortLabel(): String = "${monthNames[month.ordinal]} $day"

/** "2026-12-05". */
fun LocalDate.isoLabel(): String = toString()

fun timeZoneId(): String = TimeZone.currentSystemDefault().id
