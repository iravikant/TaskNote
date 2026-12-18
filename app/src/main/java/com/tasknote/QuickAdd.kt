package com.tasknote

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.util.Calendar
import kotlinx.coroutines.launch

/** The sheet opened from the floating shortcut: a proper form for a task or a note, or a round entry. */
class QuickActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        val mode = intent.getStringExtra("mode") ?: "task"
        setContent {
            TaskNoteTheme(prefs.getString("theme", "System") ?: "System", prefs.getLong("accent", DefaultAccent)) {
                QuickSheet(mode) { finish() }
            }
        }
    }
}

@Composable
private fun QuickSheet(mode: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val dim by animateFloatAsState(if (shown) 0.5f else 0f, tween(250), label = "dim")
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)).imePadding()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(shown, enter = slideInVertically(tween(300)) { it } + fadeIn(tween(200))) {
            val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 720.dp)
                    .clip(shape).background(c.surface).border(1.dp, c.outlineVariant, shape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .navigationBarsPadding().verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(c.outlineVariant))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.orb), null, Modifier.size(36.dp))
                    Text(
                        when (mode) { "note" -> "New note"; "round" -> "Round entry"; else -> "New task" },
                        Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleLarge
                    )
                }
                when (mode) {
                    "note" -> NoteForm(onClose)
                    "round" -> QuickRound(Db.get(context).dao())
                    else -> TaskForm(onClose)
                }
            }
        }
    }
}

private fun quickDue(choice: String): Long? {
    fun at(days: Int) = Calendar.getInstance().apply {
        add(Calendar.DATE, days); set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return when (choice) {
        "In 1 hour" -> System.currentTimeMillis() + 3_600_000L
        "Tomorrow" -> at(1)
        "Next week" -> at(7)
        else -> null
    }
}

@Composable
private fun SheetButtons(label: String, enabled: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onClose) { Text("Cancel") }
        GradientButton(label, onSave, enabled = enabled, height = 48.dp)
    }
}

@Composable
private fun TaskForm(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { Db.get(context).tasks() }
    var title by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf("None") }
    var priority by rememberSaveable { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val permission = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    OutlinedTextField(
        title, { title = it }, Modifier.fillMaxWidth().focusRequester(focus), label = { Text("Title") }, singleLine = true,
        supportingText = { Text("Tip: add tomorrow, #tag or !! and it is picked up for you") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    )
    OutlinedTextField(
        notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Description (optional)") }, minLines = 3,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    )
    SectionTitle("Due")
    Choices(listOf("None", "In 1 hour", "Tomorrow", "Next week"), due) { due = it }
    SectionTitle("Priority")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Priorities.forEachIndexed { i, name ->
            AppChip(name, priority == i, { priority = i }, leading = { Box(Modifier.size(8.dp).clip(CircleShape).background(priorityColor(i))) })
        }
    }
    SheetButtons("Add task", title.isNotBlank() && !busy, onClose) {
        busy = true
        val q = parseQuickTask(title)
        val dueAt = quickDue(due) ?: q.due
        if (dueAt != null && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        scope.launch {
            val task = Task(
                title = q.title, notes = notes.trim(), due = dueAt,
                priority = if (priority == 1) q.priority ?: 1 else priority, tags = q.tags.joinToString(",")
            )
            val id = dao.save(task)
            schedule(context, task.copy(id = id))
            Toast.makeText(context, "Task added", Toast.LENGTH_SHORT).show()
            onClose()
        }
    }
}

@Composable
private fun NoteForm(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { Db.get(context).notes() }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var checklist by rememberSaveable { mutableStateOf(false) }
    var color by rememberSaveable { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    OutlinedTextField(
        title, { title = it }, Modifier.fillMaxWidth().focusRequester(focus), label = { Text("Title") }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    )
    OutlinedTextField(
        body, { body = it }, Modifier.fillMaxWidth(), minLines = 4,
        label = { Text(if (checklist) "One item per line" else "Note") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AppChip("Checklist", checklist, { checklist = !checklist })
        Spacer(Modifier.weight(1f))
        listOf("Default", "Sand", "Sage", "Mist").forEachIndexed { i, name ->
            val fill = noteColors(i)?.first ?: MaterialTheme.colorScheme.surface
            val ring by animateDpAsState(if (color == i) 3.dp else 1.dp, label = "ring")
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(fill)
                    .border(ring, if (color == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable(onClickLabel = "$name colour") { color = i }
            )
        }
    }
    SheetButtons("Save note", (title.isNotBlank() || body.isNotBlank()) && !busy, onClose) {
        busy = true
        val content = if (checklist) Checklist.compose("", Checklist.fromText(body)) else body.trim()
        scope.launch {
            dao.add(Note(title = title.trim(), body = content, color = color))
            Toast.makeText(context, "Note saved", Toast.LENGTH_SHORT).show()
            onClose()
        }
    }
}

@Composable
private fun QuickRound(dao: GameDao) {
    val scope = rememberCoroutineScope()
    val games by remember { dao.games() }.collectAsState(null)
    val game = games?.firstOrNull { !it.completed && !it.paused }
    if (game == null) {
        if (games != null) Text("No match in progress. Start one in Call Break.")
        return
    }
    val rows by remember(game.id) { dao.scores(game.id) }.collectAsState(null)
    val scores = rows ?: return
    val numbers = scores.map { it.round }.distinct()
    RoundEntry(game, (numbers.maxOrNull() ?: 0) + 1, numbers.size + 1, List(4) { total(scores, it, game.rule) }) {
        scope.launch { runCatching { dao.addRound(it) } }
    }
}
