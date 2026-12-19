package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** One music file found in the tree. */
data class FileEntry(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    /** Names of the folders above the file up to the chosen one, the nearest first. */
    val folders: List<String>,
    /** Document id of the folder the file lies in. */
    val folderId: String,
)

/** One folder of the tree; [depth] 0 and no [parentId] is the chosen one. [fileCount] counts the music files directly in it. */
data class FolderEntry(val id: String, val name: String, val parentId: String?, val depth: Int, val fileCount: Int)

/** What walking the tree found. The chosen folder comes first in [folders]. [otherAudioCount] counts audio in formats the app does not support (opus, wma, ...). */
data class TreeContent(
    val files: List<FileEntry>,
    val folders: List<FolderEntry>,
    val otherAudioCount: Int,
) {
    val folderCount get() = folders.size
}

/**
 * Walks the chosen tree URI and all sub folders (specification 3.1) through the Storage Access Framework.
 * It collects the music files without opening them; tags are read in a second step.
 */
object MusicScanner {
    private val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

    val supportedExtensions = setOf("mp3", "ogg", "flac", "wav", "m4a")

    private val otherAudioExtensions = setOf("opus", "oga", "aac", "wma", "mp2", "mpga")

    private fun extensionOf(name: String) = name.substringAfterLast('.', "").lowercase()

    /**
     * Only the file extension counts. The MIME type is not reliable: Android maps m4a, mp2 and mpga to
     * "audio/mpeg" as well.
     */
    fun isSupported(name: String): Boolean = extensionOf(name) in supportedExtensions

    fun isOtherAudio(name: String): Boolean = extensionOf(name) in otherAudioExtensions

    /** Blocking; call from a background dispatcher. [onProgress] gets the running counts. */
    fun walk(context: Context, treeUri: Uri, onProgress: (files: Int, folders: Int) -> Unit = { _, _ -> }): TreeContent {
        val resolver = context.contentResolver
        // Folder id with the names from this folder up to the chosen one.
        val pending = ArrayDeque<Triple<String, String?, List<String>>>()
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        pending.addLast(Triple(rootId, null, listOf(rootId.substringAfterLast(':').substringAfterLast('/'))))
        val files = ArrayList<FileEntry>()
        var other = 0
        val folders = ArrayList<FolderEntry>()
        while (pending.isNotEmpty()) {
            val (dirId, parentId, path) = pending.removeLast()
            val before = files.size
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
            resolver.query(children, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        pending.addLast(Triple(id, dirId, listOf(name) + path))
                    } else if (isSupported(name)) {
                        files.add(
                            FileEntry(
                                uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                                name = name,
                                sizeBytes = if (c.isNull(3)) 0L else c.getLong(3),
                                modifiedMs = if (c.isNull(4)) 0L else c.getLong(4),
                                folders = path,
                                folderId = dirId,
                            ),
                        )
                    } else if (isOtherAudio(name)) {
                        other++
                    }
                }
            }
            folders.add(FolderEntry(dirId, path.first(), parentId, path.size - 1, files.size - before))
            onProgress(files.size, folders.size)
        }
        return TreeContent(files, folders, other)
    }
}
