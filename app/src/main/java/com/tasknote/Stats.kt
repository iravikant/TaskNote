package com.tasknote

import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

data class Stat(val name: String, val matches: Int, val wins: Int, val draws: Int, val average: Int, val high: Int, val low: Int, val rounds: Int) {
    val losses get() = matches - wins - draws
    val winPercent get() = wins * 100 / matches
}

fun day(time: Long): String = if (time == 0L) "Unknown date" else DateFormat.getDateInstance().format(Date(time))

fun total(rows: List<Score>, seat: Int, rule: Rule) =
    rows.filter { it.seat == seat }.sumOf { Scoring.tenths(it.bid, it.tricks, rule.extra) }

/** Completed matches only; players are matched by name, ignoring case. */
fun statistics(games: List<Game>, scores: List<Score>): List<Stat> {
    val byGame = scores.groupBy { it.gameId }
    val results = games.filter { it.completed }.flatMap { g ->
        val rows = byGame[g.id].orEmpty()
        val totals = List(4) { total(rows, it, g.rule) }
        val winners = Scoring.winners(totals)
        g.names.mapIndexed { i, name -> Result(name, totals[i], i in winners, winners.size > 1, rows.size / 4) }
    }
    return results.groupBy { it.name.lowercase() }.values.map { r ->
        Stat(
            r.first().name, r.size, r.count { it.top && !it.shared }, r.count { it.top && it.shared },
            r.map { it.total }.average().roundToInt(), r.maxOf { it.total }, r.minOf { it.total }, r.sumOf { it.rounds }
        )
    }.sortedByDescending { it.wins }
}

private data class Result(val name: String, val total: Int, val top: Boolean, val shared: Boolean, val rounds: Int)

private fun cell(text: String): String {
    val safe = if (text.firstOrNull() in listOf('=', '+', '-', '@')) "'$text" else text
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

fun csv(games: List<Game>, scores: List<Score>): String {
    val byId = games.associateBy { it.id }
    val number = scores.groupBy { it.gameId }.mapValues { e -> e.value.map { it.round }.distinct().sorted() }
    return "match,date,status,round,player,bid,tricks,score\n" + scores.mapNotNull { s ->
        val g = byId[s.gameId] ?: return@mapNotNull null
        listOf(
            "${g.id}", cell(day(g.date)), if (g.completed) "Completed" else "In progress",
            "${number.getValue(g.id).indexOf(s.round) + 1}", cell(g.names[s.seat]),
            "${s.bid}", "${s.tricks}", Scoring.format(Scoring.tenths(s.bid, s.tricks, g.rule.extra))
        ).joinToString(",")
    }.joinToString("\n")
}

fun scorecard(g: Game, scores: List<Score>): List<List<String>> {
    val totals = List(4) { total(scores, it, g.rule) }
    val rounds = scores.groupBy { it.round }.toSortedMap().values.mapIndexed { i, rows ->
        listOf("${i + 1}") + rows.sortedBy { it.seat }.map { Scoring.format(Scoring.tenths(it.bid, it.tricks, g.rule.extra)) }
    }
    val result = if (!g.completed) "In progress" else
        Scoring.winners(totals).let { w -> (if (w.size > 1) "Tie: " else "Winner: ") + w.joinToString { g.names[it] } }
    return listOf(listOf("Call Break, ${day(g.date)}"), listOf("Round") + g.names) + rounds +
        listOf(listOf("Total") + totals.map(Scoring::format), listOf(result))
}

fun headToHead(games: List<Game>, scores: List<Score>, a: String, b: String): Triple<Int, Int, Int> {
    val byGame = scores.groupBy { it.gameId }
    var x = 0; var y = 0; var tied = 0
    games.filter { it.completed }.forEach { g ->
        val i = g.names.indexOfFirst { it.equals(a, true) }
        val j = g.names.indexOfFirst { it.equals(b, true) }
        if (i >= 0 && j >= 0) {
            val rows = byGame[g.id].orEmpty()
            val d = total(rows, i, g.rule) - total(rows, j, g.rule)
            if (d > 0) x++ else if (d < 0) y++ else tied++
        }
    }
    return Triple(x, y, tied)
}
