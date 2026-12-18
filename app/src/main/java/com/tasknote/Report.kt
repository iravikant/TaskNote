package com.tasknote

/** One player's line in the standings. Tied totals share a rank (1, 2, 2, 4). */
data class RankRow(val seat: Int, val name: String, val total: Int, val rank: Int, val roundsWon: Int)

/** What one player did in one round: the bid, the tricks taken, and the points that earned. */
data class ReportCell(val bid: Int, val tricks: Int, val points: Int)

/** [number] is the stored round number (used to edit or delete it); [index] is its position, 1, 2, 3... */
data class ReportRound(val number: Int, val index: Int, val cells: List<ReportCell>, val bestSeats: List<Int>)

/** Everything the on-screen scorecard and the exported PDF and image show, computed once. */
data class Report(
    val headline: String, val date: String, val roundsText: String, val rules: String, val status: String,
    val completed: Boolean, val standings: List<RankRow>, val rounds: List<ReportRound>,
    val totals: List<Int>, val leaders: List<Int>, val highlights: List<String>
)

fun buildReport(g: Game, scores: List<Score>): Report {
    val names = g.names
    val rounds = scores.groupBy { it.round }.toSortedMap().entries.mapIndexed { i, (number, rows) ->
        val bySeat = rows.associateBy { it.seat }
        val cells = List(4) { seat ->
            bySeat[seat]?.let { ReportCell(it.bid, it.tricks, Scoring.tenths(it.bid, it.tricks, g.extraTenths)) } ?: ReportCell(0, 0, 0)
        }
        val best = cells.maxOf { it.points }
        // A round where everyone scored the same has no round winner.
        val winners = cells.indices.filter { cells[it].points == best }.let { if (it.size == 4) emptyList() else it }
        ReportRound(number, i + 1, cells, winners)
    }
    val totals = List(4) { total(scores, it, g.rule) }
    val leaders = if (scores.isEmpty()) emptyList() else Scoring.winners(totals)

    val won = IntArray(4)
    rounds.forEach { r -> r.bestSeats.forEach { won[it]++ } }
    var prevTotal = 0
    var prevRank = 0
    val standings = totals.indices.sortedByDescending { totals[it] }.mapIndexed { i, seat ->
        val rank = if (i > 0 && totals[seat] == prevTotal) prevRank else i + 1
        prevTotal = totals[seat]
        prevRank = rank
        RankRow(seat, names[seat], totals[seat], rank, won[seat])
    }

    val headline = when {
        g.completed && leaders.isNotEmpty() -> (if (leaders.size > 1) "Tie: " else "Winner: ") + leaders.joinToString { names[it] }
        g.paused -> "Match paused"
        leaders.isEmpty() -> "New match"
        else -> "Leading: " + leaders.joinToString { names[it] }
    }

    val highlights = mutableListOf<String>()
    if (rounds.isNotEmpty()) {
        val best = rounds.flatMap { r -> r.cells.mapIndexed { seat, c -> Triple(r.index, seat, c.points) } }.maxByOrNull { it.third }
        if (best != null) highlights += "Best round: ${names[best.second]} scored ${Scoring.format(best.third)} in round ${best.first}"
        val made = List(4) { seat -> rounds.count { it.cells[seat].tricks >= it.cells[seat].bid } }
        val most = made.max()
        highlights += "Most bids made: ${made.indices.filter { made[it] == most }.joinToString { names[it] }} ($most of ${rounds.size})"
        if (standings[0].total > standings[1].total) {
            highlights += (if (g.completed) "Won by " else "Leading by ") +
                "${Scoring.format(standings[0].total - standings[1].total)} points over ${standings[1].name}"
        }
    }

    return Report(
        headline = headline, date = day(g.date),
        roundsText = if (rounds.size == 1) "1 round" else "${rounds.size} rounds",
        rules = "${g.totalTricks} tricks · min bid ${g.minBid} · extra ${Scoring.format(g.extraTenths)}",
        status = if (g.completed) "Completed" else if (g.paused) "Paused" else "Live",
        completed = g.completed, standings = standings, rounds = rounds, totals = totals, leaders = leaders, highlights = highlights
    )
}
