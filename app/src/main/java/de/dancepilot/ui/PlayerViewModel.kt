package de.dancepilot.ui

import android.app.Application
import android.content.ComponentName
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.SettingsStore
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.FavoritePicker
import de.dancepilot.domain.PlayMode
import de.dancepilot.domain.Waveform
import de.dancepilot.domain.tempoRange
import de.dancepilot.media.CoverLoader
import de.dancepilot.media.QueueItems
import de.dancepilot.media.PlaybackService
import de.dancepilot.media.TempoRenderersFactory
import de.dancepilot.media.WaveformLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** One entry of the playing queue as the UI shows it. */
data class QueueEntry(
    val trackId: Long,
    val dance: DanceType?,
    val title: String,
    val artist: String,
    val durationMs: Long?,
)

data class PlayerState(
    val queue: List<QueueEntry> = emptyList(),
    val index: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val failed: Boolean = false,
) {
    val current: QueueEntry? get() = queue.getOrNull(index)
    val next: QueueEntry? get() = queue.getOrNull(index + 1)
}

/** Connects the UI to [PlaybackService]. The service's queue is the only copy of the "Sofort Tanzen" order. */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.get(application).tracks()
    private val settings = SettingsStore(application)
    private var controller: MediaController? = null
    private val addLock = Mutex()

    private val mutableState = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = mutableState

    val playMode: StateFlow<PlayMode> = settings.playMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlayMode.PLAY_ALL)

    /** The endless shuffle is on (fast and slow dances in turn, filled up by the playback service). */
    val endless: StateFlow<Boolean> = settings.endless
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val waveforms = WaveformLoader(application)

    // A second player only for listening to a title, so the queue stays as it is (specification 7.1).
    private var preview: ExoPlayer? = null

    /** Id of the title being previewed, or null. */
    val previewId = MutableStateFlow<Long?>(null)

    /** Ids of tracks whose tempo could not be measured. */
    val tempoUnknown = MutableStateFlow<Set<Long>>(emptySet())

    /** The current track as stored, for its tempo. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val currentTrack: StateFlow<TrackEntity?> = mutableState
        .map { it.current?.trackId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else dao.observeById(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saved tempo per track id, for showing it next to the titles. */
    val savedTempos: StateFlow<Map<Long, Int>> = dao.observeSavedTempos()
        .map { list -> list.associate { it.id to it.bpmSaved } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Cover picture embedded in the current track, or null; read only while someone shows it (the tablet layout). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val cover: StateFlow<ImageBitmap?> = mutableState
        .map { it.current?.trackId }
        .distinctUntilChanged()
        .mapLatest { id ->
            val track = id?.let { dao.byId(it) } ?: return@mapLatest null
            CoverLoader.load(getApplication(), track.uri.toUri())?.asImageBitmap()
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Waveform of the current track; null until the first part is decoded. Changing the track cancels the old one. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val waveform: StateFlow<Waveform?> = mutableState
        .map { it.current?.trackId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            channelFlow {
                send(null)
                val track = id?.let { dao.byId(it) } ?: return@channelFlow
                try {
                    val range = if (track.originalBpm == null) tempoRange(DanceType.fromCode(track.danceCode)) else null
                    val measured = waveforms.load(track, range) { trySend(it) }
                    if (measured != null) {
                        dao.setBpmBase(track.id, measured)
                    } else if (range != null) {
                        tempoUnknown.update { it + track.id }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A file that cannot be decoded just keeps the flat lines; playing reports its own errors.
                    Log.w("DancePilot", "No waveform for track $id", e)
                    tempoUnknown.update { it + id }
                }
            }.buffer(Channel.CONFLATED).flowOn(Dispatchers.Default)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val token = SessionToken(application, ComponentName(application, PlaybackService::class.java))
    private val future = MediaController.Builder(application, token).buildAsync()

    init {
        future.addListener(
            {
                if (future.isCancelled) return@addListener
                val connected = runCatching { future.get() }.getOrNull() ?: return@addListener
                controller = connected
                connected.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = refresh()

                    override fun onPlayerError(error: PlaybackException) {
                        mutableState.update { it.copy(failed = true) }
                    }
                })
                refresh()
            },
            ContextCompat.getMainExecutor(application),
        )
        // The position comes from the player itself; this only asks for it a few times a second.
        viewModelScope.launch {
            while (isActive) {
                if (controller?.isPlaying == true) refresh()
                delay(250)
            }
        }
    }

    private fun refresh() {
        val player = controller ?: return
        val queue = List(player.mediaItemCount) { player.getMediaItemAt(it).toEntry() }
        mutableState.value = PlayerState(
            queue = queue,
            index = player.currentMediaItemIndex,
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.takeIf { it > 0 } ?: queue.getOrNull(player.currentMediaItemIndex)?.durationMs ?: 0,
            speed = player.playbackParameters.speed,
            failed = player.playerError != null,
        )
    }

    /** Starts the endless shuffle with a new queue; the playback service picks the titles and starts playing. */
    fun startEndless() {
        stopPreview()
        viewModelScope.launch { settings.setEndless(true) }
    }

    /** Ends the endless shuffle; the titles already queued stay and play on. */
    fun stopEndless() {
        viewModelScope.launch { settings.setEndless(false) }
    }

    /** Appends a random favourite of [dance] to the queue. Does not start playing by itself. */
    fun addDance(dance: DanceType) {
        viewModelScope.launch {
            addLock.withLock {
                val player = controller ?: return@withLock
                val favorites = dao.favoritesByDance(dance.code)
                val queued = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId.toLongOrNull() ?: -1L }
                val chosen = FavoritePicker.pick(favorites.map { it.id }, queued)
                // Without favourites the screen shows the dance's titles instead of calling this.
                if (chosen == null) return@withLock
                val track = favorites.first { it.id == chosen }
                val item = track.toMediaItem(dance, readDuration(track.uri))
                val wasEnded = player.playbackState == Player.STATE_ENDED
                // A finished queue must not start again just because something was appended.
                if (wasEnded) player.pause()
                player.addMediaItem(item)
                if (wasEnded) player.seekTo(player.mediaItemCount - 1, 0)
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
            }
        }
    }

    /**
     * Replaces the queue with a random favourite for each of [dances] and starts playing. If a dance has no favourite,
     * nothing changes and [onMissing] names those dances.
     */
    fun startSequence(dances: List<DanceType>, onMissing: (List<DanceType>) -> Unit, onStarted: () -> Unit) {
        viewModelScope.launch {
            addLock.withLock {
                val player = controller ?: return@withLock
                val favorites = dances.distinct().associateWith { dao.favoritesByDance(it.code) }
                val missing = favorites.filterValues { it.isEmpty() }.keys.toList()
                if (missing.isNotEmpty()) {
                    onMissing(missing)
                    return@withLock
                }
                val chosen = mutableListOf<Long>()
                val items = dances.map { dance ->
                    val pool = favorites.getValue(dance)
                    val id = FavoritePicker.pick(pool.map { it.id }, chosen)!!
                    chosen += id
                    val track = pool.first { it.id == id }
                    track.toMediaItem(dance, readDuration(track.uri))
                }
                stopPreview()
                settings.setEndless(false)
                player.setMediaItems(items)
                player.prepare()
                player.play()
                onStarted()
            }
        }
    }

    /** Replaces the queue with exactly these tracks, in this order, and plays. Missing files are left out. */
    fun startPlaylist(trackIds: List<Long>, onStarted: () -> Unit) {
        viewModelScope.launch {
            addLock.withLock {
                val player = controller ?: return@withLock
                val items = trackIds.mapNotNull { id ->
                    val track = dao.byId(id)?.takeIf { it.available } ?: return@mapNotNull null
                    track.toMediaItem(DanceType.fromCode(track.danceCode), readDuration(track.uri))
                }
                if (items.isEmpty()) return@withLock
                stopPreview()
                settings.setEndless(false)
                player.setMediaItems(items)
                player.prepare()
                player.play()
                onStarted()
            }
        }
    }

    /**
     * Plays [track] for listening; the same title again stops it. The queue is paused first and stays paused.
     * [speed] is set while another tempo than the saved one is being tried.
     */
    fun togglePreview(track: TrackEntity, speed: Float = track.playSpeed) = togglePreview(track.id, track.uri.toUri(), speed)

    /** Listening to a picked file that is not in the library yet; [id] only tells the rows apart. */
    fun togglePreview(id: Long, file: File) = togglePreview(id, Uri.fromFile(file), 1f)

    private fun togglePreview(id: Long, uri: Uri, speed: Float) {
        if (previewId.value == id) {
            stopPreview()
            return
        }
        controller?.pause()
        val player = preview ?: createPreviewPlayer().also { preview = it }
        player.setMediaItem(MediaItem.fromUri(uri))
        player.setPlaybackSpeed(speed)
        player.prepare()
        player.play()
        previewId.value = id
    }

    fun stopPreview() {
        preview?.stop()
        previewId.value = null
    }

    @androidx.annotation.OptIn(markerClass = [UnstableApi::class])
    private fun createPreviewPlayer(): ExoPlayer {
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val player = ExoPlayer.Builder(getApplication<Application>(), TempoRenderersFactory(getApplication<Application>()))
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) stopPreview()
            }

            // A call, another app or a lost speaker paused it.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) stopPreview()
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w("DancePilot", "Preview failed", error)
                stopPreview()
            }
        })
        return player
    }

    fun playPause() {
        val player = controller ?: return
        stopPreview()
        if (player.isPlaying) {
            player.pause()
            return
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        // After the last track, play starts the list from the top.
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0)
        player.play()
    }

    fun stop() {
        val player = controller ?: return
        player.pause()
        player.seekTo(0)
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun playAt(index: Int) {
        val player = controller ?: return
        stopPreview()
        player.seekTo(index, 0)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun seekTo(fraction: Float) {
        val player = controller ?: return
        val duration = player.duration
        if (duration > 0) player.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
    }

    fun move(from: Int, to: Int) {
        val player = controller ?: return
        if (from in 0 until player.mediaItemCount && to in 0 until player.mediaItemCount) player.moveMediaItem(from, to)
    }

    /**
     * Picks up a title whose file moved (other dance): queue entries of it get the new address. The current one keeps
     * playing from the file it has open, so playback is not interrupted.
     */
    fun refreshTrack(trackId: Long) {
        viewModelScope.launch {
            val track = dao.byId(trackId) ?: return@launch
            val player = controller ?: return@launch
            for (i in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(i)
                if (item.mediaId != trackId.toString() || i == player.currentMediaItemIndex) continue
                player.replaceMediaItem(i, QueueItems.build(track, DanceType.fromCode(track.danceCode), QueueItems.durationMs(item)))
            }
        }
    }

    fun remove(index: Int) {
        val player = controller ?: return
        if (index in 0 until player.mediaItemCount) player.removeMediaItem(index)
    }

    fun clear() {
        viewModelScope.launch {
            // First off, so the playback service does not fill the empty queue again.
            settings.setEndless(false)
            val player = controller ?: return@launch
            player.pause()
            player.clearMediaItems()
        }
    }

    /**
     * Lets a track be heard at [speed] without saving it, wherever it is loaded: as the current one of the queue, as
     * the title being listened to, or both. Elsewhere nothing changes.
     */
    fun tryTempo(trackId: Long, speed: Float) {
        if (mutableState.value.current?.trackId == trackId) controller?.setPlaybackSpeed(speed)
        if (previewId.value == trackId) preview?.setPlaybackSpeed(speed)
    }

    /** Back to the saved tempo, after trying one and not saving it. */
    fun restoreTempo(track: TrackEntity) = tryTempo(track.id, track.playSpeed)

    fun observeTrack(trackId: Long): Flow<TrackEntity?> = dao.observeById(trackId)

    /**
     * Measures the tempo of a title that is not the current one, if it is still unknown. The current one is measured
     * together with its waveform.
     */
    suspend fun measureTempo(trackId: Long) = withContext(Dispatchers.Default) {
        val track = dao.byId(trackId) ?: return@withContext
        if (track.originalBpm != null) return@withContext
        val measured = try {
            waveforms.load(track, tempoRange(DanceType.fromCode(track.danceCode))) { }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DancePilot", "No tempo for track $trackId", e)
            null
        }
        if (measured != null) dao.setBpmBase(trackId, measured) else tempoUnknown.update { it + trackId }
    }

    fun saveTempo(trackId: Long, bpm: Int) {
        viewModelScope.launch { dao.setBpmSaved(trackId, bpm) }
    }

    fun cyclePlayMode() {
        viewModelScope.launch { settings.setPlayMode(playMode.value.next()) }
    }

    override fun onCleared() {
        preview?.release()
        preview = null
        MediaController.releaseFuture(future)
        controller = null
    }

    /** Length of the file, for showing it before the player has opened it. */
    private suspend fun readDuration(uri: String): Long? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(getApplication<Application>(), uri.toUri())
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }

    private fun TrackEntity.toMediaItem(dance: DanceType?, durationMs: Long?): MediaItem =
        QueueItems.build(this, dance, durationMs)

    private fun MediaItem.toEntry(): QueueEntry {
        return QueueEntry(
            trackId = mediaId.toLongOrNull() ?: -1L,
            dance = DanceType.fromCode(QueueItems.danceCode(this)),
            title = mediaMetadata.title?.toString().orEmpty(),
            artist = mediaMetadata.artist?.toString().orEmpty(),
            durationMs = QueueItems.durationMs(this),
        )
    }
}
