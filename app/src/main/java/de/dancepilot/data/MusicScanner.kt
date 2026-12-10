package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** One MP3 file found in the tree. */
data class FileEntry(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
)

/** What walking the tree found. [otherAudioCount] counts audio in other formats (m4a, opus, ogg, ...), not supported yet. */
data class TreeContent(
    val mp3Files: List<FileEntry>,
    val folderCount: Int,
    val otherAudioCount: Int,
)

/**
 * Walks the chosen tree URI and all sub folders (specification 3.1) through the Storage Access Framework.
 * It collects the MP3 files without opening them; tags are read in a second step.
 */
object MusicScanner {
    private val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

    private val otherAudioExtensions = setOf("m4a", "opus", "ogg", "oga", "flac", "wav", "aac", "wma", "mp2", "mpga")

    /**
     * Only the file extension counts. The MIME type is not reliable: Android maps m4a, mp2 and mpga to
     * "audio/mpeg" as well, which would count them as MP3.
     */
    fun isMp3(name: String?): Boolean = name != null && name.endsWith(".mp3", ignoreCase = true)

    fun isOtherAudio(name: String?): Boolean =
        name != null && name.substringAfterLast('.', "").lowercase() in otherAudioExtensions

    /** Blocking; call from a background dispatcher. [onProgress] gets the running counts. */
    fun walk(context: Context, treeUri: Uri, onProgress: (files: Int, folders: Int) -> Unit = { _, _ -> }): TreeContent {
        val resolver = context.contentResolver
        val pending = ArrayDeque<String>()
        pending.addLast(DocumentsContract.getTreeDocumentId(treeUri))
        val files = ArrayList<FileEntry>()
        var other = 0
        var folders = 0
        while (pending.isNotEmpty()) {
            val dirId = pending.removeLast()
            folders++
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
            resolver.query(children, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        pending.addLast(id)
                    } else if (isMp3(name)) {
                        files.add(
                            FileEntry(
                                uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                                name = name,
                                sizeBytes = if (c.isNull(3)) 0L else c.getLong(3),
                                modifiedMs = if (c.isNull(4)) 0L else c.getLong(4),
                            ),
                        )
                    } else if (isOtherAudio(name)) {
                        other++
                    }
                }
            }
            onProgress(files.size, folders)
        }
        return TreeContent(files, folders, other)
    }
}
