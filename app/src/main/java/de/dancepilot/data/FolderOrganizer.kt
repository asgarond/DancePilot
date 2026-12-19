package de.dancepilot.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.Filing
import de.dancepilot.domain.TrackName
import kotlinx.coroutines.CancellationException

/** What tidying the music folder would change. */
data class OrganizePlan(val files: List<Item>, val newFolders: List<DanceType>) {
    /** [stayIn] is the document id of the file's folder if that already belongs to the dance. */
    data class Item(val trackId: Long, val stayIn: String?)

    val isEmpty get() = files.isEmpty() && newFolders.isEmpty()
}

data class OrganizeResult(val moved: Int, val failed: Int)

/**
 * Tidies a newly chosen music folder: one folder per dance, every recognised title in the folder of its dance, named
 * "Dance - Title - Artist" and with the dance in its genre tag. Titles without a recognised dance are not touched.
 */
class FolderOrganizer(private val context: Context) {
    private val dao = AppDatabase.get(context).tracks()
    private val folders = DanceFolders(context)
    private val mover = TrackMover(context)

    /** Only looks; call after the folder was read into the library. */
    suspend fun plan(treeUri: Uri): OrganizePlan {
        val content = MusicScanner.walk(context, treeUri)
        val items = content.files.mapNotNull { file ->
            val track = dao.byUri(file.uri.toString()) ?: return@mapNotNull null
            val dance = DanceType.fromCode(track.danceCode) ?: return@mapNotNull null
            if (!Filing.needed(dance, track.genreRaw, file.name, file.folders)) return@mapNotNull null
            OrganizePlan.Item(track.id, file.folderId.takeIf { Filing.folderDance(file.folders) == dance })
        }
        return OrganizePlan(items, folders.missing(content))
    }

    /** [onMoved] gets the id of each title whose file is now at another place. A file that fails stays as it was. */
    suspend fun run(
        treeUri: Uri,
        plan: OrganizePlan,
        onProgress: (done: Int, total: Int) -> Unit,
        onMoved: suspend (Long) -> Unit,
    ): OrganizeResult {
        val target = folders.ensure(treeUri)
        var moved = 0
        var failed = 0
        plan.files.forEachIndexed { index, (id, stayIn) ->
            onProgress(index, plan.files.size)
            val track = dao.byId(id)
            val dance = DanceType.fromCode(track?.danceCode)
            if (track == null || dance == null) return@forEachIndexed
            try {
                val folder = stayIn?.let { DocumentsContract.buildDocumentUriUsingTree(treeUri, it) }
                    ?: target[dance] ?: folders.of(treeUri, dance)
                val word = mover.wordFor(dao.byDance(dance.code), dance)
                // A genre that names the dance already stays as the user wrote it.
                val genre = track.genreRaw?.takeIf { DanceType.fromGenre(it) == dance } ?: word
                val (title, artist) = Filing.titleAndArtist(track.fileName, track.title, track.artist)
                val extension = track.fileName.substringAfterLast('.', "mp3")
                val name = if (Filing.hasStandardName(dance, track.fileName)) {
                    track.fileName
                } else {
                    TrackName.build(word, title, artist, extension)
                }
                mover.move(treeUri, track, dance, genre, folder, name, title, artist.ifEmpty { null })
                moved++
                onMoved(id)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("DancePilot", "Cannot file ${track.fileName}", e)
                failed++
            }
        }
        onProgress(plan.files.size, plan.files.size)
        return OrganizeResult(moved, failed)
    }
}
