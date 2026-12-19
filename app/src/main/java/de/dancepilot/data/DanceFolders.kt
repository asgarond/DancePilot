package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.TrackName
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The folders inside the music folder that are named after a dance, one per dance. */
class DanceFolders(private val context: Context) {
    /** Dance folders of a tree that was already walked. A dance with several folders gets the one with most files. */
    fun find(content: TreeContent): Map<DanceType, FolderEntry> =
        content.folders
            .mapNotNull { folder -> DanceType.fromName(folder.name)?.let { it to folder } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, folders) -> folders.maxWith(compareBy({ it.fileCount }, { -it.depth })) }

    /** Dances without a folder. Empty if the chosen folder is itself the folder of one dance. */
    fun missing(content: TreeContent): List<DanceType> {
        if (DanceType.fromName(content.folders.first().name) != null) return emptyList()
        return DanceType.entries - find(content).keys
    }

    /** Creates the missing dance folders beside the existing ones and returns the folder of every dance. */
    suspend fun ensure(treeUri: Uri): Map<DanceType, Uri> = lock.withLock {
        val content = MusicScanner.walk(context, treeUri)
        val found = find(content)
        val parent = found.values.mapNotNull { it.parentId }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: content.folders.first().id
        val ids = found.mapValues { it.value.id }.toMutableMap()
        for (dance in missing(content)) ids[dance] = create(treeUri, parent, dance)
        ids.mapValues { DocumentsContract.buildDocumentUriUsingTree(treeUri, it.value) }
    }

    /** The folder of one dance; all missing dance folders are created on the way. */
    suspend fun of(treeUri: Uri, dance: DanceType): Uri =
        ensure(treeUri)[dance]
            // The chosen folder is the folder of another dance.
            ?: DocumentsContract.buildDocumentUriUsingTree(treeUri, create(treeUri, DocumentsContract.getTreeDocumentId(treeUri), dance))

    private fun create(treeUri: Uri, parentId: String, dance: DanceType): String {
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
        val word = TrackName.defaultWord(dance)
        val created = DocumentsContract.createDocument(context.contentResolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, word)
            ?: throw IOException("Cannot create the folder $word")
        return DocumentsContract.getDocumentId(created)
    }

    private companion object {
        /** Two tasks at once must not create the same folder twice. */
        val lock = Mutex()
    }
}
