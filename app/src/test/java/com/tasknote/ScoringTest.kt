package com.tasknote

import org.junit.Assert.*
import org.junit.Test

class ScoringTest {
    @Test fun scoring() {
        assertEquals("3.2", Scoring.format(Scoring.tenths(3, 5)))
        assertEquals("-4.0", Scoring.format(Scoring.tenths(4, 3)))
    }
    @Test fun tricksMustTotal13() {
        assertNotNull(Scoring.error(listOf(3, 4, 2, 3), listOf(4, 3, 2, 5)))
        assertNull(Scoring.error(listOf(3, 4, 2, 3), listOf(4, 3, 2, 4)))
    }
    @Test fun tie() = assertEquals(listOf(0, 2), Scoring.winners(listOf(50, 20, 50, -10)))
}
