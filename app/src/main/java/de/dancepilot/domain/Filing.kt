package de.dancepilot.domain

/** The rules of a tidy music folder: "<dance folder>/Dance - Title - Artist.ext" with the dance in the genre tag. */
object Filing {
    /** True if the file's tag, folder or name does not follow the rules for [dance]. */
    fun needed(dance: DanceType, genre: String?, fileName: String, folders: List<String>): Boolean =
        DanceType.fromGenre(genre) != dance || folderDance(folders) != dance || !hasStandardName(dance, fileName)

    /** The dance of the nearest folder that is named after one. */
    fun folderDance(folders: List<String>): DanceType? = folders.firstNotNullOfOrNull { DanceType.fromName(it) }

    /** "Dance - Title - Artist"; the artist may be empty ("Rumba - Title - .mp3"). */
    fun hasStandardName(dance: DanceType, fileName: String): Boolean {
        val parts = fileName.substringBeforeLast('.').split(" - ", " -").map { it.trim() }
        return parts.size >= 3 && parts[1].isNotEmpty() && DanceType.fromGenre(parts[0]) == dance
    }

    /** Title and artist for the new name: what the tags say ([title], [artist]), the gaps filled from the file name. */
    fun titleAndArtist(fileName: String, title: String?, artist: String?): Pair<String, String> {
        val guess = TrackName.guess(fileName)
        // The library shows the bare file name for files without a title tag.
        val tagged = title?.takeIf { it.isNotBlank() && it != fileName.substringBeforeLast('.') }
        return when {
            tagged == null -> guess.title to (artist?.takeIf { it.isNotBlank() } ?: guess.artist)
            !artist.isNullOrBlank() -> tagged to artist
            // Only a name that agrees with the title tag is trusted for the artist.
            guess.title.equals(tagged, ignoreCase = true) -> tagged to guess.artist
            else -> tagged to ""
        }
    }
}
