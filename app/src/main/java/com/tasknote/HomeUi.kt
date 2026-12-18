package com.tasknote

import android.app.Application
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActiveMatch(val game: Game, val round: Int, val totals: List<Int>)

data class HomeState(
    val loaded: Boolean = false,
    val total: Int = 0, val done: Int = 0, val pending: Int = 0, val overdue: Int = 0,
    val upNext: List<Task> = emptyList(), val notes: List<Note> = emptyList(), val match: ActiveMatch? = null
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val db = Db.get(app)

    val state: StateFlow<HomeState> = combine(
        db.tasks().all(), db.notes().all(), db.dao().games(), db.dao().allScores()
    ) { tasks, notes, games, scores ->
        val now = System.currentTimeMillis()
        val live = tasks.filter { !it.archived }
        val pending = live.filter { !it.done }
        val active = games.firstOrNull { !it.completed && !it.paused }
        HomeState(
            loaded = true, total = live.size, done = live.size - pending.size, pending = pending.size,
            overdue = pending.count { it.due != null && it.due < now },
            upNext = pending.take(4), notes = notes.filter { !it.archived }.take(2),
            match = active?.let { g ->
                val rows = scores.filter { it.gameId == g.id }
                ActiveMatch(g, rows.map { it.round }.distinct().size + 1, List(4) { seat -> total(rows, seat, g.rule) })
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    /** Ticks a task straight from the dashboard. A plain task can be undone from the snackbar. */
    fun complete(task: Task) {
        val ctx = getApplication<Application>()
        val dao = db.tasks()
        viewModelScope.launch {
            toggleTask(ctx, dao, task, true)
            if (task.recurrence == "Never") Messenger.show("Task completed", "Undo") {
                AppScope.launch { toggleTask(ctx, dao, task.copy(done = true), false) }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: Int, caption: String, accent: Color, modifier: Modifier) =
    AppCard(modifier, stripe = Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.4f)))) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp)) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            AnimatedContent(
                targetState = value, label = "count",
                transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) }
            ) { Text("$it", style = MaterialTheme.typography.headlineMedium) }
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, maxLines = 1)
        }
    }

@Composable
private fun QuickTile(label: String, icon: ImageVector, color: Color, onClick: () -> Unit, modifier: Modifier) =
    AppCard(modifier, onClick = onClick) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconBadge(icon, color, 40.dp)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }

@Composable
private fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(title, Modifier.weight(1f))
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

