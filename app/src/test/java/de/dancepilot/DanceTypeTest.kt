package de.dancepilot

import de.dancepilot.domain.DanceGroup
import de.dancepilot.domain.DanceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DanceTypeTest {
    @Test
    fun tilesAreSortedIntoStandardAndLatin() {
        fun codes(group: DanceGroup) = DanceType.entries.filter { it.group == group }.map { it.code }
        assertEquals(listOf("SWZ", "TGO", "VWZ", "SLF", "QST", "PAD"), codes(DanceGroup.STANDARD))
        assertEquals(listOf("SBA", "CHA", "RBA", "JVE", "MBO", "BCT"), codes(DanceGroup.LATIN))
    }

    @Test
    fun pasoDobleIsRecognised() {
        assertEquals(DanceType.PAD, DanceType.fromGenre("Paso Doble"))
        assertEquals(DanceType.PAD, DanceType.fromGenre("Pasodoble"))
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
