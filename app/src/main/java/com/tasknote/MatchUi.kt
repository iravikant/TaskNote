@file:OptIn(ExperimentalMaterial3Api::class)

package com.tasknote

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Match list
// ---------------------------------------------------------------------------------------------

data class MatchItem(val game: Game, val totals: List<Int>, val rounds: Int)
data class MatchesUi(val loaded: Boolean = false, val hasAny: Boolean = false, val items: List<MatchItem> = emptyList())

class MatchesViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = Db.get(app).dao()
    private val query = MutableStateFlow("")

    val ui: StateFlow<MatchesUi> = combine(dao.games(), dao.allScores(), query) { games, scores, q ->
        val byGame = scores.groupBy { it.gameId }
        MatchesUi(
            loaded = true, hasAny = games.isNotEmpty(),
            items = games.filter { g -> g.names.any { it.contains(q.trim(), ignoreCase = true) } }.map { g ->
                val rows = byGame[g.id].orEmpty()
                MatchItem(g, List(4) { seat -> total(rows, seat, g.rule) }, rows.map { it.round }.distinct().size)
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchesUi())

    fun setQuery(text: String) { query.value = text }

    fun delete(game: Game) {
        AppScope.launch {
            val rows = dao.allScores().first().filter { it.gameId == game.id }
            dao.delete(game)
            Messenger.show("Match deleted", "Undo") { AppScope.launch { dao.restore(game, rows) } }
        }
    }
}

@Composable
private fun MatchCard(item: MatchItem, onOpen: () -> Unit) {
    val g = item.game
    val leaders = if (item.rounds == 0) emptyList() else Scoring.winners(item.totals)
    val statusColor = if (g.completed) MaterialTheme.colorScheme.secondary else if (g.paused) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
    AppCard(
        onClick = onOpen, modifier = Modifier.fillMaxWidth(),
        stripe = Brush.verticalGradient(listOf(statusColor, statusColor.copy(alpha = 0.35f)))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(day(g.date), style = MaterialTheme.typography.titleMedium)
                    Text("${item.rounds} rounds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                when {
                    g.completed -> StatusPill("Completed", MaterialTheme.colorScheme.secondary)
                    g.paused -> StatusPill("Paused", MaterialTheme.colorScheme.outline)
                    else -> StatusPill("Live", MaterialTheme.colorScheme.primary)
                }
            }
            g.names.chunked(2).forEachIndexed { row, pair ->
                Row {
                    pair.forEachIndexed { col, name ->
                        val seat = row * 2 + col
                        val lead = seat in leaders
                        Text(
                            "$name  ${Scoring.format(item.totals[seat])}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (lead) FontWeight.Bold else FontWeight.Normal,
                            color = if (lead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MatchesScreen(onNew: () -> Unit, onOpen: (Long) -> Unit, onStats: () -> Unit, vm: MatchesViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) { vm.setQuery(query) }
    OnReselect(Routes.MATCHES) { list.animateScrollToItem(0) }
    val expanded by remember { derivedStateOf { list.firstVisibleItemIndex == 0 } }

    TabScreen(
        title = "Call Break",
        actions = { TextButton(onClick = onStats) { Text("Statistics") } },
        fab = { AddFab("New match", Icons.Filled.Add, expanded, onNew) }
    ) {
        LazyColumn(
            Modifier.weight(1f), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navClearance() + 72.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (ui.hasAny) item(key = "search") { SearchField(query, { query = it }, "Search by player") }
            if (ui.loaded && ui.items.isEmpty()) item(key = "empty") {
                EmptyState(
                    Icons.Filled.Favorite,
                    if (ui.hasAny) "No matches found" else "No matches yet",
                    if (ui.hasAny) "Try a different name." else "Tap New match and enter four players to start."
                )
            }
            items(ui.items, key = { it.game.id }) { item ->
                SwipeToDelete(onDelete = { vm.delete(item.game) }, modifier = Modifier.animateItem()) {
                    MatchCard(item) { onOpen(item.game.id) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// New match
// ---------------------------------------------------------------------------------------------

class NewMatchViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = Db.get(app).dao()
    private var starting = false

    val known: StateFlow<List<String>> = dao.games()
        .map { games -> games.flatMap { it.names }.distinctBy { it.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun start(names: List<String>, rule: Rule, onStarted: (Long) -> Unit) {
        if (starting) return
        starting = true
        viewModelScope.launch {
            val id = dao.add(Game(p1 = names[0], p2 = names[1], p3 = names[2], p4 = names[3], extraTenths = rule.extra, totalTricks = rule.total, minBid = rule.minBid))
            onStarted(id)
        }
    }
}

@Composable
fun NewMatchScreen(onBack: () -> Unit, onStarted: (Long) -> Unit, vm: NewMatchViewModel = viewModel()) {
    val known by vm.known.collectAsStateWithLifecycle()
    val names = List(4) { rememberSaveable { mutableStateOf("") } }
    val trickCount = rememberSaveable { mutableStateOf("13") }
    val lowBid = rememberSaveable { mutableStateOf("1") }
    val extra = rememberSaveable { mutableStateOf("1") }

    val rule = Rule(extra.value.toIntOrNull() ?: -1, trickCount.value.toIntOrNull() ?: -1, lowBid.value.toIntOrNull() ?: -1)
    val ruleOk = rule.total in 5..13 && rule.minBid in 1..rule.total && rule.extra in 0..10
    val trimmed = names.map { it.value.trim() }
    val distinct = trimmed.map { it.lowercase() }.distinct().size == 4
    val ready = trimmed.all { it.isNotEmpty() } && distinct && ruleOk

    DetailScreen(
        title = "New match", onBack = onBack,
        bottomBar = { BottomAction("Start match", ready) { vm.start(trimmed, rule, onStarted) } }
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle("Players")
            names.forEachIndexed { i, n ->
                OutlinedTextField(
                    n.value, { n.value = it }, Modifier.fillMaxWidth(), label = { Text("Player ${i + 1}") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                )
            }
            if (trimmed.count { it.isNotEmpty() } == 4 && !distinct) {
                Text("Each player needs a different name.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (known.isNotEmpty()) {
                SectionTitle("Recent players")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    known.forEach { name ->
                        AppChip(name, false, { names.firstOrNull { it.value.isBlank() }?.value = name })
                    }
                }
            }
            SectionTitle("Scoring rules")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Tricks" to trickCount, "Min bid" to lowBid, "Extra x0.1" to extra).forEach { (label, state) ->
                    OutlinedTextField(
                        state.value, { state.value = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f),
                        label = { Text(label, maxLines = 1) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            Text(
                if (ruleOk) "Standard is 13 tricks, min bid 1, extra trick 1 (0.1 point)." else "Use 5 to 13 tricks, min bid from 1, extra trick 0 to 10.",
                style = MaterialTheme.typography.bodySmall,
                color = if (ruleOk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Match detail
// ---------------------------------------------------------------------------------------------

sealed interface MatchUi {
    data object Loading : MatchUi
    data object Missing : MatchUi
    data class Ready(val game: Game, val scores: List<Score>) : MatchUi
}

class MatchViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    private val dao = Db.get(app).dao()
    private val id: Long = handle.get<Long>("id") ?: 0L
    private var last: Game? = null

    /** Keeps showing the last known match while it is being deleted, so the screen does not flash "not found" as it closes. */
    val ui: StateFlow<MatchUi> = combine<Game?, List<Score>, MatchUi>(dao.game(id), dao.scores(id)) { g, s ->
        if (g != null) last = g
        val shown = g ?: last
        if (shown == null) MatchUi.Missing else MatchUi.Ready(shown, s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchUi.Loading)

    fun addRound(rows: List<Score>) {
        viewModelScope.launch { if (runCatching { dao.addRound(rows) }.isSuccess) Messenger.show("Round saved") }
    }
    fun setPaused(paused: Boolean) { viewModelScope.launch { dao.pause(id, paused) } }
    fun finish() { viewModelScope.launch { dao.complete(id) } }
    fun reopen() { viewModelScope.launch { dao.reopen(id) } }
    fun updateRound(rows: List<Score>) { viewModelScope.launch { dao.updateRound(rows) } }

    fun deleteRound(number: Int, rows: List<Score>) {
        AppScope.launch { dao.deleteRound(id, number) }
        Messenger.show("Round deleted", "Undo") { AppScope.launch { runCatching { dao.addRound(rows) } } }
    }

    fun deleteMatch(game: Game, rows: List<Score>) {
        AppScope.launch { dao.delete(game) }
        Messenger.show("Match deleted", "Undo") { AppScope.launch { dao.restore(game, rows) } }
    }
}

@Composable
fun MatchScreen(onBack: () -> Unit, onClosed: () -> Unit, vm: MatchViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    when (val u = ui) {
        MatchUi.Loading -> DetailScreen("Call Break", onBack) { p ->
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        MatchUi.Missing -> DetailScreen("Call Break", onBack) { p ->
            EmptyState(Icons.Filled.Favorite, "Match not found", "It may have been deleted.", Modifier.padding(p))
        }
        is MatchUi.Ready -> MatchContent(u.game, u.scores, vm, onBack, onClosed)
    }
}

@Composable
private fun ScoreTile(name: String, total: Int, leading: Boolean, modifier: Modifier) {
    val brand = LocalBrand.current
    val ink = if (leading) Color.White else MaterialTheme.colorScheme.onSurface
    val body: @Composable ColumnScope.() -> Unit = {
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = ink)
        AnimatedContent(
            targetState = total, label = "total",
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }
        ) { Text(Scoring.format(it), style = MaterialTheme.typography.headlineMedium, color = ink) }
        if (leading) Text("Leading", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
    }
    if (leading) {
        val shape = MaterialTheme.shapes.medium
        Column(
            modifier.shadow(12.dp, shape, ambientColor = brand.start, spotColor = brand.start).clip(shape).background(brand.brush).padding(14.dp),
            content = body
        )
    } else {
        AppCard(modifier) { Column(Modifier.padding(14.dp), content = body) }
    }
}

@Composable
private fun MatchContent(g: Game, scores: List<Score>, vm: MatchViewModel, onBack: () -> Unit, onClosed: () -> Unit) {
    val rounds = scores.groupBy { it.round }
    val totals = List(4) { total(scores, it, g.rule) }
    val leaders = if (scores.isEmpty()) emptyList() else Scoring.winners(totals)
    var editing by remember { mutableStateOf<List<Score>?>(null) }
    var deletingRound by remember { mutableStateOf<Int?>(null) }
    var finishing by remember { mutableStateOf(false) }
    var deletingMatch by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var celebrate by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    BackHandler(enabled = celebrate) { celebrate = false }

    Box(Modifier.fillMaxSize()) {
    DetailScreen(
        title = "Call Break", onBack = onBack,
        actions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }) {
                    if (!g.completed) DropdownMenuItem(
                        text = { Text(if (g.paused) "Resume match" else "Pause match") },
                        onClick = { menu = false; vm.setPaused(!g.paused) }
                    )
                    DropdownMenuItem(text = { Text("Delete match", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; deletingMatch = true })
                }
            }
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "rules") {
                Text(
                    "${g.totalTricks} tricks, min bid ${g.minBid}, extra trick ${Scoring.format(g.extraTenths)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                )
            }
            item(key = "scoreboard") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    g.names.chunked(2).forEachIndexed { row, pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEachIndexed { col, name ->
                                val seat = row * 2 + col
                                ScoreTile(name, totals[seat], seat in leaders, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            if (g.completed) {
                item(key = "winner") {
                    val w = Scoring.winners(totals)
                    Column(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                            .background(LocalBrand.current.brush).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text((if (w.size > 1) "Tie: " else "Winner: ") + w.joinToString { g.names[it] }, style = MaterialTheme.typography.titleLarge, color = Color.White)
                        OutlinedButton(
                            onClick = vm::reopen,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) { Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Edit match") }
                    }
                }
            } else if (g.paused) {
                item(key = "paused") {
                    AppCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Match paused. Your scores are saved.")
                            GradientButton("Resume match", { vm.setPaused(false) }, Modifier.fillMaxWidth())
                        }
                    }
                }
            } else {
                item(key = "entry") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Stored round numbers may have gaps after a delete; the screen shows positions.
                        RoundEntry(g, (rounds.keys.maxOrNull() ?: 0) + 1, rounds.size + 1, totals) { vm.addRound(it) }
                    }
                }
            }

            if (rounds.isNotEmpty()) item(key = "report") {
                ScorecardReport(
                    g, scores, editable = !g.completed,
                    onEdit = { number -> editing = rounds[number] },
                    onDelete = { number -> deletingRound = number }
                )
            }

            if (rounds.isNotEmpty()) item(key = "export") { ScoreExport(g, scores) }
            if (!g.completed && !g.paused) item(key = "finish") {
                GradientButton("Submit final total", { finishing = true }, Modifier.fillMaxWidth(), enabled = rounds.isNotEmpty(), shimmer = true)
            }
        }
    }
    AnimatedVisibility(celebrate, enter = fadeIn(), exit = fadeOut()) {
        CelebrationOverlay(
            headline = (if (leaders.size > 1) "Tie: " else "Winner: ") + leaders.joinToString { g.names[it] },
            lines = buildReport(g, scores).standings.map { "${it.rank}.  ${it.name}  ${Scoring.format(it.total)}" },
            onDismiss = { celebrate = false }
        )
    }
    }

    if (finishing) Confirm("Finish this match?", "After ${rounds.size} rounds, scores will be locked.", "Finish match", { finishing = false }, danger = false) {
        vm.finish()
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        celebrate = true
    }
    deletingRound?.let { number ->
        Confirm("Delete this round?", "Totals will be recalculated.", "Delete round", { deletingRound = null }) {
            vm.deleteRound(number, scores.filter { it.round == number })
        }
    }
    if (deletingMatch) Confirm("Delete this match?", "All its rounds will be removed. You can undo right after.", "Delete match", { deletingMatch = false }) {
        vm.deleteMatch(g, scores)
        onClosed()
    }
    editing?.let { old ->
        EditRound(g.names, g.rule, old, { editing = null }) { new -> editing = null; vm.updateRound(new) }
    }
}

@Composable
fun EditRound(names: List<String>, rule: Rule, old: List<Score>, close: () -> Unit, save: (List<Score>) -> Unit) {
    val fields = remember { old.map { mutableStateOf(it.bid.toString()) to mutableStateOf(it.tricks.toString()) } }
    val bids = fields.map { it.first.value.toIntOrNull() }
    val tricks = fields.map { it.second.value.toIntOrNull() }
    val error = Scoring.error(bids, tricks, rule)
    AppDialog(close) {
        Text("Edit round", style = MaterialTheme.typography.titleLarge)
        Text("Bids are locked once a round is submitted.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fields.forEachIndexed { i, (bid, trick) ->
                Text(names[i], style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Bid" to bid, "Tricks" to trick).forEach { (label, state) ->
                        OutlinedTextField(
                            state.value, { state.value = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f),
                            label = { Text(label) }, singleLine = true, enabled = label != "Bid",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            TextButton(close) { Text("Cancel") }
            GradientButton("Save round", { save(old.mapIndexed { i, s -> s.copy(bid = bids[i]!!, tricks = tricks[i]!!) }) }, enabled = error == null, height = 44.dp)
        }
    }
}
