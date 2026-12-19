package de.dancepilot.data

import android.content.Context
import androidx.room.AutoMigration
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
    /** Tempo the app measured in the audio, for files without a usable BPM tag. */
    val bpmBase: Double? = null,
    /** Tempo the user saved for this track; it is applied every time the track plays. */
    val bpmSaved: Int? = null,
) {
    /** Tempo of the recording itself. */
    val originalBpm: Double? get() = bpmTag?.takeIf { it in 40.0..260.0 } ?: bpmBase

    /** Playing speed that turns the recording's tempo into the saved one. */
    val playSpeed: Float
        get() = bpmSaved?.let { speedFor(it) } ?: 1f

    /** Playing speed for [bpm]; 1 while the recording's own tempo is unknown. */
    fun speedFor(bpm: Int): Float = originalBpm?.let { (bpm / it).toFloat().coerceIn(0.5f, 2f) } ?: 1f
}

data class SavedTempo(
    val id: Long,
    val bpmSaved: Int,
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

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun byId(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id = :id")
    fun observeById(id: Long): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    fun observeByIds(ids: List<Long>): Flow<List<TrackEntity>>

    @Query("SELECT id, bpmSaved FROM tracks WHERE bpmSaved IS NOT NULL")
    fun observeSavedTempos(): Flow<List<SavedTempo>>

    @Query("UPDATE tracks SET bpmBase = :bpm WHERE id = :id")
    suspend fun setBpmBase(id: Long, bpm: Double)

    @Query("UPDATE tracks SET bpmSaved = :bpm WHERE id = :id")
    suspend fun setBpmSaved(id: Long, bpm: Int)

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

    @Query("SELECT * FROM tracks WHERE danceCode = :code AND available = 1")
    suspend fun byDance(code: String): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE danceCode = :code AND available = 1 AND isFavorite = 1")
    suspend fun favoritesByDance(code: String): List<TrackEntity>

    @Query(
        "SELECT danceCode AS danceCode, COUNT(*) AS total, SUM(isFavorite) AS favorites FROM tracks " +
            "WHERE available = 1 AND danceCode IS NOT NULL GROUP BY danceCode",
    )
    fun observeCounts(): Flow<List<DanceCount>>

    @Query("SELECT COUNT(*) FROM tracks WHERE available = 1 AND danceCode IS NULL")
    fun observeWithoutDance(): Flow<Int>

    /** Titles that carry something of the user's: a favourite flag, a saved tempo, or a place in a playlist. */
    @Query("SELECT * FROM tracks WHERE isFavorite = 1 OR bpmSaved IS NOT NULL OR id IN (:playlistIds)")
    suspend fun forExport(playlistIds: List<Long>): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE available = 1")
    suspend fun allAvailable(): List<TrackEntity>

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)
}

@Database(
    entities = [TrackEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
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
