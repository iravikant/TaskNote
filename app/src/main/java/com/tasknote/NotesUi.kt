@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.tasknote

import android.app.Application
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val NoteColorNames = listOf("Default", "Sand", "Sage", "Mist")
private val NoteViews = listOf("Notes", "Favorites", "Archived")
val NoteSorts = listOf("Modified", "Created", "Title")

/** Container and text colour for a note colour, tuned for the light and dark theme. Null means the normal card. */
@Composable
internal fun noteColors(index: Int): Pair<Color, Color>? {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ink = if (dark) Color(0xFFF2E8DF) else Color(0xFF2B1F18)
    return when (index) {
        1 -> (if (dark) Color(0xFF4A3626) else Color(0xFFF3E4D3)) to ink
        2 -> (if (dark) Color(0xFF2E4234) else Color(0xFFDDE9DC)) to ink
        3 -> (if (dark) Color(0xFF3A3944) else Color(0xFFE4E3EA)) to ink
        else -> null
    }
}

// ---------------------------------------------------------------------------------------------
// List
// ---------------------------------------------------------------------------------------------

data class NotesUi(
    val loaded: Boolean = false, val all: List<Note> = emptyList(), val notes: List<Note> = emptyList(),
    val view: String = "Notes", val grid: Boolean = false, val sort: String = "Modified", val selected: Set<Long> = emptySet()
)

private data class NoteParams(val query: String, val view: String, val grid: Boolean, val sort: String)

private fun sortNotes(notes: List<Note>, sort: String): List<Note> = when (sort) {
    "Created" -> notes.sortedByDescending { it.created }
    "Title" -> notes.sortedBy { it.title.lowercase().ifBlank { "\uFFFF" } }
    else -> notes.sortedByDescending { it.modified }
}.sortedByDescending { it.pinned }

