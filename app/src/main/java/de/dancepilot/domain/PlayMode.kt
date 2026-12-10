package de.dancepilot.domain

/** What happens when a track ends. One button steps through the three. */
enum class PlayMode {
    /** Continue with the next track of the list; after the last one the music stops (the default). */
    PLAY_ALL,

    /** Play the current track again and again. */
    REPEAT_ONE,

    /** Stop after the current track; play continues with the next one. */
    STOP_AFTER,
    ;

    fun next(): PlayMode = entries[(ordinal + 1) % entries.size]
}
