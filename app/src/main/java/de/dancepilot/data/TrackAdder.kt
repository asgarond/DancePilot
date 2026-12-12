package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.TrackName
import de.dancepilot.metadata.Id3Tags
import de.dancepilot.metadata.TagFile
import java.io.File
import java.io.IOException

/** A picked file waiting for its dance. [file] is a private copy, so the original is never changed. */
data class Candidate(
    val file: File,
    val originalName: String,
    val title: String,
    val artist: String,
    /** The dance the tags or the file name already name, if any. */
    val suggestion: DanceType?,
)

/**
 * Brings new files into the music folder: copied into the folder of their dance, named
 * "Dance - Title - Artist" and tagged like the others.
 */
class TrackAdder(private val context: Context, private val db: AppDatabase) {
    private val dao = db.tracks()
    private val staging = File(context.cacheDir, "import")

    /** Copies a picked file into the cache and finds out title and artist. Blocking. */
    fun stage(source: Uri): Candidate {
        val name = displayName(source) ?: throw IOException("File without a name")
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in MusicScanner.supportedExtensions) throw IOException("Unsupported format: $name")
        staging.mkdirs()
        val copy = File.createTempFile("track", ".$extension", staging)
        context.contentResolver.openInputStream(source)?.use { input -> copy.outputStream().use(input::copyTo) }
            ?: throw IOException("Cannot open $name")
        // Tags come first; whatever they lack is taken from the file name.
        val tags = runCatching { TagFile.read(copy) }.getOrDefault(Id3Tags())
        val guess = TrackName.guess(name)
        return Candidate(
            file = copy,
            originalName = name,
            title = tags.title ?: guess.title,
            artist = tags.artist ?: guess.artist,
            suggestion = DanceType.fromGenre(tags.genre) ?: guess.dance,
        )
    }

    /** Writes the candidate into the music folder and the library. Returns the new file name. */
    suspend fun store(treeUri: Uri, candidate: Candidate, dance: DanceType, title: String, artist: String): String {
        val existing = dao.byDance(dance.code)
        // The word the library already uses for this dance, for example "Walzer" for the Viennese Waltz.
        val word = wordFor(existing, dance)
        val fileName = TrackName.build(word, title, artist, candidate.file.extension)

        val tagged = File(staging, "tagged.${candidate.file.extension}")
        candidate.file.copyTo(tagged, overwrite = true)
        try {
            TagFile.write(tagged, title.trim(), artist.trim(), ALBUM, word)
            val folder = folderFor(treeUri, existing, word)
            // The neutral type keeps the provider from changing the extension.
            val created = DocumentsContract.createDocument(context.contentResolver, folder, "application/octet-stream", fileName)
                ?: throw IOException("Cannot create $fileName")
            try {
                context.contentResolver.openOutputStream(created)?.use { output -> tagged.inputStream().use { it.copyTo(output) } }
                    ?: throw IOException("Cannot write $fileName")
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
                throw e
            }
            return addToLibrary(treeUri, created, dance, word, title.trim(), artist.trim())
        } finally {
            tagged.delete()
        }
    }

    fun discard(candidate: Candidate) {
        candidate.file.delete()
    }

    /** Where this dance's titles already are; otherwise a folder named after the dance, created if needed. */
    internal fun folderFor(treeUri: Uri, existing: List<TrackEntity>, word: String): Uri {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val usual = existing
            .mapNotNull { runCatching { DocumentsContract.getDocumentId(Uri.parse(it.uri)) }.getOrNull() }
            // Only entries below the folder that is chosen now.
            .filter { it.startsWith(rootId) }
            .map { it.substringBeforeLast('/') }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }?.key
        if (usual != null) return DocumentsContract.buildDocumentUriUsingTree(treeUri, usual)

        val root = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId)
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        context.contentResolver.query(children, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1).equals(word, ignoreCase = true)) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, c.getString(0))
                }
            }
        }
        return DocumentsContract.createDocument(context.contentResolver, root, DocumentsContract.Document.MIME_TYPE_DIR, word)
            ?: throw IOException("Cannot create the folder $word")
    }

    /** The word the library already uses for this dance (e.g. "Walzer"), or the default one. */
    internal fun wordFor(existing: List<TrackEntity>, dance: DanceType): String =
        existing.mapNotNull { it.genreRaw }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: TrackName.defaultWord(dance)

    private suspend fun addToLibrary(
        treeUri: Uri,
        created: Uri,
        dance: DanceType,
        word: String,
        title: String,
        artist: String,
    ): String {
        // The same form of address the folder scan uses, so a later scan recognises the file.
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getDocumentId(created))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val (name, size, modified) = context.contentResolver.query(uri, columns, null, null, null)?.use { c ->
            if (c.moveToFirst()) Triple(c.getString(0), c.getLong(1), c.getLong(2)) else null
        } ?: throw IOException("The new file cannot be found")
        val before = dao.byUri(uri.toString())
        val track = TrackEntity(
            id = before?.id ?: 0,
            uri = uri.toString(),
            fileName = name,
            title = title,
            artist = artist.ifEmpty { null },
            album = ALBUM,
            danceCode = dance.code,
            genreRaw = word,
            bpmTag = null,
            sizeBytes = size,
            modifiedMs = modified,
        )
        if (before == null) dao.insert(track) else dao.update(track)
        return name
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    private companion object {
        const val ALBUM = "Tanzmusik"
    }
}
