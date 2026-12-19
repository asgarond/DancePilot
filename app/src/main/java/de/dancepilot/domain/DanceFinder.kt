package de.dancepilot.domain

/** Where the dance of a file was found. */
enum class DanceSource { TAG, FILE_NAME, FOLDER }

data class FoundDance(val dance: DanceType, val source: DanceSource)

/**
 * Which dance a music file belongs to. The genre tag wins. Not everybody can edit tags, so a file without a dance there
 * is filed by its name ("Rumba - Title - Artist.mp3") and then by the folder it lies in ("Rumba/Title.mp3").
 */
object DanceFinder {
    /** @param folders names of the folders above the file, the nearest first */
    fun find(genre: String?, fileName: String, folders: List<String>): FoundDance? {
        DanceType.fromGenre(genre)?.let { return FoundDance(it, DanceSource.TAG) }
        TrackName.guess(fileName).dance?.let { return FoundDance(it, DanceSource.FILE_NAME) }
        return folders.firstNotNullOfOrNull { DanceType.fromName(it) }?.let { FoundDance(it, DanceSource.FOLDER) }
    }
}
