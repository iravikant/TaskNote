package com.tasknote

import org.junit.Assert.*
import org.junit.Test

class RuleTest {
    @Test fun extraTrickValue() = assertEquals("3.8", Scoring.format(Scoring.tenths(3, 5, 4)))

    @Test fun shorterRound() {
        val rule = Rule(1, 8, 1)
        assertNull(Scoring.error(listOf(2, 2, 2, 1), listOf(2, 2, 2, 2), rule))
        assertNotNull(Scoring.error(listOf(2, 2, 2, 1), listOf(3, 3, 3, 4), rule))
    }
}
