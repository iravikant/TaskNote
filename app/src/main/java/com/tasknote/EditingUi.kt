package com.tasknote

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private fun vector(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)).build()

val UndoIcon: ImageVector by lazy {
    vector("Undo", "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z")
}
val RedoIcon: ImageVector by lazy {
    vector("Redo", "M18.4,10.6C16.55,8.99 14.15,8 11.5,8c-4.65,0 -8.58,3.03 -9.96,7.22L3.9,16c1.05,-3.19 4.05,-5.5 7.6,-5.5 1.95,0 3.73,0.72 5.12,1.88L13,16h9V7l-3.6,3.6z")
}

/** Undo and Redo buttons for a top bar. They grey out when there is nothing to undo or redo. */
@Composable
fun UndoRedo(canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit) {
    IconButton(onClick = onUndo, enabled = canUndo) { Icon(UndoIcon, "Undo") }
    IconButton(onClick = onRedo, enabled = canRedo) { Icon(RedoIcon, "Redo") }
}

/** The tick circle shown on a card while selecting. */
@Composable
fun SelectBadge(selected: Boolean, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) c.primary else Color.Transparent, label = "selectFill")
    Box(
        modifier.size(22.dp).clip(CircleShape).background(fill).border(2.dp, if (selected) c.primary else c.outline, CircleShape),
        contentAlignment = Alignment.Center
    ) { if (selected) Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = Color.White) }
}

/** One row of a menu that shows a tick when it is the current choice. */
@Composable
fun ChoiceMenuItem(label: String, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) }, onClick = onClick,
        leadingIcon = { if (selected) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) else Spacer(Modifier.size(24.dp)) }
    )
}

/**
 * Editable checklist: tick, edit, remove, add. Pressing Next on the keyboard inserts a new item
 * below and moves into it. [onChange] receives the new list and a key that merges typing into one undo step.
 */
@Composable
fun ChecklistEditor(items: List<CheckItem>, onChange: (List<CheckItem>, String?) -> Unit, modifier: Modifier = Modifier, addLabel: String = "Add item") {
    val c = MaterialTheme.colorScheme
    val requesters = remember(items.size) { List(items.size) { FocusRequester() } }
    var focusTarget by remember { mutableIntStateOf(-1) }
    LaunchedEffect(focusTarget, items.size) {
        if (focusTarget in requesters.indices) {
            runCatching { requesters[focusTarget].requestFocus() }
            focusTarget = -1
        }
    }
    val clear = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
    )
    Column(modifier) {
        items.forEachIndexed { i, item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(item.done, { on -> onChange(items.toMutableList().also { it[i] = item.copy(done = on) }, null) })
                TextField(
                    item.text, { v -> onChange(items.toMutableList().also { it[i] = item.copy(text = v.replace("\n", "")) }, "item$i") },
                    Modifier.weight(1f).focusRequester(requesters[i]),
                    singleLine = true, placeholder = { Text("List item") },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                        color = if (item.done) c.outline else c.onSurface
                    ),
                    colors = clear,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, capitalization = KeyboardCapitalization.Sentences),
                    keyboardActions = KeyboardActions(onNext = {
                        onChange(items.toMutableList().also { it.add(i + 1, CheckItem("")) }, null)
                        focusTarget = i + 1
                    })
                )
                IconButton(onClick = { onChange(items.toMutableList().also { it.removeAt(i) }, null) }) {
                    Icon(Icons.Filled.Close, "Remove item", tint = c.outline)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onChange(items + CheckItem(""), null); focusTarget = items.size }) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(addLabel)
            }
            Spacer(Modifier.weight(1f))
            if (items.isNotEmpty()) Text("${items.count { it.done }} of ${items.size}", style = MaterialTheme.typography.labelMedium, color = c.outline)
            if (items.any { it.done }) TextButton(onClick = { onChange(items.filterNot { it.done }, null) }) { Text("Clear done") }
        }
    }
}
