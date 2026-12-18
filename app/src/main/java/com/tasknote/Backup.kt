package com.tasknote

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private fun JSONArray.objs() = List(length()) { getJSONObject(it) }

object Backup {
    suspend fun export(db: Db): String = JSONObject()
        .put("games", JSONArray(db.dao().games().first().map {
            JSONObject().put("id", it.id).put("p1", it.p1).put("p2", it.p2).put("p3", it.p3).put("p4", it.p4)
                .put("completed", it.completed).put("date", it.date).put("paused", it.paused).put("extra", it.extraTenths).put("total", it.totalTricks).put("minBid", it.minBid)
        }))
        .put("scores", JSONArray(db.dao().allScores().first().map {
            JSONObject().put("g", it.gameId).put("r", it.round).put("s", it.seat).put("b", it.bid).put("t", it.tricks)
        }))
        .put("tasks", JSONArray(db.tasks().all().first().map {
            JSONObject().put("id", it.id).put("title", it.title).put("notes", it.notes).apply { it.due?.let { d -> put("due", d) } }
                .put("priority", it.priority).put("category", it.category).put("recurrence", it.recurrence).put("done", it.done).put("pinned", it.pinned).put("archived", it.archived).put("tags", it.tags).put("subtasks", it.subtasks)
        }))
        .put("notes", JSONArray(db.notes().all().first().map {
            JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("color", it.color)
                .put("pinned", it.pinned).put("archived", it.archived).put("created", it.created).put("modified", it.modified).put("favorite", it.favorite).put("tag", it.tag)
        }))
        .toString()

    /** The whole file is parsed before anything is deleted, so a bad file changes nothing. */
    suspend fun restore(db: Db, text: String): List<Task> {
        val o = JSONObject(text)
        val games = o.getJSONArray("games").objs().map {
            Game(it.getLong("id"), it.getString("p1"), it.getString("p2"), it.getString("p3"), it.getString("p4"),
                it.getBoolean("completed"), it.getLong("date"), it.optBoolean("paused"),
                it.optInt("extra", 1), it.optInt("total", 13), it.optInt("minBid", 1))
        }
        val scores = o.getJSONArray("scores").objs().map { Score(it.getLong("g"), it.getInt("r"), it.getInt("s"), it.getInt("b"), it.getInt("t")) }
        val tasks = o.getJSONArray("tasks").objs().map {
            Task(it.getLong("id"), it.getString("title"), it.getString("notes"), if (it.has("due")) it.getLong("due") else null,
                it.getInt("priority"), it.getString("category"), it.getString("recurrence"), it.getBoolean("done"),
                it.optBoolean("pinned"), it.optBoolean("archived"), it.optString("tags"), it.optString("subtasks"))
        }
        val notes = o.getJSONArray("notes").objs().map {
            Note(it.getLong("id"), it.getString("title"), it.getString("body"), it.getInt("color"),
                it.getBoolean("pinned"), it.getBoolean("archived"), it.getLong("created"), it.getLong("modified"),
                it.optBoolean("favorite"), it.optString("tag"))
        }
        db.withTransaction {
            db.dao().clear(); db.tasks().clear(); db.notes().clear()
            games.forEach { db.dao().add(it) }
            db.dao().addRound(scores)
            tasks.forEach { db.tasks().save(it) }
            notes.forEach { db.notes().add(it) }
        }
        return tasks
    }
}

private fun Context.say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

@Composable
fun BackupTools() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<Uri?>(null) }
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = runCatching {
                val json = Backup.export(Db.get(context))
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)!!.use { it.write(json.toByteArray()) } }
            }.isSuccess
            context.say(if (ok) "Backup saved" else "Couldn't save the backup")
        }
    }
    val pick = rememberLauncherForActivityResult(OpenDocument()) { chosen = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ save.launch("tasknote-backup.json") }) { Text("Save backup") }
        OutlinedButton({ pick.launch(arrayOf("*/*")) }) { Text("Restore") }
    }
    var wipe by remember { mutableStateOf(false) }
    OutlinedButton({ wipe = true }) { Text("Clear all data") }
    if (wipe) Confirm("Clear all data?", "Tasks, notes and matches are deleted for good. Save a backup first.", "Clear everything", { wipe = false }) {
        scope.launch {
            withContext(Dispatchers.IO) { Db.get(context).clearAllTables() }
            androidx.work.WorkManager.getInstance(context).cancelAllWork()
            context.say("All data cleared")
        }
    }
    chosen?.let { uri ->
        Confirm("Restore this backup?", "Everything now in the app is replaced by the backup.", "Restore", { chosen = null }) {
            scope.launch {
                val result = runCatching {
                    val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) } }
                    Backup.restore(Db.get(context), text)
                }
                result.getOrNull()?.forEach { schedule(context, it) }
                context.say(if (result.isSuccess) "Backup restored" else "That isn't a valid TaskNote backup")
            }
        }
    }
}

@Composable
fun About() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    Text("TaskNote $version. Everything is stored on this device. There is no account, no ads and no internet use.")
}
