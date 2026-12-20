package com.robomorse.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressionTest {
    private val order = Curriculum.KOCH_ORDER_LCWO

    private fun session(learned: Int = 2, start: Int = 1, stats: Map<Char, ItemStats> = emptyMap()) =
        PracticeSession(PracticeMode.KOCH, order, learned, stats, nowMs = { 1_000_000L }, random = Random(3), startGroupLength = start)

    private fun round(s: PracticeSession, right: (Char) -> Boolean): String {
        val p = s.nextPrompt()
        s.submit(p, p.map { c -> Answer(if (right(c)) c else other(s, c), 400.0) })
        return p
    }

    private fun other(s: PracticeSession, c: Char) = s.active.first { it != c }

    @Test
    fun groupsStartShortAndGrowWithAccuracy() {
        val s = session()
        assertEquals(1, s.nextPrompt().length)
        val lengths = mutableListOf<Int>()
        repeat(60) { lengths += round(s) { true }.length }
        assertEquals(MAX_GROUP_LENGTH, s.groupLength)
        // One step at a time.
        lengths.zipWithNext().forEach { (x, y) -> assertTrue(y <= maxOf(x, 4) + 1, lengths.toString()) }
    }

    @Test
    fun groupsShortenWhenStruggling() {
        val s = session(start = 3)
        repeat(4) { round(s) { false } }
        assertTrue(s.groupLength < 3)
    }

    @Test
    fun unlockWaitsForLongerGroups() {
        val solid = "KM".associate { it to ItemStats(it, acc = 0.97, rtMs = 450.0, attempts = 200, correct = 194) }
        val s = session(stats = solid)
        // 50 right answers at length 1 or 2 isn't enough while groups are still short.
        while (s.groupLength < UNLOCK_MIN_GROUP_LENGTH) {
            assertFalse(s.unlockReady())
            round(s) { true }
        }
        repeat(20) { round(s) { true } }
        assertTrue(s.unlockReady())
    }

    @Test
    fun newCharacterDropsToSinglesAndIsFocused() {
        val s = session(start = MAX_GROUP_LENGTH)
        val c = s.unlockNext()!!
        assertEquals(1, s.groupLength)
        val picks = (1..NEW_FOCUS_PICKS).map { s.nextPrompt().single() }
        assertTrue(picks.count { it == c } >= NEW_FOCUS_PICKS / 4, picks.toString())
    }

    @Test
    fun repeatedMixUpsTriggerAFocusPair() {
        val s = session(learned = 4, start = 1)
        assertNull(s.focusPairReady())
        s.submit("K", listOf(Answer('M', 400.0)))
        s.submit("M", listOf(Answer('K', 400.0)))
        assertNull(s.focusPairReady())
        s.submit("K", listOf(Answer('M', 400.0)))
        assertEquals('K' to 'M', s.focusPairReady())
        s.focusPairStarted()
        assertNull(s.focusPairReady())
    }

    @Test
    fun sideDrillDoesNotCountTowardProgress() {
        val s = session(start = 2)
        repeat(40) { s.submit("K", listOf(Answer('K', 400.0)), progress = false) }
        assertEquals(2, s.groupLength)
        assertEquals(0.0, s.rollingAccuracy)
        assertEquals(40, s.attemptCount)
    }

    @Test
    fun pairDrillAlternatesAndEnds() {
        val d = PairDrill('K', 'M', Random(1))
        val seq = (1..30).map { d.next().single() }
        assertTrue(seq.all { it == 'K' || it == 'M' })
        seq.windowed(3).forEach { assertFalse(it.toSet().size == 1, seq.toString()) }
        val e = PairDrill('K', 'M', Random(1))
        repeat(7) { assertFalse(e.record(true)) }
        assertFalse(e.finished)
        // 7 of 8 right one at a time: on to short groups, not finished yet.
        assertTrue(e.record(false))
        assertTrue(e.inGroups)
        assertFalse(e.finished)
        repeat(10) { val g = e.next(); assertTrue(g.length in 2..3 && g.all { it == 'K' || it == 'M' }, g) }
        repeat(3) { e.record(true) }
        e.record(false)
        assertFalse(e.passed)
        e.record(true)
        assertTrue(e.passed)
        val f = PairDrill('K', 'M')
        repeat(PairDrill.MAX_ITEMS) { f.record(it % 2 == 0) }
        assertTrue(f.finished)
        assertFalse(f.passed)
        assertNotNull(f)
    }
}

class WorstPairTest {
    private val learned = "KMRS".toSet()

    @Test
    fun findsAFrequentMixUp() {
        val recent = List(20) { 'K' to 'K' } + List(3) { 'K' to 'M' } + List(2) { 'M' to 'K' } + List(10) { 'R' to 'R' }
        assertEquals('K' to 'M', PairDrill.worstPair(recent, learned))
    }

    @Test
    fun ignoresRareOrDilutedMixUps() {
        assertNull(PairDrill.worstPair(List(3) { 'K' to 'M' }, learned))
        val diluted = List(60) { 'K' to 'K' } + List(4) { 'K' to 'M' }
        assertNull(PairDrill.worstPair(diluted, learned))
        // Misses with no answer, or answers outside the learned set, aren't mix-ups.
        assertNull(PairDrill.worstPair(List(6) { 'K' to null } + List(6) { 'K' to 'X' }, learned))
    }
}

class RestingTest {
    private val order = Curriculum.KOCH_ORDER_LCWO

    @Test
    fun restingCharactersAreLeftOutAndDontBlockUnlocking() {
        val learned = order.take(4)
        val rest = learned[2]
        val solid = learned.associate { it to ItemStats(it, acc = 0.97, rtMs = 450.0, attempts = 200, correct = 194) } +
            (rest to ItemStats(rest, acc = 0.5, rtMs = 1500.0, attempts = 200, correct = 100))
        val s = PracticeSession(PracticeMode.KOCH, order, 4, solid, random = Random(2), startGroupLength = MAX_GROUP_LENGTH, resting = setOf(rest))
        assertFalse(rest in s.active)
        repeat(40) {
            val p = s.nextPrompt()
            assertFalse(rest in p, p)
            s.submit(p, p.map { Answer(it, 400.0) })
        }
        assertTrue(s.unlockReady(), "a weak resting character doesn't hold up the next one")
        val without = PracticeSession(PracticeMode.KOCH, order, 4, solid, random = Random(2), startGroupLength = MAX_GROUP_LENGTH)
        repeat(40) { val p = without.nextPrompt(); without.submit(p, p.map { Answer(if (it == rest) learned[0] else it, 400.0) }) }
        assertFalse(without.unlockReady())
    }

    @Test
    fun alwaysKeepsTwoInPlay() {
        val s = PracticeSession(PracticeMode.KOCH, order, 2, emptyMap(), resting = setOf(order[0]))
        assertEquals(2, s.active.size)
        assertTrue(s.restingChars.isEmpty())
    }
}
