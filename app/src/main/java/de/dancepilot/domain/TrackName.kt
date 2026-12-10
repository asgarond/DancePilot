package de.dancepilot.domain

/** Title and artist as far as a file name tells them. */
data class NameGuess(val title: String, val artist: String, val dance: DanceType?)

/**
 * File names of the music folder follow "Dance - Title - Artist", for example "Walzer - Perfect - Ed Sheeran.mp3".
 * Downloads usually look like "Artist - Title".
 */
object TrackName {
    /** The word used for the dance in folder names, file names and the genre tag, if the library has none yet. */
    fun defaultWord(dance: DanceType): String = when (dance) {
        DanceType.SWZ -> "Slow Waltz"
        DanceType.TGO -> "Tango"
        DanceType.VWZ -> "Walzer"
        DanceType.SLF -> "Slow Fox"
        DanceType.QST -> "Quickstep"
        DanceType.PAD -> "Paso Doble"
        DanceType.SBA -> "Samba"
        DanceType.CHA -> "ChaCha"
        DanceType.RBA -> "Rumba"
        DanceType.JVE -> "Jive"
        DanceType.MBO -> "Mambo"
        DanceType.BCT -> "Bachata"
    }

    fun guess(fileName: String): NameGuess {
        val base = fileName.substringBeforeLast('.')
            .replace('_', ' ')
            // Remarks that video downloads carry: "(Official Video)", "[Lyrics]" and the like.
            .replace(Regex("[(\\[][^)\\]]*(official|lyric|video|audio|visualizer)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE), " ")
            // A leading track number: "01 ", "01. ", "01 - ".
            .replace(Regex("^\\s*\\d{1,3}\\s*[.\\-)]\\s+|^\\s*0\\d\\s+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val parts = base.split(Regex(" [-–—](?: |$)")).map { it.trim() }
        val dance = DanceType.fromGenre(parts.first())
        return when {
            dance != null && parts.size >= 2 -> NameGuess(parts[1], parts.drop(2).joinToString(" - ").trim(), dance)
            parts.size >= 2 -> NameGuess(parts.drop(1).joinToString(" - ").trim(), parts[0], null)
            else -> NameGuess(base, "", null)
        }
    }

    /** "Dance - Title - Artist.ext", without characters an SD card does not allow. */
    fun build(danceWord: String, title: String, artist: String, extension: String): String {
        fun clean(text: String) = text.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), " ").replace(Regex(" +"), " ").trim()
        val base = "${clean(danceWord)} - ${clean(title)} - ${clean(artist)}".take(150)
        return "$base.${extension.lowercase()}"
    }
}
