package de.dancepilot.media

import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.SettingsStore
import de.dancepilot.domain.PlayMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Owns the one player of the app, so music goes on with the screen locked and the system media controls work
 * (specification 13). The playing queue lives here; the UI only reads and edits it through a media controller.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope: CoroutineScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val player = ExoPlayer.Builder(this, TempoRenderersFactory(this))
            // Pauses or ducks for calls and other apps.
            .setAudioAttributes(attributes, true)
            // A lost Bluetooth speaker pauses the music instead of moving it to the phone speaker.
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        session = MediaSession.Builder(this, player).setCallback(ResolveUri).build()

        // The tempo saved for a track is applied whenever it becomes the current one. Pitch stays as recorded.
        val currentId = MutableStateFlow<Long?>(null)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentId.value = mediaItem?.mediaId?.toLongOrNull()
            }
        })
        val tracks = AppDatabase.get(this).tracks()
        scope.launch(Dispatchers.Main) {
            currentId.collectLatest { id ->
                if (id == null) {
                    player.setPlaybackSpeed(1f)
                } else {
                    tracks.observeById(id)
                        .map { it?.playSpeed ?: 1f }
                        .distinctUntilChanged()
                        .collect { player.setPlaybackSpeed(it) }
                }
            }
        }

        scope.launch(Dispatchers.Main) {
            SettingsStore(applicationContext).playMode.collect { mode ->
                player.repeatMode = if (mode == PlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                player.pauseAtEndOfMediaItems = mode == PlayMode.STOP_AFTER
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** Items sent by a controller arrive without their file address; it travels in the request metadata. */
    private object ResolveUri : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { item -> item.buildUpon().setUri(item.requestMetadata.mediaUri).build() },
        )
    }
}
