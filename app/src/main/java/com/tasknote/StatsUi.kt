@file:OptIn(ExperimentalMaterial3Api::class)

package com.tasknote

import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class StatsUi(
    val loaded: Boolean = false, val games: List<Game> = emptyList(),
    val scores: List<Score> = emptyList(), val stats: List<Stat> = emptyList()
)

class StatsViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = Db.get(app).dao()
    val ui: StateFlow<StatsUi> = combine(dao.games(), dao.allScores()) { games, scores ->
        StatsUi(true, games, scores, statistics(games, scores))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUi())
}

@Composable
fun StatsScreen(onBack: () -> Unit, vm: StatsViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri ->
        context.save(uri) { it.write(csv(ui.games, ui.scores).toByteArray()) }
    }
    var a by rememberSaveable { mutableStateOf("") }
    var b by rememberSaveable { mutableStateOf("") }

    DetailScreen(
        title = "Player statistics", onBack = onBack,
        actions = { TextButton(onClick = { export.launch("call-break-history.csv") }, enabled = ui.scores.isNotEmpty()) { Text("Export CSV") } }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (ui.loaded && ui.stats.isEmpty()) item(key = "empty") {
                EmptyState(Icons.Filled.Favorite, "No statistics yet", "Finish a match to see player statistics.")
            }
            if (ui.stats.size >= 2) item(key = "h2h") {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Head to head")
                        Choices(ui.stats.map { it.name }, a) { a = it }
                        Choices(ui.stats.map { it.name }, b) { b = it }
                        if (a.isNotEmpty() && b.isNotEmpty() && a != b) {
                            val (x, y, tied) = headToHead(ui.games, ui.scores, a, b)
                            Text("$a $x to $y $b, $tied tied", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            items(ui.stats, key = { it.name }) { s ->
                AppCard(Modifier.fillMaxWidth().animateItem()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.name, style = MaterialTheme.typography.titleMedium)
                        Text("${s.matches} matches: ${s.wins} won, ${s.losses} lost, ${s.draws} drawn (${s.winPercent}% wins)")
                        LinearProgressIndicator({ s.winPercent / 100f }, Modifier.fillMaxWidth().padding(vertical = 6.dp))
                        Text(
                            "Average ${Scoring.format(s.average)}, best ${Scoring.format(s.high)}, lowest ${Scoring.format(s.low)}, ${s.rounds} rounds",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}
