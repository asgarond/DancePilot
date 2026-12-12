package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** What the app knows about the chosen music folder. */
data class FolderInfo(
    val displayPath: String,
    val canRead: Boolean,
    val canWrite: Boolean,
)

object MusicFolder {
    /** Readable path from the tree id (for example `primary:Music/Tanz`) plus the access we still hold. */
    fun describe(context: Context, uriString: String): FolderInfo {
        val uri = Uri.parse(uriString)
        val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        val volume = id.substringBefore(':')
        val path = id.substringAfter(':', "")
        val root = if (volume == "primary") "Interner Speicher" else "SD-Karte ($volume)"
        val display = if (path.isEmpty()) root else "$root/$path"
        val permission = context.contentResolver.persistedUriPermissions.firstOrNull { it.uri == uri }
        return FolderInfo(display, permission?.isReadPermission == true, permission?.isWritePermission == true)
    }
}
