package com.tasknote

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "", val body: String = "", val color: Int = 0,
    val pinned: Boolean = false, val archived: Boolean = false,
    val created: Long = System.currentTimeMillis(), val modified: Long = System.currentTimeMillis(),
    val favorite: Boolean = false, val tag: String = ""
)

@Dao
interface NoteDao {
    @Query("SELECT * FROM Note ORDER BY pinned DESC, modified DESC") fun all(): Flow<List<Note>>
    @Query("SELECT * FROM Note WHERE id = :id") suspend fun get(id: Long): Note?
    @Query("DELETE FROM Note") suspend fun clear()
    @Insert suspend fun add(note: Note): Long
    @Update suspend fun update(note: Note)
    @Delete suspend fun delete(note: Note)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addAll(notes: List<Note>)
    @Update suspend fun updateAll(notes: List<Note>)
    @Delete suspend fun deleteAll(notes: List<Note>)
}
