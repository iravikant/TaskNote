package com.tasknote

import java.util.Calendar

/** One line of a checklist, used for note checklists and task subtasks. */
data class CheckItem(val text: String, val done: Boolean = false)

/**
 * Checklists are stored as plain text, one line per item ("☐ milk", "☑ eggs"), so older notes and
 * backups keep working. Parsing and composing are lossless: spaces typed at the end of an item survive.
 */
object Checklist {
    fun isItem(line: String) = line.startsWith("☐") || line.startsWith("☑")

    /** Splits stored text into the free text and the checklist items. */
    fun parse(body: String): Pair<String, List<CheckItem>> {
        val lines = body.split("\n")
        val items = lines.filter { isItem(it) }.map { CheckItem(it.drop(1).removePrefix(" "), it.startsWith("☑")) }
        val text = lines.filterNot { isItem(it) }.joinToString("\n").trimEnd('\n')
        return text to items
    }

    fun compose(text: String, items: List<CheckItem>): String {
        if (items.isEmpty()) return text
        val list = items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.text }
        return if (text.isEmpty()) list else text.trimEnd('\n') + "\n" + list
    }

    /** Each non-empty line of [text] becomes an unticked item. */
    fun fromText(text: String): List<CheckItem> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { CheckItem(it) }

    fun toText(items: List<CheckItem>): String = items.joinToString("\n") { it.text }

    /** (done, total) for a stored subtask string. */
    fun progress(stored: String): Pair<Int, Int> = parse(stored).second.let { list -> list.count { it.done } to list.size }
}

/**
 * Undo and redo over snapshots. Typing in the same field within a second is merged into one step,
 * so Undo removes a burst of typing rather than a single letter.
 */
class UndoHistory<T>(private val limit: Int = 100) {
    private val past = ArrayList<T>()
    private val future = ArrayList<T>()
    private var lastKey: String? = null
    private var lastAt = 0L

    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    /** Call with the state as it was before a change. */
    fun record(before: T, key: String? = null, now: Long = System.currentTimeMillis()) {
        val merge = key != null && key == lastKey && now - lastAt < 1_000 && past.isNotEmpty()
        if (!merge) {
            past.add(before)
            if (past.size > limit) past.removeAt(0)
        }
        lastKey = key
        lastAt = now
        future.clear()
    }

    fun undo(current: T): T? {
        if (past.isEmpty()) return null
        future.add(current)
        lastKey = null
        return past.removeAt(past.lastIndex)
    }

    fun redo(current: T): T? {
        if (future.isEmpty()) return null
        past.add(current)
        lastKey = null
        return future.removeAt(future.lastIndex)
    }
}

data class QuickTask(val title: String, val priority: Int?, val due: Long?, val tags: List<String>)

/**
 * Reads a one-line task the way people type it: "Call mom tomorrow #family !!".
 * "today" and "tomorrow" set the due date, "#word" adds a tag, "!!" means High and "!!!" Urgent.
 */
fun parseQuickTask(input: String, now: Long = System.currentTimeMillis()): QuickTask {
    var priority: Int? = null
    var due: Long? = null
    val tags = mutableListOf<String>()
    val kept = mutableListOf<String>()
    fun at(days: Int, hour: Int) = Calendar.getInstance().apply {
        timeInMillis = now; add(Calendar.DATE, days)
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    for (word in input.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }) {
        when {
            word.length > 1 && word.startsWith("#") -> tags += word.drop(1)
            word.length in 2..3 && word.all { it == '!' } -> priority = word.length
            word.equals("today", true) -> due = at(0, 18).let { if (it > now) it else now + 3_600_000L }
            word.equals("tomorrow", true) -> due = at(1, 9)
            else -> kept += word
        }
    }
    val title = kept.joinToString(" ").ifBlank { input.trim() }
    return QuickTask(title, priority, due, tags.distinct())
}
