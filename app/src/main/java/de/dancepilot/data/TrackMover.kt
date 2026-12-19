package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.TrackName
import de.dancepilot.domain.tempoRange
import de.dancepilot.metadata.TagFile
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Puts a title's file into the folder of its dance, with the dance in the genre tag. The database row keeps its id, so
 * favourite, saved tempo and places in playlists stay.
 *
 * The new file is written completely before the old one is deleted, so a failure never loses the music.
 */
class TrackMover(private val context: Context) {
    private val dao = AppDatabase.get(context).tracks()
    private val resolver = context.contentResolver

    /** [oldKept] is true if the old file could not be deleted and is still there. */
    data class Result(val track: TrackEntity, val oldKept: Boolean)

    /** The word the library already uses for this dance (e.g. "Walzer"), or the default one. */
    fun wordFor(existing: List<TrackEntity>, dance: DanceType): String =
        // Titles filed by name or folder may carry any other genre ("Pop"), which must not be written into files.
        existing.mapNotNull { it.genreRaw }.filter { DanceType.fromGenre(it) == dance }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: TrackName.defaultWord(dance)

    /** [title] and [artist] go into the library, and into the tags where those are empty. */
    suspend fun move(
        treeUri: Uri,
        track: TrackEntity,
        dance: DanceType,
        genre: String,
        folder: Uri,
        name: String,
        title: String,
        artist: String?,
    ): Result = withContext(Dispatchers.IO + NonCancellable) {
        val staging = File(context.cacheDir, "move").apply { mkdirs() }
        val copy = File(staging, "track.${track.fileName.substringAfterLast('.', "mp3")}")
        try {
            val source = Uri.parse(track.uri)
            resolver.openInputStream(source)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
                ?: throw IOException("Cannot read ${track.fileName}")
            TagFile.writeDance(copy, genre, title, artist)

            val created = DocumentsContract.createDocument(resolver, folder, "application/octet-stream", name)
                ?: throw IOException("Cannot create $name")
            val place = try {
                resolver.openOutputStream(created)?.use { out -> copy.inputStream().use { it.copyTo(out) } }
                    ?: throw IOException("Cannot write $name")
                val place = place(treeUri, created)
                if (place.size != copy.length()) throw IOException("$name is incomplete")
                place
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(resolver, created) }
                throw e
            }

            // A tempo measured in the old dance's range may be off by half or double in the new one: measure again.
            val measured = track.bpmBase?.takeIf { it in tempoRange(dance) }
            var moved = track.copy(
                uri = place.uri.toString(),
                fileName = place.name,
                title = title,
                artist = artist,
                danceCode = dance.code,
                genreRaw = genre,
                sizeBytes = place.size,
                modifiedMs = place.modified,
                available = true,
                bpmBase = measured,
            )
            dao.update(moved)
            val deleted = runCatching { DocumentsContract.deleteDocument(resolver, source) }.getOrDefault(false)
            // Same folder and name as before: the new file had to take a name like "x (1).mp3" until the old one was gone.
            if (deleted && place.name != name) {
                runCatching { DocumentsContract.renameDocument(resolver, place.uri, name) }.getOrNull()?.let { renamed ->
                    val now = place(treeUri, renamed)
                    moved = moved.copy(uri = now.uri.toString(), fileName = now.name, sizeBytes = now.size, modifiedMs = now.modified)
                    dao.update(moved)
                }
            }
            Result(moved, oldKept = !deleted)
        } finally {
            copy.delete()
        }
    }

    private class Place(val uri: Uri, val name: String, val size: Long, val modified: Long)

    private fun place(treeUri: Uri, document: Uri): Place {
        // The same form of address the folder scan uses, so a later scan finds this row again.
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getDocumentId(document))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        return resolver.query(uri, columns, null, null, null)?.use { c ->
            if (c.moveToFirst()) Place(uri, c.getString(0), c.getLong(1), c.getLong(2)) else null
        } ?: throw IOException("The new file cannot be found")
    }
}
