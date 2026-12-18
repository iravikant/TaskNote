@file:OptIn(ExperimentalMaterial3Api::class)

package com.tasknote

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val DAY = 86_400_000L
internal val Priorities = listOf("Low", "Medium", "High", "Urgent")
private val DefaultCategories = listOf("Personal", "Work", "Shopping", "Important", "Health", "Other")
val TaskFilters = listOf("All", "Today", "Week", "Month", "Calendar", "Overdue", "Completed", "Archived")

private fun stamp(time: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

internal fun priorityColor(p: Int) = when (p) {
    0 -> Color(0xFF7E9A8A); 1 -> Color(0xFF5B7FA6); 2 -> Color(0xFFD9791A); else -> Color(0xFFD64545)
}

private fun monthOf(offset: Int) = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, offset) }

private fun inCalendar(due: Long, offset: Int, day: Int?): Boolean {
    val m = monthOf(offset)
    val c = Calendar.getInstance().apply { timeInMillis = due }
    return c[Calendar.YEAR] == m[Calendar.YEAR] && c[Calendar.MONTH] == m[Calendar.MONTH] && (day == null || c[Calendar.DAY_OF_MONTH] == day)
}

private fun dayAt(daysAhead: Int, hour: Int = 9): Long = Calendar.getInstance().apply {
    add(Calendar.DATE, daysAhead); set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

// ---------------------------------------------------------------------------------------------
// List
// ---------------------------------------------------------------------------------------------

data class TasksUi(
    val loaded: Boolean = false,
    val all: List<Task> = emptyList(), val shown: List<Task> = emptyList(),
    val pending: Int = 0, val overdue: Int = 0, val done: Int = 0,
    val filter: String = "All", val monthOffset: Int = 0, val pickedDay: Int? = null, val now: Long = 0L,
    val sort: String = "Smart", val selected: Set<Long> = emptySet()
)

val TaskSorts = listOf("Smart", "Due date", "Priority", "Title", "Newest")

private data class TaskParams(val query: String, val filter: String, val month: Int, val day: Int?, val sort: String)

private fun sortTasks(tasks: List<Task>, sort: String): List<Task> = when (sort) {
    "Due date" -> tasks.sortedBy { it.due ?: Long.MAX_VALUE }
    "Priority" -> tasks.sortedByDescending { it.priority }
    "Title" -> tasks.sortedBy { it.title.lowercase() }
    "Newest" -> tasks.sortedByDescending { it.id }
    else -> tasks
}.sortedByDescending { it.pinned }

class TasksViewModel(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val ctx: Application get() = getApplication()
    private val dao = Db.get(app).tasks()
    private val query = MutableStateFlow("")
    private val filter = handle.getStateFlow("filter", "All")
    private val month = handle.getStateFlow("month", 0)
    private val pickedDay = handle.getStateFlow<Int?>("day", null)
    private val sort = handle.getStateFlow("sort", "Smart")
    private val selected = MutableStateFlow<Set<Long>>(emptySet())

    private val params = combine(query, filter, month, pickedDay, sort) { q, f, m, d, so -> TaskParams(q, f, m, d, so) }

    val ui: StateFlow<TasksUi> = combine(dao.all(), params, selected) { tasks, p, picked ->
        val now = System.currentTimeMillis()
        val today = day(now)
        val shown = sortTasks(tasks.filter {
            it.archived == (p.filter == "Archived") &&
                (it.title.contains(p.query, true) || it.category.contains(p.query, true) || it.tags.contains(p.query, true)) &&
                when (p.filter) {
                    "Today" -> it.due != null && day(it.due) == today
                    "Week" -> !it.done && it.due != null && it.due <= now + 7 * DAY
                    "Month" -> !it.done && it.due != null && it.due <= now + 30 * DAY
                    "Calendar" -> it.due != null && inCalendar(it.due, p.month, p.day)
                    "Overdue" -> !it.done && it.due != null && it.due < now
                    "Completed" -> it.done
                    else -> true
                }
        }, p.sort)
        val ids = tasks.map { it.id }.toSet()
        TasksUi(
            loaded = true, all = tasks, shown = shown,
            pending = tasks.count { !it.done && !it.archived },
            overdue = tasks.count { !it.done && !it.archived && it.due != null && it.due < now },
            done = tasks.count { it.done && !it.archived },
            filter = p.filter, monthOffset = p.month, pickedDay = p.day, now = now, sort = p.sort,
            selected = picked.filter { it in ids }.toSet()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUi())

    fun setQuery(text: String) { query.value = text }
    fun setFilter(name: String) { handle["filter"] = name }
    fun setSort(name: String) { handle["sort"] = name }
    fun moveMonth(offset: Int) { handle["month"] = offset; handle["day"] = null as Int? }
    fun pickDay(d: Int) { handle["day"] = if (pickedDay.value == d) null else d }

    // ---- selection
    fun toggleSelect(id: Long) { selected.update { if (id in it) it - id else it + id } }
    fun selectAll() { selected.value = ui.value.shown.map { it.id }.toSet() }
    fun clearSelection() { selected.value = emptySet() }
    private fun chosen(): List<Task> { val ids = selected.value; return ui.value.all.filter { it.id in ids } }

    // ---- single task
    fun toggle(task: Task, checked: Boolean) {
        viewModelScope.launch {
            toggleTask(ctx, dao, task, checked)
            if (checked && task.recurrence == "Never") Messenger.show("Task completed", "Undo") {
                AppScope.launch { toggleTask(ctx, dao, task.copy(done = true), false) }
            }
        }
    }

    fun delete(task: Task) = removeTasks(listOf(task), "Task deleted")

    fun togglePin(task: Task) { AppScope.launch { dao.save(task.copy(pinned = !task.pinned)) } }

    fun toggleArchive(task: Task) {
        val changed = task.copy(archived = !task.archived)
        AppScope.launch { dao.save(changed) }
        Messenger.show(if (changed.archived) "Task archived" else "Task restored", "Undo") { AppScope.launch { dao.save(task) } }
    }

    fun duplicate(task: Task) {
        val copy = task.copy(
            id = 0, title = task.title + " (copy)", done = false, pinned = false,
            subtasks = Checklist.compose("", Checklist.parse(task.subtasks).second.map { it.copy(done = false) })
        )
        viewModelScope.launch {
            val id = dao.save(copy)
            schedule(ctx, copy.copy(id = id))
            Messenger.show("Task duplicated")
        }
    }

    /** Adds a task from one line of text. "Call mom tomorrow #family !!" sets date, tag and priority. */
    fun quickAdd(text: String) {
        if (text.isBlank()) return
        val q = parseQuickTask(text)
        val task = Task(title = q.title, priority = q.priority ?: 1, due = q.due, tags = q.tags.joinToString(","))
        viewModelScope.launch {
            val id = dao.save(task)
            schedule(ctx, task.copy(id = id))
            Messenger.show("Task added", "Undo") { AppScope.launch { dao.delete(task.copy(id = id)); schedule(ctx, task.copy(id = id, done = true)) } }
        }
    }

    // ---- bulk
    fun bulkComplete() {
        val list = chosen().filter { !it.done }
        clearSelection()
        if (list.isEmpty()) return
        viewModelScope.launch { list.forEach { toggleTask(ctx, dao, it, true) } }
        Messenger.show("${list.size} completed", "Undo") {
            AppScope.launch { list.filter { it.recurrence == "Never" }.forEach { toggleTask(ctx, dao, it.copy(done = true), false) } }
        }
    }

    fun bulkPin(pin: Boolean) {
        val list = chosen()
        clearSelection()
        AppScope.launch { dao.saveAll(list.map { it.copy(pinned = pin) }) }
        Messenger.show(if (pin) "${list.size} pinned" else "${list.size} unpinned", "Undo") { AppScope.launch { dao.saveAll(list) } }
    }

    fun bulkArchive(archive: Boolean) {
        val list = chosen()
        clearSelection()
        AppScope.launch { dao.saveAll(list.map { it.copy(archived = archive) }) }
        Messenger.show(if (archive) "${list.size} archived" else "${list.size} restored", "Undo") { AppScope.launch { dao.saveAll(list) } }
    }

    fun bulkDelete() {
        val list = chosen()
        clearSelection()
        removeTasks(list, if (list.size == 1) "Task deleted" else "${list.size} tasks deleted")
    }

    fun clearCompleted() = removeTasks(ui.value.all.filter { it.done && !it.archived }, "Completed tasks cleared")

    private fun removeTasks(list: List<Task>, message: String) {
        if (list.isEmpty()) return
        AppScope.launch { dao.deleteAll(list); list.forEach { schedule(ctx, it.copy(done = true)) } }
        Messenger.show(message, "Undo") { AppScope.launch { dao.saveAll(list); list.forEach { schedule(ctx, it) } } }
    }
}

@Composable
private fun MonthGrid(tasks: List<Task>, offset: Int, move: (Int) -> Unit, selected: Int?, pick: (Int) -> Unit) {
    val m = monthOf(offset)
    val busy = tasks.filter { !it.archived && it.due != null && inCalendar(it.due, offset, null) }
        .map { Calendar.getInstance().apply { timeInMillis = it.due!! }[Calendar.DAY_OF_MONTH] }.toSet()
    val cells = List(m[Calendar.DAY_OF_WEEK] - 1) { 0 } + (1..m.getActualMaximum(Calendar.DAY_OF_MONTH)).toList()
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { move(offset - 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                Text(
                    java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault()).format(m.time),
                    Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClick = { move(offset + 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
            }
            Row { "SMTWTFS".forEach { Text("$it", Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.outline) } }
            (cells + List((7 - cells.size % 7) % 7) { 0 }).chunked(7).forEach { week ->
                Row {
                    week.forEach { d ->
                        val on = d != 0 && d == selected
                        Column(
                            Modifier.weight(1f).padding(2.dp).clip(CircleShape)
                                .then(if (on) Modifier.background(LocalBrand.current.brush) else Modifier)
                                .clickable(enabled = d != 0) { pick(d) }.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(if (d == 0) "" else "$d", color = if (on) Color.White else MaterialTheme.colorScheme.onSurface)
                            Text(if (d in busy) "•" else " ", color = if (on) Color.White else MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }
}

/** Ticks or un-ticks a task. Completing a repeating task also schedules its next occurrence. */
suspend fun toggleTask(ctx: Context, dao: TaskDao, task: Task, checked: Boolean) {
    if (checked && task.recurrence != "Never" && task.due != null) {
        val next = task.copy(id = 0, due = nextDue(task.due, task.recurrence, System.currentTimeMillis()))
        val id = dao.finish(task.copy(done = true, recurrence = "Never"), next)
        schedule(ctx, task.copy(done = true))
        schedule(ctx, next.copy(id = id))
        Messenger.show("Done. Next ${task.recurrence.lowercase()} one is scheduled")
    } else {
        val changed = task.copy(done = checked)
        dao.save(changed)
        schedule(ctx, changed)
    }
}

/** "Today, 3:30 PM", "Tomorrow, 9:00 AM", or "20 Dec, 9:00 AM". */
fun dueLabel(due: Long, now: Long): String {
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(due))
    return when (day(due)) {
        day(now) -> "Today, $time"
        day(now + DAY) -> "Tomorrow, $time"
        else -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(Date(due)) + ", " + time
    }
}

internal val Amber = Color(0xFFB8690F)
internal val Danger = Color(0xFFC0392B)
private val GroupOrder = listOf("Overdue", "Today", "Upcoming", "No due date", "Completed")

private fun groupOf(t: Task, now: Long): String {
    val due = t.due
    return when {
        t.done -> "Completed"
        due == null -> "No due date"
        day(due) == day(now) -> "Today"
        due < now -> "Overdue"
        else -> "Upcoming"
    }
}

/** Splits tasks into dated sections. With [grouped] false everything stays in one unnamed section. */
private fun groupTasks(tasks: List<Task>, now: Long, grouped: Boolean): List<Pair<String, List<Task>>> =
    if (!grouped) listOf("" to tasks)
    else tasks.groupBy { groupOf(it, now) }.toList().sortedBy { GroupOrder.indexOf(it.first) }

@Composable
private fun TaskCard(
    task: Task, now: Long, selecting: Boolean, selected: Boolean,
    onToggle: (Boolean) -> Unit, onOpen: () -> Unit, onSelect: () -> Unit,
    onPin: () -> Unit, onArchive: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit
) {
    val c = MaterialTheme.colorScheme
    val due = task.due
    val overdue = !task.done && due != null && due < now
    val dueToday = !task.done && due != null && day(due) == day(now)
    val ring = priorityColor(task.priority)
    val (subDone, subTotal) = remember(task.subtasks) { Checklist.progress(task.subtasks) }
    var menu by remember { mutableStateOf(false) }
    val details = buildList {
        add(task.category)
        if (task.tags.isNotBlank()) add(task.tags.split(",").joinToString(" ") { "#$it" })
        if (task.recurrence != "Never") add("Repeats ${task.recurrence.lowercase()}")
    }.joinToString("  ·  ")

    AppCard(
        onClick = if (selecting) onSelect else onOpen,
        onLongClick = if (selecting) null else onSelect,
        modifier = Modifier.fillMaxWidth().alpha(if (task.done && !selecting) 0.7f else 1f),
        tint = if (selected) c.primary.copy(alpha = 0.12f).compositeOver(c.surface) else null
    ) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.Top) {
            if (selecting) RoundCheck(selected, { onSelect() }, c.primary, Modifier.padding(top = 4.dp))
            else RoundCheck(task.done, onToggle, ring, Modifier.padding(top = 4.dp))
            Column(Modifier.weight(1f).padding(top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    task.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                    color = if (task.done) c.outline else c.onSurface
                )
                if (task.notes.isNotBlank()) {
                    Text(task.notes, style = MaterialTheme.typography.bodySmall, color = c.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (due != null || task.priority >= 2 || subTotal > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (due != null) MetaChip(dueLabel(due, now), if (overdue) Danger else if (dueToday) Amber else c.outline, Icons.Filled.DateRange)
                        if (task.priority >= 2) MetaChip(Priorities.getOrElse(task.priority) { "High" }, ring)
                        if (subTotal > 0) MetaChip("$subDone/$subTotal", if (subDone == subTotal) Color(0xFF5E8C6A) else c.outline, Icons.Filled.Check)
                    }
                }
                Text(details, style = MaterialTheme.typography.bodySmall, color = c.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (task.pinned) Icon(Icons.Filled.Star, "Pinned", Modifier.padding(top = 14.dp).size(18.dp), tint = Amber)
            if (!selecting) Box {
                IconButton(onClick = { menu = true }, Modifier.size(40.dp)) { Icon(Icons.Filled.MoreVert, "More options", tint = c.outline) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text(if (task.pinned) "Unpin" else "Pin to top") }, onClick = { menu = false; onPin() })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text(if (task.archived) "Restore" else "Archive") }, onClick = { menu = false; onArchive() })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Delete", color = Danger) }, onClick = { menu = false; onDelete() })
                }
            } else Spacer(Modifier.width(10.dp))
        }
    }
}

/** Progress ring plus what needs attention today. */
@Composable
private fun TaskSummary(ui: TasksUi) {
    val c = MaterialTheme.colorScheme
    val brand = LocalBrand.current
    val total = ui.pending + ui.done
    val progress = if (total == 0) 0f else ui.done.toFloat() / total
    val dueToday = ui.all.count { t -> !t.done && !t.archived && t.due != null && day(t.due) == day(ui.now) }
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ProgressRing(progress, 68.dp, c.outlineVariant, brand.brush, strokeWidth = 8.dp) {
                Text("${(progress * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (total == 0) "No tasks yet" else "${ui.done} of $total completed", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetaChip("$dueToday due today", c.primary)
                    MetaChip("${ui.overdue} overdue", if (ui.overdue > 0) Danger else c.outline)
                }
            }
        }
    }
}

@Composable
internal fun GroupHeader(title: String, count: Int, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val color = when (title) { "Overdue" -> Danger; "Today", "Pinned" -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.outline }
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = color)
        Text("$count", Modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = color)
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        trailing()
    }
}

/** One-line quick add. Understands "tomorrow", "#tag" and "!!" in the text. */
@Composable
private fun QuickAddBar(onAdd: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    var text by rememberSaveable { mutableStateOf("") }
    val submit = { if (text.isNotBlank()) { onAdd(text); text = "" } }
    OutlinedTextField(
        text, { text = it }, Modifier.fillMaxWidth(),
        placeholder = { Text("Add a task, e.g. Pay rent tomorrow !!", maxLines = 1) }, singleLine = true, shape = CircleShape,
        trailingIcon = {
            IconButton(onClick = submit, enabled = text.isNotBlank()) {
                Icon(Icons.Filled.Add, "Add task", tint = if (text.isNotBlank()) c.primary else c.outline)
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
            focusedBorderColor = c.primary, unfocusedBorderColor = c.outlineVariant
        )
    )
}

@Composable
fun TasksScreen(onAdd: () -> Unit, onOpen: (Long) -> Unit, vm: TasksViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val list = rememberLazyListState()
    // The text lives here so typing is instant; the ViewModel just filters by it.
    var query by rememberSaveable { mutableStateOf("") }
    var headerMenu by remember { mutableStateOf(false) }
    var selectMenu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(query) { vm.setQuery(query) }
    OnReselect(Routes.TASKS) { list.animateScrollToItem(0) }

    val selecting = ui.selected.isNotEmpty()
    BackHandler(enabled = selecting) { vm.clearSelection() }
    val expanded by remember { derivedStateOf { list.firstVisibleItemIndex == 0 } }
    val grouped = ui.sort == "Smart" && (ui.filter == "All" || ui.filter == "Week" || ui.filter == "Month")
    val groups = remember(ui.shown, ui.now, grouped) { groupTasks(ui.shown, ui.now, grouped) }
    val chosen = ui.all.filter { it.id in ui.selected }
    val allPinned = chosen.isNotEmpty() && chosen.all { it.pinned }
    val allArchived = chosen.isNotEmpty() && chosen.all { it.archived }

    TabScreen(
        title = if (selecting) "${ui.selected.size} selected" else "Tasks",
        subtitle = if (selecting || !ui.loaded) null else "${ui.pending} pending · ${ui.overdue} overdue · ${ui.done} done",
        actions = {
            if (selecting) {
                IconButton(onClick = vm::clearSelection) { Icon(Icons.Filled.Close, "Cancel selection") }
                IconButton(onClick = vm::bulkComplete) { Icon(Icons.Filled.Check, "Complete selected") }
                IconButton(onClick = vm::bulkDelete) { Icon(Icons.Filled.Delete, "Delete selected") }
                Box {
                    IconButton(onClick = { selectMenu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(selectMenu, { selectMenu = false }) {
                        DropdownMenuItem(text = { Text("Select all") }, onClick = { selectMenu = false; vm.selectAll() })
                        DropdownMenuItem(text = { Text(if (allPinned) "Unpin" else "Pin to top") }, onClick = { selectMenu = false; vm.bulkPin(!allPinned) })
                        DropdownMenuItem(text = { Text(if (allArchived) "Restore" else "Archive") }, onClick = { selectMenu = false; vm.bulkArchive(!allArchived) })
                    }
                }
            } else Box {
                IconButton(onClick = { headerMenu = true }) { Icon(Icons.Filled.MoreVert, "Sort and more") }
                DropdownMenu(headerMenu, { headerMenu = false }) {
                    Text("Sort by", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                    TaskSorts.forEach { name -> ChoiceMenuItem(name, ui.sort == name) { headerMenu = false; vm.setSort(name) } }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Select all") }, onClick = { headerMenu = false; vm.selectAll() })
                    if (ui.done > 0) DropdownMenuItem(text = { Text("Clear completed") }, onClick = { headerMenu = false; confirmClear = true })
                }
            }
        },
        fab = { if (!selecting) AddFab("Add task", Icons.Filled.Add, expanded, onAdd) }
    ) {
        LazyColumn(
            Modifier.weight(1f), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navClearance() + 72.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (ui.loaded && ui.all.isNotEmpty() && !selecting) item(key = "summary") { TaskSummary(ui) }
            if (!selecting && ui.filter != "Archived" && ui.filter != "Completed") item(key = "quickadd") { QuickAddBar(vm::quickAdd) }
            item(key = "search") { SearchField(query, { query = it }, "Search tasks") }
            item(key = "filters") { Choices(TaskFilters, ui.filter, vm::setFilter) }
            if (ui.filter == "Calendar") item(key = "calendar") {
                MonthGrid(ui.all, ui.monthOffset, vm::moveMonth, ui.pickedDay, vm::pickDay)
            }
            if (ui.loaded && ui.shown.isEmpty()) item(key = "empty") {
                EmptyState(
                    Icons.Filled.Check,
                    if (query.isNotBlank()) "No matches" else "No tasks here",
                    if (query.isNotBlank()) "Try a different search." else "Type above or tap Add task to get started."
                )
            }
            groups.forEach { (title, tasks) ->
                if (title.isNotEmpty()) item(key = "group-$title") {
                    GroupHeader(title, tasks.size, Modifier.animateItem()) {
                        if (title == "Completed" && !selecting) TextButton(onClick = { confirmClear = true }) { Text("Clear") }
                    }
                }
                items(tasks, key = { it.id }) { task ->
                    SwipeToDelete(onDelete = { vm.delete(task) }, modifier = Modifier.animateItem(), enabled = !selecting) {
                        TaskCard(
                            task, ui.now, selecting, task.id in ui.selected,
                            onToggle = { checked ->
                                if (checked) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.toggle(task, checked)
                            },
                            onOpen = { onOpen(task.id) },
                            onSelect = {
                                if (!selecting) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.toggleSelect(task.id)
                            },
                            onPin = { vm.togglePin(task) }, onArchive = { vm.toggleArchive(task) },
                            onDuplicate = { vm.duplicate(task) }, onDelete = { vm.delete(task) }
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) Confirm(
        "Clear completed tasks?", "${ui.done} completed tasks will be deleted. You can undo right after.", "Clear",
        { confirmClear = false }
    ) { vm.clearCompleted() }
}

// ---------------------------------------------------------------------------------------------
// Editor
// ---------------------------------------------------------------------------------------------

class TaskEditorViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    private val dao = Db.get(app).tasks()
    private val id: Long = handle.get<Long>("id") ?: 0L
    val isNew = id == 0L

    /** Snapshot state, not a Flow: text fields need the new value in the same frame. */
    var draft by mutableStateOf(Task()); private set
    private var original by mutableStateOf(Task())
    /** The subtasks as typed, kept apart from the stored text so trailing spaces survive while typing. */
    var subtasks by mutableStateOf(emptyList<CheckItem>()); private set
    var loaded by mutableStateOf(isNew); private set
    var missing by mutableStateOf(false); private set
    val dirty: Boolean get() = loaded && draft != original

    private val history = UndoHistory<Task>()
    private var historyTick by mutableStateOf(0)
    val canUndo: Boolean get() = historyTick >= 0 && history.canUndo
    val canRedo: Boolean get() = historyTick >= 0 && history.canRedo

    val categories: StateFlow<List<String>> = dao.all()
        .map { all -> (DefaultCategories + all.map { it.category }).distinct() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DefaultCategories)

    private val closed = Channel<Unit>(Channel.CONFLATED)
    val closes: Flow<Unit> = closed.receiveAsFlow()
    private var busy = false

    init {
        if (!isNew) viewModelScope.launch {
            val found = dao.get(id)
            if (found == null) missing = true else {
                draft = found; original = found
                subtasks = Checklist.parse(found.subtasks).second
            }
            loaded = true
        }
    }

    /** Changes the draft. Pass a [key] for text fields so a burst of typing is a single undo step. */
    fun edit(key: String? = null, change: (Task) -> Task) {
        history.record(draft, key)
        draft = change(draft)
        historyTick++
    }

    fun setSubtasks(items: List<CheckItem>, key: String? = null) {
        history.record(draft, key)
        subtasks = items
        draft = draft.copy(subtasks = Checklist.compose("", items))
        historyTick++
    }

    private fun restore(task: Task) {
        draft = task
        subtasks = Checklist.parse(task.subtasks).second
        historyTick++
    }

    fun undo() { history.undo(draft)?.let { restore(it) } }
    fun redo() { history.redo(draft)?.let { restore(it) } }

    private fun cleaned(): Task = draft.copy(
        title = draft.title.trim(), category = draft.category.trim().ifBlank { "Other" },
        tags = draft.tags.split(",").map { it.trim().trimStart('#') }.filter { it.isNotEmpty() }.distinct().joinToString(","),
        subtasks = Checklist.compose("", subtasks.filter { it.text.isNotBlank() })
    )

    fun save() {
        if (busy || draft.title.isBlank()) return
        busy = true
        val ctx = getApplication<Application>()
        val t = cleaned()
        viewModelScope.launch {
            val newId = dao.save(t)
            schedule(ctx, if (t.id == 0L) t.copy(id = newId) else t)
            Messenger.show(if (isNew) "Task added" else "Task updated")
            closed.send(Unit)
        }
    }

    fun duplicate() {
        if (busy || isNew || draft.title.isBlank()) return
        busy = true
        val ctx = getApplication<Application>()
        val t = cleaned()
        val copy = t.copy(id = 0, title = t.title + " (copy)", done = false, pinned = false,
            subtasks = Checklist.compose("", Checklist.parse(t.subtasks).second.map { it.copy(done = false) }))
        viewModelScope.launch {
            val newId = dao.save(copy)
            schedule(ctx, copy.copy(id = newId))
            Messenger.show("Task duplicated")
            closed.send(Unit)
        }
    }

    fun delete() {
        if (busy || isNew) return
        busy = true
        val ctx = getApplication<Application>()
        val task = original
        viewModelScope.launch {
            dao.delete(task)
            schedule(ctx, task.copy(done = true))
            Messenger.show("Task deleted", "Undo") { AppScope.launch { dao.save(task); schedule(ctx, task) } }
            closed.send(Unit)
        }
    }
}

@Composable
private fun DueDialog(start: Long?, onDismiss: () -> Unit, onPicked: (Long) -> Unit) {
    val local = remember { Calendar.getInstance().apply { if (start != null) timeInMillis = start } }
    // The date picker works in UTC midnight; the final time is rebuilt in local time.
    val utc = remember {
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(local[Calendar.YEAR], local[Calendar.MONTH], local[Calendar.DATE]) }
    }
    val dateState = rememberDatePickerState(initialSelectedDateMillis = utc.timeInMillis)
    val timeState = rememberTimePickerState(local[Calendar.HOUR_OF_DAY], local[Calendar.MINUTE], false)
    var step by remember { mutableIntStateOf(0) }

    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = { step = 1 }, enabled = dateState.selectedDateMillis != null) { Text("Next") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        ) { DatePicker(dateState) }
    } else {
        AppDialog(onDismiss) {
            Text("Select time", style = MaterialTheme.typography.titleLarge)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(timeState) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { step = 0 }) { Text("Back") }
                GradientButton("Set", {
                    val picked = dateState.selectedDateMillis
                    if (picked != null) {
                        val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = picked }
                        val out = Calendar.getInstance().apply {
                            clear(); set(u[Calendar.YEAR], u[Calendar.MONTH], u[Calendar.DATE], timeState.hour, timeState.minute, 0)
                        }
                        onPicked(out.timeInMillis)
                    }
                }, height = 44.dp)
            }
        }
    }
}

@Composable
private fun FormSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        content()
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
fun TaskEditorScreen(onClose: () -> Unit, vm: TaskEditorViewModel = viewModel()) {
    val context = LocalContext.current
    val categories by vm.categories.collectAsStateWithLifecycle()
    val d = vm.draft
    var discard by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val permission = rememberLauncherForActivityResult(RequestPermission()) {}

    LaunchedEffect(Unit) { vm.closes.collect { onClose() } }
    LaunchedEffect(vm.missing) { if (vm.missing) onClose() }
    LaunchedEffect(vm.loaded) { if (vm.loaded && vm.isNew) runCatching { focus.requestFocus() } }

    // With edits pending, Back (button or gesture) asks first; otherwise it just leaves.
    val attemptClose = { if (vm.dirty) discard = true else onClose() }
    BackHandler(enabled = vm.dirty) { discard = true }

    val canSave = d.title.isNotBlank() && (vm.isNew || vm.dirty)
    fun save() {
        val needsPermission = d.due != null && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        vm.save()
    }

    DetailScreen(
        title = if (vm.isNew) "New task" else "Edit task", onBack = attemptClose,
        actions = {
            UndoRedo(vm.canUndo, vm.canRedo, vm::undo, vm::redo)
            if (!vm.isNew) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Duplicate task") }, onClick = { menu = false; vm.duplicate() })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Delete task", color = Danger) }, onClick = { menu = false; deleting = true })
                }
            }
        },
        bottomBar = { BottomAction(if (vm.isNew) "Add task" else "Save changes", canSave) { save() } }
    ) { padding ->
        if (!vm.loaded) return@DetailScreen
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    d.title, { text -> vm.edit("title") { t -> t.copy(title = text) } }, Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text("Title") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
                OutlinedTextField(
                    d.notes, { text -> vm.edit("notes") { t -> t.copy(notes = text) } }, Modifier.fillMaxWidth(),
                    label = { Text("Description") }, minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
            }

            FormSection("Subtasks") {
                AppCard(Modifier.fillMaxWidth()) {
                    ChecklistEditor(vm.subtasks, { items, key -> vm.setSubtasks(items, key) }, Modifier.padding(vertical = 4.dp), "Add subtask")
                }
            }

            FormSection("Due date and reminder") {
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.DateRange, null, tint = MaterialTheme.colorScheme.primary)
                            Text(d.due?.let(::stamp) ?: "No due date", Modifier.weight(1f).padding(start = 12.dp))
                            if (d.due != null) IconButton(onClick = { vm.edit { t -> t.copy(due = null, recurrence = "Never") } }) {
                                Icon(Icons.Filled.Close, "Remove due date")
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppChip("In 1 hour", false, { vm.edit { t -> t.copy(due = System.currentTimeMillis() + 3_600_000L) } })
                            AppChip("Tomorrow", false, { vm.edit { t -> t.copy(due = dayAt(1)) } })
                            AppChip("Next week", false, { vm.edit { t -> t.copy(due = dayAt(7)) } })
                            AppChip("Pick date and time", false, { picking = true })
                        }
                        if (d.due != null) {
                            Text("Repeat", style = MaterialTheme.typography.labelLarge)
                            Choices(listOf("Never", "Daily", "Weekly", "Monthly"), d.recurrence) { r -> vm.edit { t -> t.copy(recurrence = r) } }
                        }
                    }
                }
            }

            FormSection("Priority") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Priorities.forEachIndexed { i, name ->
                        AppChip(
                            name, d.priority == i, { vm.edit { t -> t.copy(priority = i) } },
                            leading = { Box(Modifier.size(8.dp).clip(CircleShape).background(priorityColor(i))) }
                        )
                    }
                }
            }

            FormSection("Category") {
                Choices(categories, d.category) { c -> vm.edit { t -> t.copy(category = c) } }
                OutlinedTextField(
                    d.category, { text -> vm.edit("category") { t -> t.copy(category = text.take(20)) } }, Modifier.fillMaxWidth(),
                    label = { Text("Or type a new one") }, singleLine = true
                )
            }

            FormSection("Tags") {
                OutlinedTextField(
                    d.tags, { text -> vm.edit("tags") { t -> t.copy(tags = text.take(60)) } }, Modifier.fillMaxWidth(),
                    label = { Text("Separated by commas") }, singleLine = true
                )
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SwitchRow("Pin to top", d.pinned) { on -> vm.edit { t -> t.copy(pinned = on) } }
                    SwitchRow("Archived", d.archived) { on -> vm.edit { t -> t.copy(archived = on) } }
                }
            }
        }
    }

    if (picking) DueDialog(d.due, { picking = false }) { picked -> vm.edit { t -> t.copy(due = picked) }; picking = false }
    if (discard) Confirm("Discard changes?", "Your edits to this task will be lost.", "Discard", { discard = false }) { onClose() }
    if (deleting) Confirm("Delete this task?", d.title, "Delete task", { deleting = false }) { vm.delete() }
}
