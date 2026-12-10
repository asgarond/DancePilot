package de.dancepilot.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import de.dancepilot.domain.DanceType
import de.dancepilot.metadata.Id3Reader
import de.dancepilot.metadata.Id3Tags

/** Summary of one import run. */
data class LibraryResult(
    val mp3Count: Int,
    val folderCount: Int,
    val otherAudioCount: Int,
    /** MP3 files whose genre tag names a dance. */
    val withDance: Int,
    /** MP3 files without a recognised dance: kept in the database but ignored in the lists. */
    val withoutDance: Int,
    /** Files whose tag could not be read at all. */
    val tagErrors: Int,
)

/**
 * Reads the music tree into the database. Files whose size and modification time are unchanged are not
 * opened again. A re-scan updates file facts but keeps the user's data (favourites, saved tempo). Files that are gone are
 * marked missing, not deleted.
 */
class LibraryImporter(private val context: Context, private val db: AppDatabase) {
    private val dao = db.tracks()

    /** Blocking walk plus tag reading; call from a background dispatcher. */
    suspend fun import(
        treeUri: Uri,
        onWalk: (files: Int, folders: Int) -> Unit,
        onTags: (done: Int, total: Int) -> Unit,
    ): LibraryResult {
        val content = MusicScanner.walk(context, treeUri, onWalk)
        val scanId = System.currentTimeMillis()
        var withDance = 0
        var withoutDance = 0
        var tagErrors = 0
        val total = content.mp3Files.size
        content.mp3Files.chunked(BATCH).forEachIndexed { batchIndex, batch ->
            db.withTransaction {
                for (file in batch) {
                    val result = upsert(file, scanId)
                    if (result.hasDance) withDance++ else withoutDance++
                    if (result.tagError) tagErrors++
                }
            }
            onTags(minOf((batchIndex + 1) * BATCH, total), total)
        }
        dao.finishScan(scanId)
        return LibraryResult(total, content.folderCount, content.otherAudioCount, withDance, withoutDance, tagErrors)
    }

    private class Upsert(val hasDance: Boolean, val tagError: Boolean)

    private suspend fun upsert(file: FileEntry, scanId: Long): Upsert {
        val key = file.uri.toString()
        val existing = dao.byUri(key)
        if (existing != null && existing.sizeBytes == file.sizeBytes && existing.modifiedMs == file.modifiedMs) {
            // The app may know more dances than at the last scan, so the stored genre is matched again.
            val code = DanceType.fromGenre(existing.genreRaw)?.code
            if (code != existing.danceCode) dao.update(existing.copy(danceCode = code))
            dao.markSeen(existing.id, scanId)
            return Upsert(code != null, tagError = false)
        }
        var tagError = false
        val tags = try {
            context.contentResolver.openInputStream(file.uri)?.buffered()?.use { Id3Reader.read(it) } ?: Id3Tags()
        } catch (e: Exception) {
            tagError = true
            Id3Tags()
        }
        val dance = DanceType.fromGenre(tags.genre)
        val track = TrackEntity(
            id = existing?.id ?: 0,
            uri = key,
            fileName = file.name,
            title = tags.title ?: file.name.substringBeforeLast('.'),
            artist = tags.artist,
            album = tags.album,
            danceCode = dance?.code,
            genreRaw = tags.genre,
            bpmTag = tags.bpm,
            sizeBytes = file.sizeBytes,
            modifiedMs = file.modifiedMs,
            isFavorite = existing?.isFavorite ?: false,
            available = true,
            seenInScan = scanId,
            bpmBase = existing?.bpmBase,
            bpmSaved = existing?.bpmSaved,
        )
        if (existing == null) dao.insert(track) else dao.update(track)
        return Upsert(dance != null, tagError)
    }

    private companion object {
        const val BATCH = 40
    }
}
