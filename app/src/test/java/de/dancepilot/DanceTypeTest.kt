package de.dancepilot

import de.dancepilot.domain.DanceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DanceTypeTest {
    @Test
    fun codesAreTheElevenFixedOnes() {
        assertEquals(
            listOf("BCT", "CHA", "JVE", "MBO", "QST", "RBA", "SBA", "SLF", "SWZ", "TGO", "VWZ"),
            DanceType.entries.map { it.code },
        )
    }

    @Test
    fun genreTagsFromTheUsersFilesAreRecognised() {
        assertEquals(DanceType.BCT, DanceType.fromGenre("Bachata"))
        assertEquals(DanceType.CHA, DanceType.fromGenre("ChaCha"))
        assertEquals(DanceType.JVE, DanceType.fromGenre("Jive"))
        assertEquals(DanceType.MBO, DanceType.fromGenre("Mambo"))
        assertEquals(DanceType.SBA, DanceType.fromGenre("Samba"))
        assertEquals(DanceType.SWZ, DanceType.fromGenre("Slow Waltz"))
        assertEquals(DanceType.TGO, DanceType.fromGenre("Tango"))
    }

    @Test
    fun aliasesAreMatchedIgnoringCaseAndDashes() {
        assertEquals(DanceType.CHA, DanceType.fromGenre("Cha-Cha-Cha"))
        assertEquals(DanceType.CHA, DanceType.fromGenre("cha cha"))
        assertEquals(DanceType.QST, DanceType.fromGenre("Quick Step"))
        assertEquals(DanceType.SLF, DanceType.fromGenre("Slow Foxtrott"))
        assertEquals(DanceType.SLF, DanceType.fromGenre("SLOW-FOX"))
        assertEquals(DanceType.VWZ, DanceType.fromGenre("Viennese Waltz"))
    }

    @Test
    fun plainWalzerMeansVienneseWaltz() {
        assertEquals(DanceType.VWZ, DanceType.fromGenre("Walzer"))
        assertEquals(DanceType.SWZ, DanceType.fromGenre("Langsamer Walzer"))
    }

    @Test
    fun unknownOrMissingGenreNamesNoDance() {
        assertNull(DanceType.fromGenre("Contemporary"))
        assertNull(DanceType.fromGenre(""))
        assertNull(DanceType.fromGenre(null))
        assertNull(DanceType.fromGenre("Blues"))
    }

    @Test
    fun firstDanceInAMultiValueGenreWins() {
        assertEquals(DanceType.RBA, DanceType.fromGenre("Latin;Rumba"))
        assertEquals(DanceType.TGO, DanceType.fromGenre("Pop/Tango"))
    }
}
