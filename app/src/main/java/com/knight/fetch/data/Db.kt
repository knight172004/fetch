package com.knight.fetch.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

enum class TaskStatus { QUEUED, FETCHING, READY, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED }

@Entity(tableName = "downloads")
data class DownloadTask(
    @PrimaryKey val id: String,
    val url: String,
    val title: String = "",
    val thumbnail: String? = null,
    val status: String = TaskStatus.QUEUED.name,
    val progress: Float = 0f,
    val speed: String = "",
    val etaSeconds: Long = 0,
    val formatLabel: String = "",
    val formatSelector: String = "",
    val audioOnly: Boolean = false,
    val direct: Boolean = false,
    val headers: String = "",
    val subLangs: String = "",
    val autoSubs: Boolean = false,
    val embedSubs: Boolean = false,
    val playlist: Boolean = false,
    val filePath: String? = null,
    val error: String? = null,
    val sizeBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "history")
data class HistoryEntry(
    @PrimaryKey val url: String,
    val title: String,
    val visitedAt: Long,
)

@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey val url: String,
    val title: String,
    val createdAt: Long,
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadTask>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun byId(id: String): DownloadTask?

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED','FETCHING','RUNNING','READY','PAUSED')")
    suspend fun unfinished(): List<DownloadTask>

    @Upsert
    suspend fun upsert(task: DownloadTask)

    @Query(
        "UPDATE downloads SET status = :status, progress = :progress, speed = :speed, etaSeconds = :eta, " +
            "error = :error, filePath = :filePath, updatedAt = :now WHERE id = :id"
    )
    suspend fun setState(
        id: String,
        status: String,
        progress: Float,
        speed: String,
        eta: Long,
        error: String?,
        filePath: String?,
        now: Long,
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED','FAILED','CANCELLED')")
    suspend fun clearFinished()

    @Query("SELECT COUNT(*) FROM downloads WHERE status IN ('QUEUED','FETCHING','RUNNING')")
    fun observeActiveCount(): Flow<Int>
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 300")
    fun observeAll(): Flow<List<HistoryEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntry)

    @Query("DELETE FROM history")
    suspend fun clear()

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun delete(url: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Bookmark>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun delete(url: String)

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun observeIsBookmarked(url: String): Flow<Boolean>
}

@Database(
    entities = [DownloadTask::class, HistoryEntry::class, Bookmark::class],
    version = 1,
    exportSchema = false,
)
abstract class FetchDb : RoomDatabase() {
    abstract fun downloads(): DownloadDao
    abstract fun history(): HistoryDao
    abstract fun bookmarks(): BookmarkDao

    companion object {
        fun build(context: Context): FetchDb =
            Room.databaseBuilder(context.applicationContext, FetchDb::class.java, "fetch.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
