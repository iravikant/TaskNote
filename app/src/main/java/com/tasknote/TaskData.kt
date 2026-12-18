package com.tasknote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.room.*
import androidx.work.*
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow

@Entity
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "", val notes: String = "", val due: Long? = null,
    val priority: Int = 1, val category: String = "Personal",
    val recurrence: String = "Never", val done: Boolean = false,
    val pinned: Boolean = false, val archived: Boolean = false, val tags: String = "",
    /** Checklist lines, one per subtask: "☐ text" or "☑ text". */
    val subtasks: String = ""
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM Task ORDER BY done, due IS NULL, due, priority DESC") fun all(): Flow<List<Task>>
    @Query("SELECT * FROM Task WHERE id = :id") suspend fun get(id: Long): Task?
    @Query("DELETE FROM Task") suspend fun clear()
    @Upsert suspend fun save(task: Task): Long
    @Delete suspend fun delete(task: Task)
    @Upsert suspend fun saveAll(tasks: List<Task>)
    @Delete suspend fun deleteAll(tasks: List<Task>)
    /** Completing a repeating task and creating the next one happen together. */
    @Transaction suspend fun finish(done: Task, next: Task): Long { save(done); return save(next) }
}

fun nextDue(due: Long, recurrence: String, now: Long): Long {
    val field = when (recurrence) { "Daily" -> Calendar.DATE; "Weekly" -> Calendar.WEEK_OF_YEAR; else -> Calendar.MONTH }
    var steps = 0
    var next: Long
    do {
        next = Calendar.getInstance().apply { timeInMillis = due; add(field, ++steps) }.timeInMillis
    } while (next <= now)
    return next
}

fun schedule(context: Context, task: Task) {
    val work = WorkManager.getInstance(context)
    val delay = (task.due ?: 0) - System.currentTimeMillis()
    if (task.done || delay <= 0) work.cancelUniqueWork("task-${task.id}")
    else work.enqueueUniqueWork(
        "task-${task.id}", ExistingWorkPolicy.REPLACE,
        OneTimeWorkRequestBuilder<Reminder>().setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("title" to task.title, "id" to task.id)).build()
    )
}

class Reminder(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("tasks", "Task reminders", NotificationManager.IMPORTANCE_HIGH))
        val note = android.app.Notification.Builder(applicationContext, "tasks")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(inputData.getString("title")).setContentText("Task due now").build()
        manager.notify(inputData.getLong("id", 0).toInt(), note)
        return Result.success()
    }
}
