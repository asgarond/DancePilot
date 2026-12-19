package de.dancepilot

import de.dancepilot.domain.DanceType
import de.dancepilot.domain.Filing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilingTest {
    @Test
    fun tidyFilesAreLeftAlone() {
        assertFalse(Filing.needed(DanceType.RBA, "Rumba", "Rumba - Perfect - Ed Sheeran.mp3", listOf("Rumba", "normal")))
        assertFalse(Filing.needed(DanceType.RBA, "Rumba", "Rumba - No Matter What - .mp3", listOf("Rumba")))
        assertFalse(Filing.needed(DanceType.CHA, "ChaCha", "Cha-Cha-Cha - Sway - Dean Martin.mp3", listOf("2024", "ChaCha")))
    }

    @Test
    fun wrongTagFolderOrNameNeedFiling() {
        assertTrue(Filing.needed(DanceType.RBA, "Pop", "Rumba - Perfect - Ed Sheeran.mp3", listOf("Rumba")))
        assertTrue(Filing.needed(DanceType.RBA, "Rumba", "Rumba - Perfect - Ed Sheeran.mp3", listOf("Musik")))
        assertTrue(Filing.needed(DanceType.RBA, "Rumba", "Rumba - Perfect - Ed Sheeran.mp3", listOf("Samba")))
        assertTrue(Filing.needed(DanceType.VWZ, "Walzer", "Sammy Davis jr. - Mr. Bojangles.mp3", listOf("Walzer")))
        assertTrue(Filing.needed(DanceType.RBA, "Rumba", "RBA - Perfect - Ed Sheeran.mp3", listOf("Rumba")))
    }

    @Test
    fun tagsComeBeforeTheFileName() {
        assertEquals("Hello" to "Adele", Filing.titleAndArtist("Rumba - hallo - adel.mp3", "Hello", "Adele"))
        assertEquals("Hello" to "Adele", Filing.titleAndArtist("Adele - Hello.mp3", "Adele - Hello", null))
        assertEquals("Hello" to "Adele", Filing.titleAndArtist("Rumba - Hello - Adele.mp3", null, null))
        assertEquals("Hello" to "Adele", Filing.titleAndArtist("Adele - Hello.mp3", "Hello", null))
        assertEquals("Hello" to "", Filing.titleAndArtist("track 7 - x.mp3", "Hello", null))
    }
}
