package de.dancepilot.domain

/** A stored list of concrete tracks, by their database ids, in playing order (specification 7). */
data class Playlist(val name: String = "", val trackIds: List<Long> = emptyList()) {
    val isEmpty: Boolean get() = trackIds.isEmpty()

    /** The ids as stored text, for example "12,5,7". */
    fun encodeTracks(): String = trackIds.joinToString(",")

    companion object {
        /** The number of playlist registers. */
        const val REGISTERS = 5

        fun decode(name: String?, tracks: String?): Playlist = Playlist(
            name = name.orEmpty(),
            trackIds = tracks.orEmpty().split(',').mapNotNull { it.toLongOrNull() },
        )
    }
}
