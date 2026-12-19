package de.dancepilot.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import java.io.IOException

/**
 * Calls out the dance when a title starts, over the music, which is turned down meanwhile. Add it as a listener to
 * the [music] player. A title that is resumed somewhere in the middle is not announced.
 *
 * The voice files are `assets/announce/<dance code>.mp3`. A missing one only means that dance is not announced.
 */
@OptIn(UnstableApi::class)
class DanceAnnouncer(private val context: Context, private val music: Player) : Player.Listener {
    /** Follows the "Ansage" switch. */
    var enabled = false
        set(value) {
            field = value
            if (!value) stop()
        }

    /** A title is at its start and has not been announced yet. */
    private var due = false
    private var voice: ExoPlayer? = null

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
            stop()
            due = true
        }
        // Back to the start, as with the stop button.
        if (events.contains(Player.EVENT_POSITION_DISCONTINUITY) && player.currentPosition < START_MS) due = true
        if (!player.isPlaying) {
            stop()
        } else if (due) {
            due = false
            if (enabled && player.currentPosition < START_MS) player.currentMediaItem?.let { announce(QueueItems.danceCode(it)) }
        }
    }

    private fun announce(code: String?) {
        val path = "announce/$code.mp3"
        try {
            context.assets.open(path).close()
        } catch (_: IOException) {
            return
        }
        val player = voice ?: createVoice().also { voice = it }
        music.volume = DUCKED
        player.setMediaItem(MediaItem.fromUri("asset:///$path"))
        player.prepare()
        player.play()
    }

    private fun stop() {
        voice?.stop()
        music.volume = 1f
    }

    // No audio focus of its own: the music player holds it, and asking again would pause the music.
    private fun createVoice(): ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            false,
        )
        addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) music.volume = 1f
            }

            override fun onPlayerError(error: PlaybackException) {
                music.volume = 1f
            }
        })
    }

    fun release() {
        voice?.release()
        voice = null
    }

    private companion object {
        /** Up to here a title counts as just started. */
        const val START_MS = 1_500L

        /** Volume of the music under the voice. */
        const val DUCKED = 0.35f
    }
}
