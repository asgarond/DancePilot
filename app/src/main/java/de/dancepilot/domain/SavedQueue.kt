package de.dancepilot.domain

/**
 * The playing queue as kept across app starts: the titles with the dance they were queued for and their length,
 * which one is current, and where in it playback stood.
 */
data class SavedQueue(
    val entries: List<Entry> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0,
) {
    data class Entry(val trackId: Long, val danceCode: String?, val durationMs: Long?)

    /** Stored text, for example "12:SWZ:215000,7::". */
    fun encodeEntries(): String = entries.joinToString(",") { e ->
        "${e.trackId}:${e.danceCode.orEmpty()}:${e.durationMs?.toString().orEmpty()}"
    }

    /**
     * Keeps only the entries [keep] accepts (titles whose files still exist). The current title stays current if it is
     * kept, otherwise the next kept one becomes current, from its start.
     */
    fun filter(keep: (Entry) -> Boolean): SavedQueue {
        val kept = entries.withIndex().filter { keep(it.value) }
        if (kept.isEmpty()) return SavedQueue()
        val same = kept.indexOfFirst { it.index == index }
        if (same >= 0) return SavedQueue(kept.map { it.value }, same, positionMs)
        val after = kept.indexOfFirst { it.index > index }.takeIf { it >= 0 } ?: (kept.size - 1)
        return SavedQueue(kept.map { it.value }, after, 0)
    }

    companion object {
        fun decode(entries: String?, index: Int?, positionMs: Long?): SavedQueue {
            val list = entries.orEmpty().split(',').mapNotNull { part ->
                val f = part.split(':')
                val id = f.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                Entry(id, f.getOrNull(1)?.ifEmpty { null }, f.getOrNull(2)?.toLongOrNull())
            }
            if (list.isEmpty()) return SavedQueue()
            return SavedQueue(list, (index ?: 0).coerceIn(0, list.size - 1), (positionMs ?: 0).coerceAtLeast(0))
        }
    }
}
