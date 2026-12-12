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
import kotlinx.coroutines.withContext

/**
 * Files a title under another dance: the genre tag gets the new dance word and the file moves into the folder of that
 * dance; a name in the scheme "Dance - Title - Artist" gets the new dance word too. The database row keeps its id, so
 * favourite, saved tempo and places in playlists stay.
 *
 * The new file is written completely before the old one is deleted, so a failure never loses the music.
 */
class TrackReassigner(private val context: Context) {
    private val dao = AppDatabase.get(context).tracks()
    private val adder = TrackAdder(context, AppDatabase.get(context))

    /** What happened; [oldKept] is true if the old file could not be deleted and is still there. */
    data class Result(val track: TrackEntity, val word: String, val oldKept: Boolean)

    suspend fun reassign(treeUri: Uri, track: TrackEntity, dance: DanceType): Result = withContext(Dispatchers.IO) {
        val existing = dao.byDance(dance.code)
        val word = adder.wordFor(existing, dance)
        val extension = track.fileName.substringAfterLast('.', "mp3")
        val staging = File(context.cacheDir, "reassign").apply { mkdirs() }
        val copy = File(staging, "track.$extension")
        try {
            val source = Uri.parse(track.uri)
            context.contentResolver.openInputStream(source)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
                ?: throw IOException("Cannot read ${track.fileName}")
            TagFile.writeGenre(copy, word)

            val guess = TrackName.guess(track.fileName)
            val name = if (guess.dance != null) TrackName.build(word, guess.title, guess.artist, extension) else track.fileName
            val folder = adder.folderFor(treeUri, existing, word)
            val created = DocumentsContract.createDocument(context.contentResolver, folder, "application/octet-stream", name)
                ?: throw IOException("Cannot create $name")
            try {
                context.contentResolver.openOutputStream(created)?.use { out -> copy.inputStream().use { it.copyTo(out) } }
                    ?: throw IOException("Cannot write $name")
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
                throw e
            }

            // The same form of address the folder scan uses, so a later scan finds this row again.
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getDocumentId(created))
            val columns = arrayOf(
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            val (fileName, size, modified) = context.contentResolver.query(uri, columns, null, null, null)?.use { c ->
                if (c.moveToFirst()) Triple(c.getString(0), c.getLong(1), c.getLong(2)) else null
            } ?: throw IOException("The new file cannot be found")

            // A tempo measured in the old dance's range may be off by half or double in the new one: measure again.
            val measured = track.bpmBase?.takeIf { it in tempoRange(dance) }
            val moved = track.copy(
                uri = uri.toString(),
                fileName = fileName,
                danceCode = dance.code,
                genreRaw = word,
                sizeBytes = size,
                modifiedMs = modified,
                available = true,
                bpmBase = measured,
            )
            dao.update(moved)
            val deleted = runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(track.uri)) }
                .getOrDefault(false)
            Result(moved, word, oldKept = !deleted)
        } finally {
            copy.delete()
        }
    }
}
