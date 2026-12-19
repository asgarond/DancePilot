package de.dancepilot.media

import android.media.MediaMetadataRetriever
import androidx.annotation.OptIn
import androidx.core.net.toUri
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
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.EndlessShuffle
import de.dancepilot.domain.FavoritePicker
import de.dancepilot.domain.PlayMode
import de.dancepilot.domain.SavedQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Owns the one player of the app, so music goes on with the screen locked and the system media controls work
 * (specification 13). The playing queue lives here; the UI only reads and edits it through a media controller.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var announcer: DanceAnnouncer? = null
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

        val voice = DanceAnnouncer(this, player).also { announcer = it }
        player.addListener(voice)
        scope.launch(Dispatchers.Main) {
            SettingsStore(applicationContext).announce.distinctUntilChanged().collect { voice.enabled = it }
        }

        restoreQueue(player)
        runEndless(player)

        scope.launch(Dispatchers.Main) {
            SettingsStore(applicationContext).playMode.collect { mode ->
                player.repeatMode = if (mode == PlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                player.pauseAtEndOfMediaItems = mode == PlayMode.STOP_AFTER
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /**
     * Puts back the queue of the last use, paused at the same place, and from then on keeps it saved: after every
     * change, on pause, and every few seconds while playing. Titles whose files are gone are left out.
     */
    private fun restoreQueue(player: ExoPlayer) {
        val store = SettingsStore(applicationContext)
        val tracks = AppDatabase.get(this).tracks()
        var restored = false

        fun save() {
            if (!restored) return
            val entries = List(player.mediaItemCount) { i ->
                val item = player.getMediaItemAt(i)
                SavedQueue.Entry(item.mediaId.toLongOrNull() ?: -1L, QueueItems.danceCode(item), QueueItems.durationMs(item))
            }.filter { it.trackId >= 0 }
            val queue = SavedQueue(entries, player.currentMediaItemIndex.coerceAtLeast(0), player.currentPosition.coerceAtLeast(0))
            scope.launch(Dispatchers.IO) { store.setSavedQueue(queue) }
        }

        scope.launch(Dispatchers.Main) {
            val saved = store.savedQueue()
            // Only if nothing was queued meanwhile: a queue the user already started wins.
            if (saved.entries.isNotEmpty() && player.mediaItemCount == 0) {
                val found = withContext(Dispatchers.IO) {
                    saved.entries.map { it.trackId }.distinct().mapNotNull { tracks.byId(it) }
                        .filter { it.available }.associateBy { it.id }
                }
                val queue = saved.filter { it.trackId in found }
                if (queue.entries.isNotEmpty() && player.mediaItemCount == 0) {
                    val items = queue.entries.map { e ->
                        QueueItems.build(found.getValue(e.trackId), DanceType.fromCode(e.danceCode), e.durationMs)
                    }
                    player.setMediaItems(items, queue.index, queue.positionMs)
                    player.playWhenReady = false
                    player.prepare()
                }
            }
            restored = true
            save()
            player.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.containsAny(
                            Player.EVENT_TIMELINE_CHANGED,
                            Player.EVENT_MEDIA_ITEM_TRANSITION,
                            Player.EVENT_IS_PLAYING_CHANGED,
                            Player.EVENT_POSITION_DISCONTINUITY,
                        )
                    ) {
                        save()
                    }
                }
            })
            while (isActive) {
                delay(5_000)
                if (player.isPlaying) save()
            }
        }
    }

    /**
     * The endless shuffle: while it is on, the queue always has [AHEAD] titles after the current one, a random favourite
     * each, dances chosen by [EndlessShuffle]. Switching it on replaces the queue and starts playing; titles played
     * long ago are dropped so the queue does not grow without end. It lives here, not in the screen, so it goes on
     * with the screen off or the app closed.
     */
    private fun runEndless(player: ExoPlayer) {
        val store = SettingsStore(applicationContext)
        val tracks = AppDatabase.get(this).tracks()
        val lock = Mutex()

        suspend fun topUp(fresh: Boolean) = lock.withLock {
            // Read again here: "Liste leeren" switches it off just before it empties the queue.
            if (!store.endless.first()) return@withLock
            if (fresh) player.clearMediaItems()
            val played = player.currentMediaItemIndex - KEEP_PLAYED
            if (played > 0) player.removeMediaItems(0, played)
            val favorites = withContext(Dispatchers.IO) {
                DanceType.entries.associateWith { tracks.favoritesByDance(it.code) }.filterValues { it.isNotEmpty() }
            }
            while (player.mediaItemCount - player.currentMediaItemIndex - 1 < AHEAD) {
                val items = List(player.mediaItemCount) { player.getMediaItemAt(it) }
                val dance = EndlessShuffle.next(items.map { DanceType.fromCode(QueueItems.danceCode(it)) }, favorites.keys)
                    ?: break
                val pool = favorites.getValue(dance)
                val id = FavoritePicker.pick(pool.map { it.id }, items.mapNotNull { it.mediaId.toLongOrNull() }) ?: break
                val track = pool.first { it.id == id }
                player.addMediaItem(QueueItems.build(track, dance, withContext(Dispatchers.IO) { readDuration(track.uri) }))
            }
            if (fresh && player.mediaItemCount > 0) {
                player.prepare()
                player.play()
            }
        }

        scope.launch(Dispatchers.Main) {
            var before: Boolean? = null
            store.endless.distinctUntilChanged().collect { on ->
                // Switched on just now: a new queue. Already on at start: only keep the restored queue going.
                if (on) topUp(fresh = before == false)
                before = on
            }
        }
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    scope.launch(Dispatchers.Main) { topUp(fresh = false) }
                }
            }
        })
    }

    /** Length of the file, for the queue before the player has opened it. */
    private fun readDuration(uri: String): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(this, uri.toUri())
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }

    override fun onDestroy() {
        // The last place, written before the player goes away.
        session?.player?.let { player ->
            val store = SettingsStore(applicationContext)
            val entries = List(player.mediaItemCount) { i ->
                val item = player.getMediaItemAt(i)
                SavedQueue.Entry(item.mediaId.toLongOrNull() ?: -1L, QueueItems.danceCode(item), QueueItems.durationMs(item))
            }.filter { it.trackId >= 0 }
            if (entries.isNotEmpty()) {
                val queue = SavedQueue(entries, player.currentMediaItemIndex.coerceAtLeast(0), player.currentPosition.coerceAtLeast(0))
                runBlocking { withTimeoutOrNull(1_000) { store.setSavedQueue(queue) } }
            }
        }
        scope.cancel()
        announcer?.release()
        announcer = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private companion object {
        /** Titles kept waiting after the current one in the endless shuffle. */
        const val AHEAD = 2

        /** Titles kept before the current one, so "back" still works. */
        const val KEEP_PLAYED = 10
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
