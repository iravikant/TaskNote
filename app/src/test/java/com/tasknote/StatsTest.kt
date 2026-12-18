package com.tasknote

import org.junit.Assert.*
import org.junit.Test

class StatsTest {
    private val game = Game(1, "=cmd", "Bea", "Cy", "Di", completed = true, date = 0)
    private val rows = listOf(
        Score(1, 1, 0, 3, 3), Score(1, 1, 1, 2, 1), Score(1, 1, 2, 4, 5), Score(1, 1, 3, 1, 4)
    )

    @Test fun headToHeadCountsWinner() = assertEquals(Triple(1, 0, 0), headToHead(listOf(game), rows, "=CMD", "bea"))

    @Test fun statisticsUseCompletedMatches() {
        val stats = statistics(listOf(game), rows)
        assertEquals(4, stats.size)
        assertEquals(1, stats.first { it.name == "Cy" }.wins)
    }

    @Test fun csvNeutralisesFormulas() = assertTrue(csv(listOf(game), rows).contains("\"'=cmd\""))

    @Test fun repeatingTaskMovesIntoTheFuture() {
        assertTrue(nextDue(0L, "Daily", 100L) > 100L)
        assertTrue(nextDue(0L, "Weekly", 100L) > 100L)
        assertTrue(nextDue(0L, "Monthly", 100L) > 100L)
    }
}
