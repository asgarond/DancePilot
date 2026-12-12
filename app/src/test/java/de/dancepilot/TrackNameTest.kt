package de.dancepilot

import de.dancepilot.domain.DanceType
import de.dancepilot.domain.NameGuess
import de.dancepilot.domain.TrackName
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackNameTest {
    @Test
    fun readsTheLibraryScheme() {
        assertEquals(NameGuess("Perfect", "Ed Sheeran", DanceType.VWZ), TrackName.guess("Walzer - Perfect - Ed Sheeran.mp3"))
        assertEquals(NameGuess("The one", "", DanceType.SWZ), TrackName.guess("Slow Waltz - The one - .mp3"))
    }

    @Test
    fun readsDownloadsAsArtistThenTitle() {
        assertEquals(NameGuess("King of the road", "Roger Miller", null), TrackName.guess("Roger Miller - King of the road.mp3"))
        assertEquals(NameGuess("Volare", "Gipsy Kings", null), TrackName.guess("03 - Gipsy_Kings - Volare (Official Video).ogg"))
        assertEquals(NameGuess("Waterloo", "Abba", null), TrackName.guess("07. Abba – Waterloo [Lyrics].wav"))
    }

    @Test
    fun aNameWithoutSeparatorIsTheTitle() {
        assertEquals(NameGuess("Sway", "", null), TrackName.guess("Sway.m4a"))
        assertEquals(NameGuess("99 Luftballons", "", null), TrackName.guess("99 Luftballons.mp3"))
    }

    @Test
    fun buildsNamesTheSdCardAccepts() {
        assertEquals("Walzer - Perfect - Ed Sheeran.mp3", TrackName.build("Walzer", "Perfect", "Ed Sheeran", "MP3"))
        assertEquals("Jive - What Now - AC DC.ogg", TrackName.build("Jive", "What? Now", "AC/DC", "ogg"))
        assertEquals("Rumba - A Whole New World - .mp3", TrackName.build("Rumba", "A Whole New World", "", "mp3"))
    }
}
