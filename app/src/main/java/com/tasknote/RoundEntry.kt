package com.tasknote

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * One round of bids and tricks. Also used by the floating shortcut's quick sheet.
 *
 * Bidding is controlled by one button shared by all four players:
 * Set bids, then (if needed) Change bids once, then Lock bids.
 */
@Composable
fun RoundEntry(g: Game, round: Int, number: Int, totals: List<Int>, submit: (List<Score>) -> Unit) = key(round) {
    val bids = List(4) { rememberSaveable { mutableStateOf("") } }
    val tricks = List(4) { rememberSaveable { mutableStateOf("") } }
    // 0 typing, 1 set (one change left), 2 changing, 3 locked for good. One stage for the whole table.
    var stage by rememberSaveable { mutableStateOf(0) }
    val bidsEditable = stage == 0 || stage == 2
    val allBidsValid = bids.all { v -> v.value.toIntOrNull()?.let { it in g.minBid..g.totalTricks } == true }

    Text("Round $number", style = MaterialTheme.typography.titleLarge)

    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Bids", Modifier.weight(1f))
                when (stage) {
                    1 -> StatusPill("Bids set", MaterialTheme.colorScheme.primary)
                    2 -> StatusPill("Last change", androidx.compose.ui.graphics.Color(0xFFFB8C00))
                    3 -> StatusPill("Bids locked", MaterialTheme.colorScheme.secondary)
                }
            }
            when (stage) {
                0 -> GradientButton("Set bids", { stage = 1 }, Modifier.fillMaxWidth(), enabled = allBidsValid, height = 48.dp)
                1 -> SoftButton("Change bids (one time only)", { stage = 2 }, Modifier.fillMaxWidth())
                2 -> GradientButton("Lock bids", { stage = 3 }, Modifier.fillMaxWidth(), enabled = allBidsValid, height = 48.dp)
            }
            Text(
                when (stage) {
                    0 -> if (allBidsValid) "All four bids entered. Tap Set bids." else "Enter a bid from ${g.minBid} to ${g.totalTricks} for every player."
                    1 -> "You can change the bids once, or just enter the tricks."
                    2 -> "Edit the bids, then tap Lock bids. They can't be changed after this."
                    else -> "Bids are locked for this round."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
            )
        }
    }

    g.names.forEachIndexed { i, name ->
        val b = bids[i].value.toIntOrNull()
        val t = tricks[i].value.toIntOrNull()
        val preview = if (b != null && t != null) Scoring.format(Scoring.tenths(b, t, g.extraTenths)) else "–"
        AppCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text("Total ${Scoring.format(totals[i])}  ·  Round $preview", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        bids[i].value, { bids[i].value = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f),
                        label = { Text("Bid") }, singleLine = true, enabled = bidsEditable,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        tricks[i].value, { tricks[i].value = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f),
                        label = { Text("Tricks") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
        }
    }

    val b = bids.map { it.value.toIntOrNull() }
    val t = tricks.map { it.value.toIntOrNull() }
    val error = Scoring.error(b, t, g.rule) ?: if (stage == 1 || stage == 3) null else "Set the bids before submitting."
    if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    GradientButton("Submit round", { submit(List(4) { Score(g.id, round, it, b[it]!!, t[it]!!) }) }, Modifier.fillMaxWidth(), enabled = error == null)
}
