package com.tasknote

import java.math.BigDecimal

/** Per-match rules. extra is the value of each trick above the bid, in tenths. */
data class Rule(val extra: Int = 1, val total: Int = 13, val minBid: Int = 1)

/** All scores are integer tenths, so there is no floating-point error. */
object Scoring {
    fun tenths(bid: Int, tricks: Int, extra: Int = 1) =
        if (tricks >= bid) bid * 10 + (tricks - bid) * extra else -bid * 10

    fun error(bids: List<Int?>, tricks: List<Int?>, rule: Rule = Rule()): String? = when {
        bids.size != 4 || tricks.size != 4 || (bids + tricks).any { it == null } -> "Fill in every bid and trick count."
        bids.any { it !in rule.minBid..rule.total } -> "Each bid must be ${rule.minBid} to ${rule.total}."
        tricks.any { it !in 0..rule.total } -> "Tricks must be 0 to ${rule.total}."
        tricks.sumOf { it!! } != rule.total -> "Tricks must add up to ${rule.total}."
        else -> null
    }

    fun format(t: Int): String = BigDecimal.valueOf(t.toLong(), 1).toPlainString()

    fun winners(totals: List<Int>) = totals.indices.filter { totals[it] == totals.max() }
}
