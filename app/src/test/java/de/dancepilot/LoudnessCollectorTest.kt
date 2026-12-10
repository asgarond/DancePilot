package de.dancepilot

import de.dancepilot.domain.LoudnessCollector
import de.dancepilot.domain.PlayMode
import org.junit.Assert.assertEquals
import org.junit.Test

class LoudnessCollectorTest {
    private fun ByteArray.values() = map { it.toInt() and 0xFF }

    @Test
    fun averagesPerSliceAndChannel() {
        val loudness = LoudnessCollector(slices = 4, durationUs = 4_000_000)
        loudness.add(0, 32767, 0)
        loudness.add(500_000, -32767, 0)
        loudness.add(3_999_999, 0, 32767)
        val wave = loudness.snapshot()
        assertEquals(listOf(255, 0, 0, 0), wave.left.values())
        assertEquals(listOf(0, 0, 0, 255), wave.right.values())
    }

    @Test
    fun aSingleFullScaleSampleDoesNotFillTheSlice() {
        val loudness = LoudnessCollector(slices = 1, durationUs = 1_000_000)
        loudness.add(0, 32767, 32767)
        repeat(99) { loudness.add(1_000, 0, 0) }
        // RMS of one full sample among a hundred is a tenth of full scale.
        assertEquals(listOf(25), loudness.snapshot().left.values())
    }

    @Test
    fun samplesPastTheEndAndTheMostNegativeValueStayInRange() {
        val loudness = LoudnessCollector(slices = 2, durationUs = 1_000_000)
        loudness.add(5_000_000, -32768, -32768)
        assertEquals(listOf(0, 255), loudness.snapshot().left.values())
    }

    @Test
    fun theModeButtonStepsThroughAllThreeModes() {
        assertEquals(PlayMode.REPEAT_ONE, PlayMode.PLAY_ALL.next())
        assertEquals(PlayMode.STOP_AFTER, PlayMode.REPEAT_ONE.next())
        assertEquals(PlayMode.PLAY_ALL, PlayMode.STOP_AFTER.next())
    }
}
