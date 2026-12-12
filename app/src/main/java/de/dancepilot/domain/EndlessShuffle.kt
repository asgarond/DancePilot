package de.dancepilot.domain

import kotlin.random.Random

/**
 * The order of dances for the endless shuffle ("Sofort Tanzen" held for 3 seconds): fast and slow dances take turns,
 * the same dance never comes twice in a row, and within its group the dance played longest ago (or never) is chosen,
 * ties at random. Dances without favourites are left out.
 */
object EndlessShuffle {
    /** The lively dances; all others are the calm ones. Cha-Cha-Cha and Paso Doble count as fast, Tango as slow. */
    val FAST: Set<DanceType> = setOf(
        DanceType.VWZ, DanceType.QST, DanceType.PAD, DanceType.SBA, DanceType.CHA, DanceType.JVE, DanceType.MBO,
    )

    fun isFast(dance: DanceType): Boolean = dance in FAST

    /**
     * @param history dances already in the queue, in playing order (unknown ones as null)
     * @param available dances that have at least one favourite
     * @return the next dance, or null if no dance is available
     */
    fun next(history: List<DanceType?>, available: Set<DanceType>, random: Random = Random.Default): DanceType? {
        if (available.isEmpty()) return null
        val last = history.lastOrNull()
        val wantFast = if (last == null) random.nextBoolean() else !isFast(last)
        val group = available.filter { isFast(it) == wantFast && it != last }
        // Only one group has favourites: keep to it, but still change the dance if there is a second one.
        val pool = group.ifEmpty { available.filter { it != last } }.ifEmpty { available.toList() }
        val lastPlayed = pool.associateWith { dance -> history.lastIndexOf(dance) }
        val oldest = lastPlayed.values.min()
        return pool.filter { lastPlayed.getValue(it) == oldest }.random(random)
    }
}
