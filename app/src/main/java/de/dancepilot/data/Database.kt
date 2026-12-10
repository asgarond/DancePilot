package de.dancepilot.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * One music file. The user's own data (favourite flag, later tempo offset) lives here and survives a re-scan:
 * a scan updates the file facts but never resets these fields.
 */
@Entity(
    tableName = "tracks",
    indices = [Index(value = ["uri"], unique = true), Index(value = ["danceCode"])],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** `content://` document URI inside the chosen tree. */
    val uri: String,
    val fileName: String,
    val title: String,
    val artist: String?,
    val album: String?,
    /** Code of the dance named by the genre tag, or null if the tag names none (the track is then ignored in lists). */
    val danceCode: String?,
    /** The genre text as read from the file, kept to explain a missing dance. */
    val genreRaw: String?,
    /** Original BPM from the TBPM frame, if present. */
    val bpmTag: Double?,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val isFavorite: Boolean = false,
    /** False when the last scan did not find the file any more. Lists are kept, not destroyed. */
    val available: Boolean = true,
    /** Id of the last scan that saw this file. */
    val seenInScan: Long = 0,
)

data class DanceCount(
    val danceCode: String,
    val total: Int,
    val favorites: Int,
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks WHERE uri = :uri")
    suspend fun byUri(uri: String): TrackEntity?

    @Insert
    suspend fun insert(track: TrackEntity): Long

    @Update
    suspend fun update(track: TrackEntity)

    @Query("UPDATE tracks SET seenInScan = :scanId WHERE id = :id")
    suspend fun markSeen(id: Long, scanId: Long)

    /** Files seen in this scan are available, all others are marked missing. */
    @Query("UPDATE tracks SET available = CASE WHEN seenInScan = :scanId THEN 1 ELSE 0 END")
    suspend fun finishScan(scanId: Long)

    @Query("SELECT * FROM tracks WHERE danceCode = :code AND available = 1 ORDER BY title COLLATE NOCASE")
    fun observeByDance(code: String): Flow<List<TrackEntity>>

    @Query(
        "SELECT danceCode AS danceCode, COUNT(*) AS total, SUM(isFavorite) AS favorites FROM tracks " +
            "WHERE available = 1 AND danceCode IS NOT NULL GROUP BY danceCode",
    )
    fun observeCounts(): Flow<List<DanceCount>>

    @Query("SELECT COUNT(*) FROM tracks WHERE available = 1 AND danceCode IS NULL")
    fun observeWithoutDance(): Flow<Int>

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)
}

@Database(entities = [TrackEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tracks(): TrackDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "dancepilot.db")
                .build()
                .also { instance = it }
        }
    }
}
