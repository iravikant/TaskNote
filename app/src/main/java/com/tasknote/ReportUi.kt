package com.tasknote

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val Loss = Color(0xFFD32F2F)

private fun medalColor(rank: Int) = when (rank) {
    1 -> Color(0xFFFFB300); 2 -> Color(0xFF90A4AE); 3 -> Color(0xFFB86F3A); else -> Color(0xFFB0BEC5)
}

/**
 * The match scorecard as a report: a gradient header, ranked standings with bars, a round-by-round
 * table showing each bid, the tricks taken and the points, and a few highlights. The PDF and image
 * exports draw the same [Report].
 */
@Composable
fun ScorecardReport(g: Game, scores: List<Score>, editable: Boolean, onEdit: (Int) -> Unit, onDelete: (Int) -> Unit) {
    val r = remember(g, scores) { buildReport(g, scores) }
    val brand = LocalBrand.current
    val maxTotal = r.standings.maxOf { it.total }.coerceAtLeast(1)

    AppCard(Modifier.fillMaxWidth().animateContentSize()) {
        Column(
            Modifier.fillMaxWidth().background(brand.brush)
                .drawBehind {
                    drawCircle(Color.White.copy(alpha = 0.14f), radius = size.height * 0.9f, center = Offset(size.width * 0.95f, -size.height * 0.1f))
                    drawCircle(Color.White.copy(alpha = 0.09f), radius = size.height * 0.5f, center = Offset(size.width * 0.62f, size.height * 1.15f))
                }
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("CALL BREAK  ·  SCORECARD", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                Text(
                    r.status, Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium, color = Color.White
                )
            }
            Text(r.headline, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${r.date}  ·  ${r.roundsText}  ·  ${r.rules}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Standings")
            r.standings.forEach { StandingRow(it, maxTotal, r.completed) }
            Spacer(Modifier.height(6.dp))
            SectionTitle("Round by round")
            RoundTable(r, g.names, editable, onEdit, onDelete)
            if (r.highlights.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                SectionTitle("Highlights")
                r.highlights.forEach { line ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(brand.brush))
                        Text(line, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun StandingRow(s: RankRow, maxTotal: Int, completed: Boolean) {
    val brand = LocalBrand.current
    val c = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val lead = s.rank == 1
    val frac by animateFloatAsState(s.total.coerceAtLeast(0).toFloat() / maxTotal, tween(700), label = "standingBar")
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .then(if (lead) Modifier.background(brand.brush(0.14f)) else Modifier.background(c.surfaceVariant.copy(alpha = 0.5f)))
            .then(if (lead) Modifier.border(1.dp, brand.brush(0.4f), shape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(medalColor(s.rank)), contentAlignment = Alignment.Center) {
            Text("${s.rank}", color = Color.White, style = MaterialTheme.typography.titleSmall)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.outlineVariant.copy(alpha = 0.6f))) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(CircleShape).background(brand.brush))
            }
            val won = "${s.roundsWon} ${if (s.roundsWon == 1) "round" else "rounds"} won"
            Text(if (completed && lead) "Winner  ·  $won" else won, style = MaterialTheme.typography.bodySmall, color = c.outline)
        }
        Text(Scoring.format(s.total), style = MaterialTheme.typography.titleLarge, color = if (s.total < 0) Loss else c.onSurface)
    }
}

@Composable
private fun RoundTable(r: Report, names: List<String>, editable: Boolean, onEdit: (Int) -> Unit, onDelete: (Int) -> Unit) {
    val brand = LocalBrand.current
    val c = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val white = Color.White
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, c.outlineVariant, shape)) {
        Row(Modifier.fillMaxWidth().background(brand.brush).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("#", Modifier.width(30.dp), textAlign = TextAlign.Center, color = white, style = MaterialTheme.typography.labelMedium)
            names.forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, color = white, style = MaterialTheme.typography.labelMedium)
            }
            if (editable) Spacer(Modifier.width(72.dp))
        }
        r.rounds.forEachIndexed { i, row ->
            Row(
                Modifier.fillMaxWidth().background(if (i % 2 == 0) c.surfaceVariant.copy(alpha = 0.35f) else Color.Transparent).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${row.index}", Modifier.width(30.dp), textAlign = TextAlign.Center, color = c.outline, style = MaterialTheme.typography.labelMedium)
                row.cells.forEachIndexed { seat, cell ->
                    Column(
                        Modifier.weight(1f).padding(horizontal = 3.dp).clip(RoundedCornerShape(8.dp))
                            .then(if (seat in row.bestSeats) Modifier.background(brand.brush(0.16f)) else Modifier)
                            .padding(vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("${cell.bid} / ${cell.tricks}", style = MaterialTheme.typography.labelSmall, color = c.outline)
                        Text(Scoring.format(cell.points), style = MaterialTheme.typography.titleSmall, color = if (cell.points < 0) Loss else c.onSurface)
                    }
                }
                if (editable) {
                    IconButton(onClick = { onEdit(row.number) }, Modifier.size(36.dp)) { Icon(Icons.Filled.Edit, "Edit round ${row.index}", Modifier.size(16.dp), tint = c.outline) }
                    IconButton(onClick = { onDelete(row.number) }, Modifier.size(36.dp)) { Icon(Icons.Filled.Delete, "Delete round ${row.index}", Modifier.size(16.dp), tint = c.outline) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(brand.brush(0.20f)).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Σ", Modifier.width(30.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
            r.totals.forEachIndexed { seat, t ->
                Text(
                    Scoring.format(t), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
                    color = if (seat in r.leaders) c.primary else c.onSurface
                )
            }
            if (editable) Spacer(Modifier.width(72.dp))
        }
    }
}
