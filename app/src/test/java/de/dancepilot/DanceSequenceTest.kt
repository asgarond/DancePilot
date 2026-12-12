package de.dancepilot

import de.dancepilot.domain.DanceSequence
import de.dancepilot.domain.DanceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanceSequenceTest {
    @Test
    fun orderAndRepeatedDancesSurviveStoring() {
        val sequence = DanceSequence("Standard", listOf(DanceType.SLF, DanceType.TGO, DanceType.SLF))
        assertEquals(sequence, DanceSequence.decode(sequence.name, sequence.encodeDances()))
    }

    @Test
    fun missingOrUnknownContentGivesAnEmptyOrShorterSequence() {
        assertTrue(DanceSequence.decode(null, null).isEmpty)
        assertTrue(DanceSequence.decode("x", "").isEmpty)
        assertEquals(listOf(DanceType.CHA), DanceSequence.decode("", "XYZ,CHA").dances)
    }
}
