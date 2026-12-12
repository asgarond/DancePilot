package de.dancepilot

import de.dancepilot.domain.DanceType
import de.dancepilot.domain.EndlessShuffle
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EndlessShuffleTest {
    private val all = DanceType.entries.toSet()

    @Test
    fun fastAndSlowTakeTurnsAndNoDanceRepeats() {
        val history = mutableListOf<DanceType?>()
        repeat(200) { history += EndlessShuffle.next(history, all, Random(it)) }
        history.zipWithNext().forEach { (a, b) ->
            assertNotEquals(EndlessShuffle.isFast(a!!), EndlessShuffle.isFast(b!!))
            assertNotEquals(a, b)
        }
    }

    @Test
    fun everyDanceOfAGroupComesBeforeOneRepeats() {
        val history = mutableListOf<DanceType?>()
        repeat(24) { history += EndlessShuffle.next(history, all, Random(7)) }
        val fast = history.filter { EndlessShuffle.isFast(it!!) }
        val slow = history.filterNot { EndlessShuffle.isFast(it!!) }
        assertEquals(EndlessShuffle.FAST.size, fast.take(EndlessShuffle.FAST.size).toSet().size)
        assertEquals(all.size - EndlessShuffle.FAST.size, slow.take(all.size - EndlessShuffle.FAST.size).toSet().size)
    }

    @Test
    fun oneGroupOnlyStillChangesTheDance() {
        val only = setOf(DanceType.JVE, DanceType.SBA)
        val history = mutableListOf<DanceType?>()
        repeat(10) { history += EndlessShuffle.next(history, only, Random(it)) }
        history.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
    }

    @Test
    fun singleDanceRepeatsAndNoneGivesNull() {
        assertEquals(DanceType.RBA, EndlessShuffle.next(listOf(DanceType.RBA), setOf(DanceType.RBA)))
        assertNull(EndlessShuffle.next(emptyList(), emptySet()))
    }
}
