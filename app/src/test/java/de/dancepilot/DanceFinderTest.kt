package de.dancepilot

import de.dancepilot.domain.DanceFinder
import de.dancepilot.domain.DanceSource
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.FoundDance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DanceFinderTest {
    @Test
    fun theGenreTagWins() {
        assertEquals(
            FoundDance(DanceType.JVE, DanceSource.TAG),
            DanceFinder.find("Jive", "Rumba - Perfect - Ed Sheeran.mp3", listOf("Samba")),
        )
    }

    @Test
    fun thenTheStartOfTheFileName() {
        for (name in listOf("Rumba - Perfect - Ed Sheeran.mp3", "01 - rumba - Perfect.mp3", "RBA - Perfect.mp3", "rba - Perfect.flac")) {
            assertEquals(name, FoundDance(DanceType.RBA, DanceSource.FILE_NAME), DanceFinder.find("Pop", name, listOf("Samba")))
        }
        assertEquals(DanceType.CHA, DanceFinder.find(null, "Cha-Cha-Cha - Sway - Dean Martin.mp3", emptyList())?.dance)
        assertEquals(DanceType.SWZ, DanceFinder.find(null, "Langsamer Walzer - Angel.mp3", emptyList())?.dance)
    }

    @Test
    fun thenTheNearestFolder() {
        assertEquals(
            FoundDance(DanceType.SLF, DanceSource.FOLDER),
            DanceFinder.find("Jazz", "Frank Sinatra - Fly me to the moon.mp3", listOf("Neu", "Slow Fox", "Tango")),
        )
        assertEquals(DanceType.TGO, DanceFinder.find(null, "La Cumparsita.mp3", listOf("TGO"))?.dance)
    }

    @Test
    fun aDanceInsideTheTitleDoesNotCount() {
        assertNull(DanceFinder.find(null, "Mambo No. 5.mp3", listOf("Musik")))
        assertNull(DanceFinder.find("Latin", "Chayanne - Bailando Bachata.mp3", listOf("Tanzmusik", "Music")))
    }
}