@Composable
fun HomeScreen(
    onTab: (String) -> Unit,
    onOpenTask: (Long) -> Unit, onOpenNote: (Long) -> Unit, onOpenMatch: (Long) -> Unit,
    onNewTask: () -> Unit, onNewNote: () -> Unit, onNewMatch: () -> Unit,
    vm: HomeViewModel = viewModel()
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val brand = LocalBrand.current
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val list = rememberLazyListState()
    OnReselect(Routes.HOME) { list.animateScrollToItem(0) }

    val now = remember { System.currentTimeMillis() }
    val hour = remember { Calendar.getInstance()[Calendar.HOUR_OF_DAY] }
    val greeting = if (hour < 12) "Good morning" else if (hour < 18) "Good afternoon" else "Good evening"
    val fraction = if (s.total == 0) 0f else s.done.toFloat() / s.total

    TabScreen(
        title = greeting, subtitle = DateFormat.getDateInstance(DateFormat.FULL).format(Date(now)),
        actions = { Image(painterResource(R.drawable.orb), "TaskNote", Modifier.padding(end = 12.dp).size(46.dp)) }
    ) {
        LazyColumn(
            Modifier.weight(1f), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navClearance()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (s.loaded) {
                item(key = "hero") {
                    val shape = MaterialTheme.shapes.large
                    Row(
                        Modifier.fillMaxWidth()
                            .shadow(12.dp, shape, ambientColor = brand.start.copy(alpha = 0.5f), spotColor = brand.start.copy(alpha = 0.5f))
                            .clip(shape).background(brand.brush)
                            .drawBehind {
                                drawCircle(Color.White.copy(alpha = 0.12f), radius = size.height * 0.85f, center = Offset(size.width * 0.98f, -size.height * 0.15f))
                                drawCircle(Color.White.copy(alpha = 0.07f), radius = size.height * 0.5f, center = Offset(size.width * 0.3f, size.height * 1.2f))
                            }
                            .clickable { onTab(Routes.TASKS) }.padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("TODAY'S PROGRESS", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                            Text(
                                if (s.total == 0) "Add your first task" else "${s.done} of ${s.total} tasks done",
                                style = MaterialTheme.typography.titleLarge, color = Color.White
                            )
                            Text(
                                "${s.pending} pending  ·  ${s.overdue} overdue",
                                Modifier.padding(top = 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium, color = Color.White
                            )
                        }
                        ProgressRing(fraction, 88.dp, Color.White.copy(alpha = 0.25f), SolidColor(Color.White), strokeWidth = 9.dp) {
                            Text("${(fraction * 100).roundToInt()}%", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        }
                    }
                }
                item(key = "stats") {
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile("Pending", s.pending, "open tasks", c.primary, Modifier.weight(1f).fillMaxHeight())
                        StatTile("Overdue", s.overdue, "need attention", Danger, Modifier.weight(1f).fillMaxHeight())
                        StatTile("Done", s.done, "completed", Color(0xFF5E8C6A), Modifier.weight(1f).fillMaxHeight())
                    }
                }
                item(key = "quick") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickTile("New task", Icons.Filled.Check, brand.start, onNewTask, Modifier.weight(1f))
                        QuickTile("New note", Icons.Filled.Edit, brand.mid, onNewNote, Modifier.weight(1f))
                        QuickTile("New match", Icons.Filled.Favorite, brand.end, onNewMatch, Modifier.weight(1f))
                    }
                }

                s.match?.let { m ->
                    item(key = "match") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader("Active match")
                            AppCard(onClick = { onOpenMatch(m.game.id) }, modifier = Modifier.fillMaxWidth(), stripe = Brush.verticalGradient(listOf(c.primary, c.primary.copy(alpha = 0.4f)))) {
                                Column(Modifier.padding(start = 20.dp, top = 14.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Round ${m.round}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        StatusPill("Live", c.primary)
                                    }
                                    val top = m.totals.max()
                                    m.game.names.forEachIndexed { i, name ->
                                        val lead = m.totals[i] == top && top != 0
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                Scoring.format(m.totals[i]), fontWeight = FontWeight.SemiBold,
                                                color = if (lead) c.primary else c.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "upnext-header") { SectionHeader("Up next", if (s.pending > 4) "See all" else null) { onTab(Routes.TASKS) } }
                if (s.upNext.isEmpty()) item(key = "upnext-empty") {
                    EmptyState(Icons.Filled.Check, if (s.total == 0) "Nothing here yet" else "All caught up", if (s.total == 0) "Create a task to see it here." else "Nothing pending. Enjoy your day.")
                }
                items(s.upNext, key = { "task-${it.id}" }) { t ->
                    val due = t.due
                    val overdue = due != null && due < now
                    val today = due != null && day(due) == day(now)
                    AppCard(onClick = { onOpenTask(t.id) }, modifier = Modifier.fillMaxWidth().animateItem()) {
                        Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            RoundCheck(false, {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.complete(t)
                            }, priorityColor(t.priority))
                            Column(Modifier.weight(1f).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (due != null) MetaChip(dueLabel(due, now), if (overdue) Danger else if (today) Amber else c.outline, Icons.Filled.DateRange)
                                    else MetaChip("No due date", c.outline)
                                    MetaChip(t.category, c.outline)
                                }
                            }
                        }
                    }
                }

                if (s.notes.isNotEmpty()) {
                    item(key = "notes-header") { SectionHeader("Recent notes", "All notes") { onTab(Routes.NOTES) } }
                    items(s.notes, key = { "note-${it.id}" }) { n ->
                        AppCard(onClick = { onOpenNote(n.id) }, modifier = Modifier.fillMaxWidth().animateItem()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(n.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (n.body.isNotBlank()) Text(n.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = c.outline)
                                Text(day(n.modified), style = MaterialTheme.typography.labelSmall, color = c.outline)
                            }
                        }
                    }
                }
            }
        }
    }
}
