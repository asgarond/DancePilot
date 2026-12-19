package de.dancepilot.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import de.dancepilot.domain.DanceFinder
import de.dancepilot.domain.DanceSource
import de.dancepilot.domain.TrackName
import de.dancepilot.metadata.Id3Reader
import de.dancepilot.metadata.Id3Tags
import de.dancepilot.metadata.TagFile
import java.io.File

/** Summary of one import run. */
data class LibraryResult(
    val mp3Count: Int,
    val folderCount: Int,
    val otherAudioCount: Int,
    /** Files whose genre tag names a dance. */
    val byTag: Int,
    /** Files without a dance in the tag, filed by their name. */
    val byFileName: Int,
    /** Files without a dance in tag and name, filed by their folder. */
    val byFolder: Int,
    /** Files without a recognised dance: kept in the database but ignored in the lists. */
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
        val found = mutableMapOf<DanceSource?, Int>()
        var tagErrors = 0
        val total = content.files.size
        content.files.chunked(BATCH).forEachIndexed { batchIndex, batch ->
            db.withTransaction {
                for (file in batch) {
                    val result = upsert(file, scanId)
                    found.merge(result.source, 1, Int::plus)
                    if (result.tagError) tagErrors++
                }
            }
            onTags(minOf((batchIndex + 1) * BATCH, total), total)
        }
        dao.finishScan(scanId)
        return LibraryResult(
            mp3Count = total,
            folderCount = content.folderCount,
            otherAudioCount = content.otherAudioCount,
            byTag = found[DanceSource.TAG] ?: 0,
            byFileName = found[DanceSource.FILE_NAME] ?: 0,
            byFolder = found[DanceSource.FOLDER] ?: 0,
            withoutDance = found[null] ?: 0,
            tagErrors = tagErrors,
        )
    }

    /** [source] is null if no dance was found. */
    private class Upsert(val source: DanceSource?, val tagError: Boolean)

    private suspend fun upsert(file: FileEntry, scanId: Long): Upsert {
        val key = file.uri.toString()
        val existing = dao.byUri(key)
        if (existing != null && existing.sizeBytes == file.sizeBytes && existing.modifiedMs == file.modifiedMs) {
            // The app may recognise more than at the last scan, so the dance is looked up again.
            val found = DanceFinder.find(existing.genreRaw, file.name, file.folders)
            if (found?.dance?.code != existing.danceCode) {
                val untitled = existing.title == file.name.substringBeforeLast('.')
                val guess = TrackName.guess(file.name)
                dao.update(
                    existing.copy(
                        danceCode = found?.dance?.code,
                        title = if (untitled) guess.title else existing.title,
                        artist = existing.artist ?: guess.artist.ifEmpty { null }.takeIf { untitled },
                    ),
                )
            }
            dao.markSeen(existing.id, scanId)
            return Upsert(found?.source, tagError = false)
        }
        var tagError = false
        val tags = try {
            readTags(file)
        } catch (e: Exception) {
            tagError = true
            Id3Tags()
        }
        val found = DanceFinder.find(tags.genre, file.name, file.folders)
        // Without a title tag the file name tells title and artist, unless the tag alone was enough to file it.
        val guess = TrackName.guess(file.name).takeIf { tags.title == null && found != null && found.source != DanceSource.TAG }
        val track = TrackEntity(
            id = existing?.id ?: 0,
            uri = key,
            fileName = file.name,
            title = tags.title ?: guess?.title ?: file.name.substringBeforeLast('.'),
            artist = tags.artist ?: guess?.artist?.ifEmpty { null },
            album = tags.album,
            danceCode = found?.dance?.code,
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
        return Upsert(found?.source, tagError)
    }

    /** MP3 tags are read straight from the stream; the other formats need a temporary copy for the tag library. */
    private fun readTags(file: FileEntry): Id3Tags {
        val extension = file.name.substringAfterLast('.').lowercase()
        val input = context.contentResolver.openInputStream(file.uri) ?: return Id3Tags()
        if (extension == "mp3") return input.buffered().use { Id3Reader.read(it) }
        val copy = File.createTempFile("scan", ".$extension", context.cacheDir)
        try {
            input.use { source -> copy.outputStream().use(source::copyTo) }
            return TagFile.read(copy)
        } finally {
            copy.delete()
        }
    }

    private companion object {
        const val BATCH = 40
    }
}
