package de.dancepilot

import de.dancepilot.domain.DanceType
import de.dancepilot.domain.TempoDetector
import de.dancepilot.domain.tempoRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class TempoDetectorTest {
    /** A drum-like tick on every beat over quiet noise. */
    private fun track(bpm: Double, seconds: Int = 60): TempoDetector {
        val rate = 44_100
        val detector = TempoDetector(rate)
        val beat = rate * 60.0 / bpm
        val random = Random(1)
        for (i in 0 until rate * seconds) {
            val since = i % beat
            val tick = if (since < rate / 20) sin(2 * PI * 80 * since / rate) * 20_000 * (1 - since / (rate / 20)) else 0.0
            detector.add(tick.toInt() + random.nextInt(-300, 300))
        }
        return detector
    }

    @Test
    fun findsTheTempoOfEveryDanceRange() {
        listOf(DanceType.SWZ to 87.0, DanceType.CHA to 124.0, DanceType.VWZ to 177.0, DanceType.QST to 202.0, DanceType.RBA to 102.0)
            .forEach { (dance, bpm) ->
                assertEquals(dance.code, bpm, track(bpm).estimate(tempoRange(dance))!!, 0.6)
            }
    }

    @Test
    fun theDanceRangeDecidesBetweenHalfAndDoubleTempo() {
        // Ticks at 176 are also periodic at 88.
        assertEquals(88.0, track(176.0).estimate(tempoRange(DanceType.SWZ))!!, 0.6)
        assertEquals(176.0, track(176.0).estimate(tempoRange(DanceType.JVE))!!, 0.6)
    }

    @Test
    fun silenceAndVeryShortSoundHaveNoTempo() {
        val silent = TempoDetector(44_100)
        repeat(44_100 * 30) { silent.add(0) }
        assertNull(silent.estimate(tempoRange(null)))
        assertNull(track(120.0, seconds = 3).estimate(tempoRange(null)))
    }
}
