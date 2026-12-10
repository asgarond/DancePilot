package de.dancepilot

import de.dancepilot.domain.FavoritePicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class FavoritePickerTest {
    @Test
    fun noFavoritesGivesNothing() {
        assertNull(FavoritePicker.pick(emptyList(), emptyList()))
    }

    @Test
    fun usesEveryFavoriteBeforeRepeating() {
        val favorites = listOf(1L, 2L, 3L, 4L)
        repeat(50) { seed ->
            val random = Random(seed)
            val queued = mutableListOf<Long>()
            repeat(favorites.size) { queued += FavoritePicker.pick(favorites, queued, random)!! }
            assertEquals(favorites.toSet(), queued.toSet())
        }
    }

    @Test
    fun singleFavoriteMayRepeat() {
        assertEquals(7L, FavoritePicker.pick(listOf(7L), listOf(7L, 7L)))
    }

    @Test
    fun doesNotRepeatTheLastOneWhenThereIsAnother() {
        repeat(50) { seed ->
            assertEquals(1L, FavoritePicker.pick(listOf(1L, 2L), listOf(1L, 2L, 99L), Random(seed)))
        }
    }
}
