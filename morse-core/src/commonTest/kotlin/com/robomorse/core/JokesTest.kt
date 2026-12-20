package com.robomorse.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class JokesTest {
    @Test
    fun everyPunchlineCanBeKeyedAndIsShort() {
        for ((setup, punchline) in Jokes.all) {
            assertTrue(setup.isNotBlank())
            assertTrue(punchline.all { it == ' ' || MorseCode.patternOf(it) != null }, "can't key: $punchline")
            assertEquals(punchline.uppercase(), punchline)
            assertTrue(punchline.split(' ').size <= 6, "too long: $punchline")
        }
        assertEquals(Jokes.all.size, Jokes.all.map { it.second }.distinct().size)
    }

    @Test
    fun aJokeItemLeadsWithItsSetup() {
        val item = ListenContent.random(ListenKind.JOKES, Random(1))
        val setup = assertNotNull(item.lead)
        assertEquals(item.sound, Jokes.all.first { it.first == setup }.second)
    }

    @Test
    fun jokesMixWithOtherKinds() {
        val mix = ListenMix(ListenDrill("KM".toList(), emptyMap()), Random(3))
        val items = (1..40).map { mix.next(setOf(ListenKind.JOKES, ListenKind.WORDS), 1) }
        assertTrue(items.any { it.lead != null })
        assertTrue(items.any { it.lead == null })
    }
}

class FormatTest {
    @Test
    fun fixedRoundsLikePrintf() {
        assertEquals("2.5", 2.46.fixed(1))
        assertEquals("3.0", 2.96.fixed(1))
        assertEquals("12", 11.6.fixed(0))
        assertEquals("0.0", (-0.01).fixed(1))
        assertEquals("-1.5", (-1.46).fixed(1))
    }
}
