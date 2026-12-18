package com.tasknote

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val p1: String, val p2: String, val p3: String, val p4: String,
    val completed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val date: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val paused: Boolean = false,
    @ColumnInfo(defaultValue = "1") val extraTenths: Int = 1,
    @ColumnInfo(defaultValue = "13") val totalTricks: Int = 13,
    @ColumnInfo(defaultValue = "1") val minBid: Int = 1
) { val names get() = listOf(p1, p2, p3, p4)
    val rule get() = Rule(extraTenths, totalTricks, minBid) }

@Entity(
    primaryKeys = ["gameId", "round", "seat"],
    foreignKeys = [ForeignKey(entity = Game::class, parentColumns = ["id"], childColumns = ["gameId"], onDelete = ForeignKey.CASCADE)]
)
data class Score(val gameId: Long, val round: Int, val seat: Int, val bid: Int, val tricks: Int)

@Dao
interface GameDao {
    @Query("SELECT * FROM Game ORDER BY id DESC") fun games(): Flow<List<Game>>
    @Query("SELECT * FROM Game WHERE id = :id") fun game(id: Long): Flow<Game?>
    /** Undo for a deleted match: the game and its rounds come back together. */
    @Transaction suspend fun restore(game: Game, rows: List<Score>) { add(game); if (rows.isNotEmpty()) addRound(rows) }
    @Update suspend fun updateRound(rows: List<Score>)
    @Query("DELETE FROM Score WHERE gameId = :id AND round = :round") suspend fun deleteRound(id: Long, round: Int)
    @Delete suspend fun delete(game: Game)
    @Query("UPDATE Game SET completed = 0 WHERE id = :id") suspend fun reopen(id: Long)
    @Query("SELECT * FROM Score WHERE gameId = :id ORDER BY round, seat") fun scores(id: Long): Flow<List<Score>>
    @Query("SELECT * FROM Score ORDER BY gameId, round, seat") fun allScores(): Flow<List<Score>>
    @Query("UPDATE Game SET paused = :p WHERE id = :id") suspend fun pause(id: Long, p: Boolean)
    @Query("DELETE FROM Game") suspend fun clear()
    @Insert suspend fun add(game: Game): Long
    // ABORT on the composite key rejects a double-submitted round; the list insert is one transaction.
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun addRound(rows: List<Score>)
    @Query("UPDATE Game SET completed = 1 WHERE id = :id") suspend fun complete(id: Long)
}

@Database(entities = [Game::class, Score::class, Task::class, Note::class], version = 9, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): GameDao
    abstract fun tasks(): TaskDao
    abstract fun notes(): NoteDao
    companion object {
        @Volatile private var instance: Db? = null
        fun get(c: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "tasknote.db")
                .addMigrations(object : androidx.room.migration.Migration(1, 2) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) =
                        db.execSQL("ALTER TABLE Game ADD COLUMN date INTEGER NOT NULL DEFAULT 0")
                }, object : androidx.room.migration.Migration(2, 3) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) = db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `Task` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `notes` TEXT NOT NULL, `due` INTEGER, `priority` INTEGER NOT NULL, `category` TEXT NOT NULL, `recurrence` TEXT NOT NULL, `done` INTEGER NOT NULL)"
                    )
                }, object : androidx.room.migration.Migration(3, 4) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) = db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `Note` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `color` INTEGER NOT NULL, `pinned` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `created` INTEGER NOT NULL, `modified` INTEGER NOT NULL)"
                    )
                }, object : androidx.room.migration.Migration(4, 5) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) =
                        db.execSQL("ALTER TABLE Game ADD COLUMN paused INTEGER NOT NULL DEFAULT 0")
                }, object : androidx.room.migration.Migration(5, 6) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE Task ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE Task ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE Note ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE Note ADD COLUMN tag TEXT NOT NULL DEFAULT ''")
                    }
                }, object : androidx.room.migration.Migration(6, 7) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE Game ADD COLUMN extraTenths INTEGER NOT NULL DEFAULT 1")
                        db.execSQL("ALTER TABLE Game ADD COLUMN totalTricks INTEGER NOT NULL DEFAULT 13")
                        db.execSQL("ALTER TABLE Game ADD COLUMN minBid INTEGER NOT NULL DEFAULT 1")
                    }
                }, object : androidx.room.migration.Migration(7, 8) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) =
                        db.execSQL("ALTER TABLE Task ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
                }, object : androidx.room.migration.Migration(8, 9) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) =
                        db.execSQL("ALTER TABLE Task ADD COLUMN subtasks TEXT NOT NULL DEFAULT ''")
                }).build().also { instance = it }
        }
    }
}
