package de.dancepilot.media

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType

/** How a title becomes an item of the playing queue, the same for the UI and for the restored queue. */
object QueueItems {
    const val EXTRA_DANCE = "dance"
    const val EXTRA_DURATION = "duration"

    fun build(track: TrackEntity, dance: DanceType?, durationMs: Long?): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_DANCE, dance?.code)
            if (durationMs != null) putLong(EXTRA_DURATION, durationMs)
        }
        val uri = track.uri.toUri()
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }

    fun danceCode(item: MediaItem): String? = item.mediaMetadata.extras?.getString(EXTRA_DANCE)

    fun durationMs(item: MediaItem): Long? = item.mediaMetadata.extras?.getLong(EXTRA_DURATION, 0L)?.takeIf { it > 0 }
}
