package com.robomorse.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PacingTest {
    @Test
    fun gapFollowsResponseTimes() {
        val p = GroupPacer(1000.0)
        repeat(30) { p.recordTime(1800.0) }
        assertTrue(p.gapMs > 1700, "slow answers widen the gap: ${p.gapMs}")
        repeat(60) { p.recordTime(300.0) }
        assertTrue(p.gapMs < 400, "quick answers narrow it again: ${p.gapMs}")
        repeat(100) { p.recordMiss() }
        assertEquals(GroupPacer.MAX_GAP_MS, p.gapMs)
    }

    @Test
    fun gapIsAFloorOnNormalSpacing() {
        val t = MorseTiming(20.0, 11.0)
        val normal = t.charGapMs
        assertEquals(normal, t.copy(minCharGapMs = 100.0).charGapMs)
        assertEquals(1500.0, t.copy(minCharGapMs = 1500.0).charGapMs)
        assertEquals(t.wordGapMs, t.copy(minCharGapMs = 1500.0).wordGapMs)
    }

    @Test
    fun mirrorSwaps() {
        fun typed(s: String) = s.map { it }
        assertEquals('R' to 'K', mirrorSwap("RRKK", typed("KKRR")))
        assertEquals('R' to 'K', mirrorSwap("RRKR", typed("KKRK")))
        assertEquals('U' to 'K', mirrorSwap("UUKU", typed("KKUK")))
        assertEquals('R' to 'K', mirrorSwap("RK", typed("KR")))
        assertNull(mirrorSwap("RR", typed("KK")), "only one of the two was sent")
        assertNull(mirrorSwap("RKK", typed("KRK")), "order, not labels")
        assertNull(mirrorSwap("RRK", typed("KKU")))
        assertNull(mirrorSwap("RKM", typed("KRU")), "something else wrong too")
        assertNull(mirrorSwap("RK", listOf('K', null)))
        assertNull(mirrorSwap("RK", typed("RK")))
    }
}

class PacingDistractionTest {
    @Test
    fun distractedAnswersAreLeftOut() {
        val p = GroupPacer(800.0)
        repeat(30) { p.recordTime(800.0) }
        repeat(10) { p.recordTime(20_000.0) }
        assertEquals(800.0, p.gapMs, 1.0)
        assertTrue(GroupPacer.MAX_GAP_MS <= 2000.0)
    }
}

class ListenDrillTest {
    @Test
    fun picksFromTheSetFavouringWeakOnes() {
        val stats = mapOf(
            'K' to ItemStats('K', acc = 0.98, rtMs = 400.0, attempts = 100, correct = 98),
            'M' to ItemStats('M', acc = 0.98, rtMs = 400.0, attempts = 100, correct = 98),
            'R' to ItemStats('R', acc = 0.60, rtMs = 900.0, attempts = 100, correct = 60),
        )
        val d = ListenDrill("KMR".toList(), stats, kotlin.random.Random(5))
        val seq = (1..600).map { d.next().single() }
        assertTrue(seq.all { it in "KMR" })
        seq.zipWithNext().forEach { (x, y) -> assertTrue(x != y) }
        assertTrue(seq.count { it == 'R' } > seq.count { it == 'K' }, "weak R comes up more")
        assertEquals(2, d.next(2).length)
        assertEquals("K", ListenDrill(listOf('K')).next())
    }
}

class ListenMixTest {
    @Test
    fun mixesTheChosenKinds() {
        val mix = ListenMix(ListenDrill("KMR".toList()), kotlin.random.Random(3))
        val items = (1..300).map { mix.next(setOf(ListenKind.CHARACTERS, ListenKind.Q_CODES, ListenKind.PROSIGNS), 2) }
        assertTrue(items.any { it.sound.length == 2 && it.sound.all { c -> c in "KMR" } })
        assertTrue(items.any { it.sound.startsWith("Q") && it.spoken.contains(".") })
        assertTrue(items.any { it.sound == "<AR>" && it.spoken.startsWith("A R.") })
        items.zipWithNext().forEach { (a, b) -> assertTrue(a.sound != b.sound) }
        assertTrue(ListenContent.words.none { it in CopyContent.meanings })
        assertTrue("TNX" in ListenContent.abbreviations && "QSL" in ListenContent.qCodes)
    }

    @Test
    fun prosignsRunTogether() {
        val t = MorseTiming(20.0, 20.0)
        val ar = MorseRenderer.render("<AR>", t, leadInMs = 0.0)
        val separate = MorseRenderer.render("AR", t, leadInMs = 0.0)
        assertEquals(1, ar.chars.size)
        assertEquals(separate.totalMs - t.charGapMs + t.elementGapMs, ar.totalMs, 0.001)
    }
}
