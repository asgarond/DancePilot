package de.dancepilot.data

import android.content.Context
import android.net.Uri
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.Filing
import de.dancepilot.domain.TrackName

/**
 * Files a title under another dance: the genre tag gets the new dance word and the file moves into the folder of that
 * dance; a name in the scheme "Dance - Title - Artist" gets the new dance word too.
 */
class TrackReassigner(context: Context) {
    private val dao = AppDatabase.get(context).tracks()
    private val folders = DanceFolders(context)
    private val mover = TrackMover(context)

    suspend fun reassign(treeUri: Uri, track: TrackEntity, dance: DanceType): TrackMover.Result {
        val word = mover.wordFor(dao.byDance(dance.code), dance)
        val extension = track.fileName.substringAfterLast('.', "mp3")
        val guess = TrackName.guess(track.fileName)
        val name = if (guess.dance != null) TrackName.build(word, guess.title, guess.artist, extension) else track.fileName
        val (title, artist) = Filing.titleAndArtist(track.fileName, track.title, track.artist)
        return mover.move(treeUri, track, dance, word, folders.of(treeUri, dance), name, title, artist.ifEmpty { null })
    }
}