class NotesViewModel(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val dao = Db.get(app).notes()
    private val query = MutableStateFlow("")
    private val view = handle.getStateFlow("view", "Notes")
    private val grid = handle.getStateFlow("grid", false)
    private val sort = handle.getStateFlow("sort", "Modified")
    private val selected = MutableStateFlow<Set<Long>>(emptySet())

    private val params = combine(query, view, grid, sort) { q, v, g, s -> NoteParams(q, v, g, s) }

    val ui: StateFlow<NotesUi> = combine(dao.all(), params, selected) { notes, p, picked ->
        val ids = notes.map { it.id }.toSet()
        NotesUi(
            loaded = true, all = notes, view = p.view, grid = p.grid, sort = p.sort,
            selected = picked.filter { it in ids }.toSet(),
            notes = sortNotes(notes.filter {
                val inView = when (p.view) { "Archived" -> it.archived; "Favorites" -> it.favorite && !it.archived; else -> !it.archived }
                inView && (it.title.contains(p.query, true) || it.body.contains(p.query, true) || it.tag.contains(p.query, true))
            }, p.sort)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUi())

    fun setQuery(text: String) { query.value = text }
    fun setView(name: String) { handle["view"] = name }
    fun setSort(name: String) { handle["sort"] = name }
    fun toggleGrid() { handle["grid"] = !grid.value }

    fun toggleSelect(id: Long) { selected.update { if (id in it) it - id else it + id } }
    fun selectAll() { selected.value = ui.value.notes.map { it.id }.toSet() }
    fun clearSelection() { selected.value = emptySet() }
    private fun chosen(): List<Note> { val ids = selected.value; return ui.value.all.filter { it.id in ids } }

    fun bulkDelete() {
        val list = chosen()
        clearSelection()
        if (list.isEmpty()) return
        AppScope.launch { dao.deleteAll(list) }
        Messenger.show(if (list.size == 1) "Note deleted" else "${list.size} notes deleted", "Undo") { AppScope.launch { dao.addAll(list) } }
    }

    fun bulkArchive(archive: Boolean) {
        val list = chosen()
        clearSelection()
        AppScope.launch { dao.updateAll(list.map { it.copy(archived = archive) }) }
        Messenger.show(if (archive) "${list.size} archived" else "${list.size} restored", "Undo") { AppScope.launch { dao.updateAll(list) } }
    }

    fun bulkPin(pin: Boolean) {
        val list = chosen()
        clearSelection()
        AppScope.launch { dao.updateAll(list.map { it.copy(pinned = pin) }) }
        Messenger.show(if (pin) "${list.size} pinned" else "${list.size} unpinned", "Undo") { AppScope.launch { dao.updateAll(list) } }
    }
}

@Composable
private fun NoteCard(note: Note, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val tint = noteColors(note.color)
    val (text, items) = remember(note.body) { Checklist.parse(note.body) }
    val base = tint?.first ?: c.surface
    AppCard(
        onClick = onClick, onLongClick = onLongClick, modifier = modifier.fillMaxWidth(),
        tint = if (selected) c.primary.copy(alpha = 0.16f).compositeOver(base) else tint?.first,
        contentColor = tint?.second
    ) {
        Box {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    note.title.ifBlank { "Untitled" }, Modifier.padding(end = if (selecting) 28.dp else 0.dp),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (text.isNotBlank()) Text(text, maxLines = 5, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                items.take(4).forEach {
                    Text(
                        (if (it.done) "☑  " else "☐  ") + it.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, textDecoration = if (it.done) TextDecoration.LineThrough else null
                    )
                }
                if (items.size > 4) Text("+${items.size - 4} more", style = MaterialTheme.typography.bodySmall)
                Text(
                    listOfNotNull(
                        if (note.favorite) "★" else null, if (note.pinned) "Pinned" else null,
                        if (items.isNotEmpty()) "${items.count { it.done }}/${items.size}" else null,
                        note.tag.ifBlank { null }?.let { "#$it" }, day(note.modified)
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)
                )
            }
            if (selecting) SelectBadge(selected, Modifier.align(Alignment.TopEnd).padding(12.dp))
        }
    }
}

@Composable
fun NotesScreen(onAdd: () -> Unit, onOpen: (Long) -> Unit, vm: NotesViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val grid = rememberLazyStaggeredGridState()
    var query by rememberSaveable { mutableStateOf("") }
    var headerMenu by remember { mutableStateOf(false) }
    var selectMenu by remember { mutableStateOf(false) }
    LaunchedEffect(query) { vm.setQuery(query) }
    OnReselect(Routes.NOTES) { grid.animateScrollToItem(0) }
    val selecting = ui.selected.isNotEmpty()
    BackHandler(enabled = selecting) { vm.clearSelection() }
    val expanded by remember { derivedStateOf { grid.firstVisibleItemIndex == 0 } }

    val chosen = ui.all.filter { it.id in ui.selected }
    val allPinned = chosen.isNotEmpty() && chosen.all { it.pinned }
    val allArchived = chosen.isNotEmpty() && chosen.all { it.archived }
    val pinned = ui.notes.filter { it.pinned }
    val others = if (pinned.isEmpty()) ui.notes else ui.notes.filterNot { it.pinned }

    TabScreen(
        title = if (selecting) "${ui.selected.size} selected" else "Notes",
        actions = {
            if (selecting) {
                IconButton(onClick = vm::clearSelection) { Icon(Icons.Filled.Close, "Cancel selection") }
                IconButton(onClick = { vm.bulkPin(!allPinned) }) { Icon(Icons.Filled.Star, if (allPinned) "Unpin selected" else "Pin selected") }
                IconButton(onClick = vm::bulkDelete) { Icon(Icons.Filled.Delete, "Delete selected") }
                Box {
                    IconButton(onClick = { selectMenu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(selectMenu, { selectMenu = false }) {
                        DropdownMenuItem(text = { Text("Select all") }, onClick = { selectMenu = false; vm.selectAll() })
                        DropdownMenuItem(text = { Text(if (allArchived) "Restore" else "Archive") }, onClick = { selectMenu = false; vm.bulkArchive(!allArchived) })
                    }
                }
            } else Box {
                IconButton(onClick = { headerMenu = true }) { Icon(Icons.Filled.MoreVert, "View and sort") }
                DropdownMenu(headerMenu, { headerMenu = false }) {
                    DropdownMenuItem(text = { Text(if (ui.grid) "List view" else "Grid view") }, onClick = { headerMenu = false; vm.toggleGrid() })
                    HorizontalDivider()
                    Text("Sort by", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                    NoteSorts.forEach { name -> ChoiceMenuItem(name, ui.sort == name) { headerMenu = false; vm.setSort(name) } }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Select all") }, onClick = { headerMenu = false; vm.selectAll() })
                }
            }
        },
        fab = { if (!selecting) AddFab("New note", Icons.Filled.Add, expanded, onAdd) }
    ) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(if (ui.grid) 2 else 1),
            modifier = Modifier.weight(1f), state = grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navClearance() + 72.dp),
            verticalItemSpacing = 10.dp, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "search", span = StaggeredGridItemSpan.FullLine) { SearchField(query, { query = it }, "Search notes") }
            item(key = "views", span = StaggeredGridItemSpan.FullLine) { Choices(NoteViews, ui.view, vm::setView) }
            if (ui.loaded && ui.notes.isEmpty()) item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                EmptyState(
                    Icons.Filled.Edit,
                    when { query.isNotBlank() -> "No matches"; ui.view == "Archived" -> "Nothing archived"; ui.view == "Favorites" -> "No favorites yet"; else -> "No notes yet" },
                    if (query.isNotBlank()) "Try a different search." else "Tap New note to write your first one."
                )
            }
            if (pinned.isNotEmpty()) item(key = "h-pinned", span = StaggeredGridItemSpan.FullLine) { GroupHeader("Pinned", pinned.size) }
            items(pinned, key = { it.id }) { n ->
                NoteCard(
                    n, selecting, n.id in ui.selected,
                    onClick = { if (selecting) vm.toggleSelect(n.id) else onOpen(n.id) },
                    onLongClick = { if (!selecting) haptics.performHapticFeedback(HapticFeedbackType.LongPress); vm.toggleSelect(n.id) },
                    modifier = Modifier.animateItem()
                )
            }
            if (pinned.isNotEmpty() && others.isNotEmpty()) item(key = "h-others", span = StaggeredGridItemSpan.FullLine) { GroupHeader("Others", others.size) }
            items(others, key = { it.id }) { n ->
                NoteCard(
                    n, selecting, n.id in ui.selected,
                    onClick = { if (selecting) vm.toggleSelect(n.id) else onOpen(n.id) },
                    onLongClick = { if (!selecting) haptics.performHapticFeedback(HapticFeedbackType.LongPress); vm.toggleSelect(n.id) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Editor
// ---------------------------------------------------------------------------------------------

/**
 * Edits one note with autosave and undo/redo. A new note is only written once it has content, and the id
 * it gets is remembered in the saved state, so rotation or a process restart can never create a second copy.
 */
class NoteEditorViewModel(app: Application, private val handle: SavedStateHandle) : AndroidViewModel(app) {
    private val dao = Db.get(app).notes()
    private var persistedId: Long = handle.get<Long>("id")?.takeIf { it != 0L } ?: handle.get<Long>("created") ?: 0L
    private val mutex = Mutex()
    private var saveJob: Job? = null
    private var touched = false
    private var deleted = false

    /** Snapshot state, not a Flow: text fields need the new value in the same frame. */
    var note by mutableStateOf(Note()); private set
    /** The free text and the checklist items, held apart so spaces typed at the end of an item survive. */
    var text by mutableStateOf(""); private set
    var items by mutableStateOf(emptyList<CheckItem>()); private set
    var loaded by mutableStateOf(persistedId == 0L); private set
    var missing by mutableStateOf(false); private set
    val currentId: Long get() = persistedId

    private val history = UndoHistory<Note>()
    private var tick by mutableStateOf(0)
    val canUndo: Boolean get() = tick >= 0 && history.canUndo
    val canRedo: Boolean get() = tick >= 0 && history.canRedo

    init {
        if (persistedId != 0L) viewModelScope.launch {
            val found = dao.get(persistedId)
            if (found == null) missing = true else { note = found; syncFromBody() }
            loaded = true
        }
    }

    private fun syncFromBody() { val (t, i) = Checklist.parse(note.body); text = t; items = i }

    /** The note as it should be stored: blank checklist items dropped. */
    private fun clean(): Note = note.copy(body = Checklist.compose(text, items.filter { it.text.isNotBlank() }))

    private fun commit(key: String?, next: Note) {
        history.record(note, key)
        note = next.copy(modified = System.currentTimeMillis())
        touched = true
        tick++
        saveJob?.cancel()
        saveJob = viewModelScope.launch { delay(600); persist(leaving = false) }
    }

    fun edit(key: String? = null, change: (Note) -> Note) = commit(key, change(note))
    @JvmName("updateText")
    fun setText(value: String) { text = value; commit("text", note.copy(body = Checklist.compose(value, items))) }
    fun setItems(value: List<CheckItem>, key: String? = null) { items = value; commit(key, note.copy(body = Checklist.compose(text, value))) }

    fun convertToChecklist() {
        val extra = Checklist.fromText(text)
        if (extra.isEmpty()) return
        text = ""
        items = items + extra
        commit(null, note.copy(body = Checklist.compose(text, items)))
    }

    fun convertToText() {
        if (items.isEmpty()) return
        text = listOf(text, Checklist.toText(items)).filter { it.isNotEmpty() }.joinToString("\n")
        items = emptyList()
        commit(null, note.copy(body = Checklist.compose(text, items)))
    }

    private fun restore(previous: Note) {
        note = previous.copy(modified = System.currentTimeMillis())
        syncFromBody()
        touched = true
        tick++
        saveJob?.cancel()
        saveJob = viewModelScope.launch { delay(600); persist(leaving = false) }
    }

    fun undo() { history.undo(note)?.let { restore(it) } }
    fun redo() { history.redo(note)?.let { restore(it) } }

    private suspend fun persist(leaving: Boolean) {
        mutex.withLock {
            if (deleted || !touched) return
            val n = clean()
            if (n.title.isBlank() && n.body.isBlank()) {
                // An empty note is not kept, but only dropped when the person leaves, not mid-edit.
                if (leaving && persistedId != 0L) {
                    dao.delete(n.copy(id = persistedId))
                    persistedId = 0L
                    handle["created"] = 0L
                }
                return
            }
            if (persistedId == 0L) {
                persistedId = dao.add(n.copy(id = 0))
                handle["created"] = persistedId
            } else {
                dao.update(n.copy(id = persistedId))
            }
        }
    }

    /** Called when the screen goes away or the app is stopped. Runs in AppScope so it always completes. */
    fun flush(leaving: Boolean = true) {
        saveJob?.cancel()
        AppScope.launch { persist(leaving) }
    }

    fun delete() {
        saveJob?.cancel()
        val snapshot = clean()
        val id = persistedId
        AppScope.launch {
            mutex.withLock {
                deleted = true
                if (id != 0L) dao.delete(snapshot.copy(id = id))
            }
        }
        if (snapshot.title.isNotBlank() || snapshot.body.isNotBlank()) {
            Messenger.show("Note deleted", "Undo") { AppScope.launch { dao.add(snapshot.copy(id = id)) } }
        }
    }

    fun duplicate() {
        saveJob?.cancel()
        AppScope.launch {
            persist(leaving = false)
            val n = clean()
            if (n.title.isBlank() && n.body.isBlank()) return@launch
            val now = System.currentTimeMillis()
            dao.add(n.copy(id = 0, title = n.title.ifBlank { "Untitled" } + " (copy)", created = now, modified = now, pinned = false))
            Messenger.show("Note duplicated")
        }
    }

    fun toggleArchive() {
        val archived = !note.archived
        edit { it.copy(archived = archived) }
        saveJob?.cancel()
        AppScope.launch {
            persist(leaving = false)
            val id = persistedId
            if (id != 0L) Messenger.show(if (archived) "Note archived" else "Note restored", "Undo") {
                AppScope.launch { dao.get(id)?.let { dao.update(it.copy(archived = !archived)) } }
            }
        }
    }
}

@Composable
fun NoteEditorScreen(onClose: () -> Unit, vm: NoteEditorViewModel = viewModel()) {
    val context = LocalContext.current
    val n = vm.note
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(vm.missing) { if (vm.missing) onClose() }
    LaunchedEffect(vm.loaded) { if (vm.loaded && n.title.isBlank() && n.body.isBlank()) runCatching { focus.requestFocus() } }
    // Backgrounding the app saves at once, in case the process is killed while it is away.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush(leaving = false) }
    // Leaving by any route (Back, gesture, tab) saves, and drops the note if it is still empty.
    DisposableEffect(Unit) {
        onDispose { vm.flush(leaving = (context as? android.app.Activity)?.isChangingConfigurations != true) }
    }

    val shareText = "${n.title}\n\n${n.body}"
    val saveTxt = rememberLauncherForActivityResult(CreateDocument("text/plain")) { uri -> context.save(uri) { it.write(shareText.toByteArray()) } }
    val savePdf = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { uri ->
        context.save(uri) { out -> pdf(shareText.lines().flatMap { l -> l.chunked(80).ifEmpty { listOf("") } }.map { listOf(it) }, out) }
    }
    val words = remember(n.title, n.body) {
        (n.title + " " + n.body.replace("☐", "").replace("☑", "")).trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    }

    DetailScreen(
        title = "", onBack = onClose,
        actions = {
            UndoRedo(vm.canUndo, vm.canRedo, vm::undo, vm::redo)
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete note") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(if (n.pinned) "Unpin" else "Pin to top") }, onClick = { menu = false; vm.edit { it.copy(pinned = !it.pinned) } })
                    DropdownMenuItem(text = { Text(if (n.favorite) "Remove from favorites" else "Add to favorites") }, onClick = { menu = false; vm.edit { it.copy(favorite = !it.favorite) } })
                    if (vm.items.isEmpty()) DropdownMenuItem(text = { Text("Turn lines into checklist") }, onClick = { menu = false; vm.convertToChecklist() })
                    else DropdownMenuItem(text = { Text("Turn checklist into text") }, onClick = { menu = false; vm.convertToText() })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; vm.duplicate() })
                    DropdownMenuItem(text = { Text(if (n.archived) "Restore" else "Archive") }, onClick = { menu = false; vm.toggleArchive(); onClose() })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Share") }, onClick = {
                        menu = false
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                        context.startActivity(Intent.createChooser(send, "Share note"))
                    })
                    DropdownMenuItem(text = { Text("Save as TXT") }, onClick = { menu = false; saveTxt.launch("note-${vm.currentId}.txt") })
                    DropdownMenuItem(text = { Text("Save as PDF") }, onClick = { menu = false; savePdf.launch("note-${vm.currentId}.pdf") })
                }
            }
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NoteColorNames.forEachIndexed { i, name ->
                    val fill = noteColors(i)?.first ?: MaterialTheme.colorScheme.surface
                    val ring by animateDpAsState(if (n.color == i) 3.dp else 1.dp, label = "ring")
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(fill)
                            .border(ring, if (n.color == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable(onClickLabel = "$name colour") { vm.edit { it.copy(color = i) } }
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "$words ${if (words == 1) "word" else "words"}  ·  " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(n.modified)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                )
            }
        }
    ) { padding ->
        if (!vm.loaded) return@DetailScreen
        val clear = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
        )
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            TextField(
                n.title, { value -> vm.edit("title") { it.copy(title = value) } }, Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("Title", style = MaterialTheme.typography.titleLarge) },
                textStyle = MaterialTheme.typography.titleLarge, colors = clear,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            TextField(
                vm.text, vm::setText, Modifier.fillMaxWidth(),
                placeholder = { Text("Start typing") }, minLines = if (vm.items.isEmpty()) 8 else 3, colors = clear,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            if (vm.items.isNotEmpty()) {
                SectionTitle("Checklist", Modifier.padding(start = 16.dp, top = 8.dp))
                ChecklistEditor(vm.items, { items, key -> vm.setItems(items, key) }, Modifier.padding(horizontal = 4.dp))
            } else {
                TextButton(onClick = { vm.setItems(listOf(CheckItem("")), null) }, Modifier.padding(start = 8.dp)) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add checklist")
                }
            }
            OutlinedTextField(
                n.tag, { value -> vm.edit("tag") { it.copy(tag = value.take(24)) } }, Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                label = { Text("Tag") }, singleLine = true
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmDelete) Confirm("Delete this note?", "You can undo right after.", "Delete note", { confirmDelete = false }) {
        vm.delete()
        onClose()
    }
}
