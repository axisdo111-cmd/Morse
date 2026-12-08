package com.morsepro.app

import com.morsepro.app.morse.Exercise
import com.morsepro.app.morse.ExercisePhase
import com.morsepro.app.morse.ExerciseState
import com.morsepro.app.morse.MorseCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ExerciseTest {

    @Test fun levelsOnlyContainEncodableChars() {
        for (l in 1..Exercise.levelCount) {
            assertTrue(Exercise.letters(l).all { MorseCode.encode(it) != null })
        }
        assertTrue(Exercise.letters(1).all { MorseCode.encode(it)!!.length <= 2 })
        assertTrue(Exercise.letters(2).all { MorseCode.encode(it)!!.length <= 3 })
    }

    @Test fun neverSameLetterTwiceInARow() {
        val r = Random(42)
        var prev: Char? = null
        repeat(500) {
            val c = Exercise.pick(1, prev, emptyList(), r)
            assertNotEquals(prev, c)
            assertTrue(c in Exercise.letters(1))
            prev = c
        }
    }

    @Test fun missedLettersComeBackOften() {
        val r = Random(7)
        val hits = (1..1000).count { Exercise.pick(3, 'E', listOf('Q'), r) == 'Q' }
        assertTrue("Q tiré $hits fois", hits > 400)
    }

    @Test fun scoringAndMissedList() {
        var s = ExerciseState(target = 'K')
        s = s.answer('R')
        assertEquals(ExercisePhase.WRONG, s.phase)
        assertEquals(0, s.correct); assertEquals(1, s.total)
        assertEquals(listOf('K'), s.missed)
        s = s.next('K').answer('K')
        assertEquals(ExercisePhase.RIGHT, s.phase)
        assertEquals(1, s.correct); assertEquals(2, s.total)
        assertTrue(s.missed.isEmpty())
        assertEquals(listOf('K' to false, 'K' to true), s.history)
    }
}
