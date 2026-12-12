package de.dancepilot

import de.dancepilot.domain.SavedQueue
import de.dancepilot.domain.SavedQueue.Entry
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedQueueTest {
    private val queue = SavedQueue(
        listOf(Entry(12, "SWZ", 215_000), Entry(7, null, null), Entry(30, "TGO", 180_000)),
        index = 1,
        positionMs = 42_000,
    )

    @Test
    fun roundTrip() {
        assertEquals(queue, SavedQueue.decode(queue.encodeEntries(), queue.index, queue.positionMs))
    }

    @Test
    fun emptyAndBrokenTextGiveAnEmptyQueue() {
        assertEquals(SavedQueue(), SavedQueue.decode(null, null, null))
        assertEquals(SavedQueue(), SavedQueue.decode("", 3, 100))
        assertEquals(SavedQueue(), SavedQueue.decode("x:y,", 0, 0))
    }

    @Test
    fun indexOutOfRangeIsClamped() {
        assertEquals(2, SavedQueue.decode(queue.encodeEntries(), 9, 0).index)
    }

    @Test
    fun removingAnotherTitleKeepsCurrentAndPosition() {
        val kept = queue.filter { it.trackId != 12L }
        assertEquals(listOf(7L, 30L), kept.entries.map { it.trackId })
        assertEquals(0, kept.index)
        assertEquals(42_000, kept.positionMs)
    }

    @Test
    fun removingTheCurrentTitleMovesToTheNextFromItsStart() {
        val kept = queue.filter { it.trackId != 7L }
        assertEquals(1, kept.index)
        assertEquals(0, kept.positionMs)
    }

    @Test
    fun removingTheLastCurrentTitleFallsBackToTheLastOne() {
        val kept = SavedQueue(queue.entries, 2, 5).filter { it.trackId != 30L }
        assertEquals(1, kept.index)
        assertEquals(0, kept.positionMs)
    }
}
