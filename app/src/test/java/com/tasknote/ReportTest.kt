package com.tasknote

import org.junit.Assert.*
import org.junit.Test

class ReportTest {
    private val game = Game(id = 1, p1 = "Ali", p2 = "Bea", p3 = "Cy", p4 = "Dee")

    // Points: Ali 3.0, Bea 3.1, Cy 3.0, Dee -4.0
    private val round1 = listOf(Score(1, 1, 0, 3, 3), Score(1, 1, 1, 3, 4), Score(1, 1, 2, 3, 3), Score(1, 1, 3, 4, 3))

    @Test fun tiedTotalsShareARank() {
        val r = buildReport(game, round1)
        assertEquals(listOf("Bea", "Ali", "Cy", "Dee"), r.standings.map { it.name })
        assertEquals(listOf(1, 2, 2, 4), r.standings.map { it.rank })
    }

    @Test fun roundWinnerIsCountedAndHighlighted() {
        val r = buildReport(game, round1)
        assertEquals(listOf(1), r.rounds[0].bestSeats)
        assertEquals(1, r.standings.first { it.name == "Bea" }.roundsWon)
        assertTrue(r.highlights.any { it.startsWith("Best round: Bea") })
    }

    @Test fun headlineFollowsTheMatchState() {
        assertEquals("Leading: Bea", buildReport(game, round1).headline)
        assertEquals("Winner: Bea", buildReport(game.copy(completed = true), round1).headline)
        assertEquals("Match paused", buildReport(game.copy(paused = true), round1).headline)
        assertEquals("New match", buildReport(game, emptyList()).headline)
    }

    @Test fun roundWhereEveryoneTiesHasNoRoundWinner() {
        val even = List(4) { Score(1, 1, it, 3, 3) }
        assertTrue(buildReport(game, even).rounds[0].bestSeats.isEmpty())
    }
}
