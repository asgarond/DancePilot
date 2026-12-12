package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import de.dancepilot.R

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
        // "downloads" is the Downloads root the picker offers (Android 9 shows only that); "raw" its files.
        val root = when (volume) {
            "primary" -> context.getString(R.string.folder_internal)
            "downloads", "raw" -> context.getString(R.string.folder_downloads)
            else -> context.getString(R.string.folder_sd_card, volume)
        }
        val display = if (path.isEmpty()) root else "$root/$path"
        val permission = context.contentResolver.persistedUriPermissions.firstOrNull { it.uri == uri }
        return FolderInfo(display, permission?.isReadPermission == true, permission?.isWritePermission == true)
    }
}
