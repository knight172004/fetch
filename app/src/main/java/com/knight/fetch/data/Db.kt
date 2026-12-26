package com.knight.fetch.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Database
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class TaskStatus { QUEUED, FETCHING, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED }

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
    val noPlaylist: Boolean = false,
    val filePath: String? = null,
    val contentUri: String? = null,
    val error: String? = null,
    val sizeBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadTask>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun byId(id: String): DownloadTask?

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED','FETCHING','RUNNING','PAUSED')")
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

    @Query(
        "UPDATE downloads SET progress = :progress, speed = :speed, etaSeconds = :eta, updatedAt = :now " +
            "WHERE id = :id AND status = 'RUNNING'"
    )
    suspend fun updateProgressIfRunning(
        id: String,
        progress: Float,
        speed: String,
        eta: Long,
        now: Long,
    )

    @Query(
        "UPDATE downloads SET status = 'COMPLETED', progress = 1.0, speed = '', etaSeconds = 0, " +
            "error = NULL, filePath = :filePath, contentUri = :contentUri, sizeBytes = :sizeBytes, updatedAt = :now " +
            "WHERE id = :id"
    )
    suspend fun setCompleted(
        id: String,
        filePath: String,
        contentUri: String?,
        sizeBytes: Long,
        now: Long,
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED','FAILED','CANCELLED')")
    suspend fun clearFinished()

    @Query("SELECT COUNT(*) FROM downloads WHERE status IN ('QUEUED','FETCHING','RUNNING')")
    fun observeActiveCount(): Flow<Int>
}

@Database(entities = [DownloadTask::class], version = 3, exportSchema = false)
abstract class FetchDb : RoomDatabase() {
    abstract fun downloads(): DownloadDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN contentUri TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN noPlaylist INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context): FetchDb =
            Room.databaseBuilder(context.applicationContext, FetchDb::class.java, "fetch.db")
                .addMigrations(MIGRATION_2_3)
                .fallbackToDestructiveMigrationFrom(1)
                .build()
    }
}
