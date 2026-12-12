package de.dancepilot.domain

import kotlin.random.Random

/**
 * Random choice of one favourite for a dance (specification 5.1): a track already in the queue is not chosen again
 * while there are others left; with every favourite used, repeating is allowed, but not the one used last if there
 * is a second one.
 */
object FavoritePicker {
    /**
     * @param favorites ids of the favourites of one dance
     * @param queued ids already in the queue, in playing order
     * @return the chosen id, or null if there are no favourites
     */
    fun pick(favorites: List<Long>, queued: List<Long>, random: Random = Random.Default): Long? {
        if (favorites.isEmpty()) return null
        val unused = favorites.filter { it !in queued }
        if (unused.isNotEmpty()) return unused.random(random)
        val lastUsed = queued.lastOrNull { it in favorites }
        val others = favorites.filter { it != lastUsed }
        return if (others.isNotEmpty()) others.random(random) else favorites.first()
    }
}
