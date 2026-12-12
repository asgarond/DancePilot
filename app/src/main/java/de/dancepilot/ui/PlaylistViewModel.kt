package de.dancepilot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.SettingsStore
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.Playlist
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the playlist screen shows for the selected register. */
data class PlaylistState(
    val register: Int = 0,
    /** The playlist as edited, which may differ from the stored one. */
    val shown: Playlist = Playlist(),
    /** The stored playlist of this register. */
    val stored: Playlist = Playlist(),
    /** Which registers hold a stored playlist. */
    val occupied: List<Boolean> = List(Playlist.REGISTERS) { false },
) {
    val unsaved: Boolean get() = shown != stored
}

/** The five playlist registers. Unsaved changes are kept per register while the app runs. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val dao = AppDatabase.get(application).tracks()
    private val register = MutableStateFlow(0)
    private val drafts = MutableStateFlow<Map<Int, Playlist>>(emptyMap())

    val state: StateFlow<PlaylistState> = combine(store.playlists, register, drafts) { stored, index, edits ->
        PlaylistState(
            register = index,
            shown = edits[index] ?: stored[index],
            stored = stored[index],
            occupied = stored.map { !it.isEmpty },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PlaylistState())

    /** The stored data of the shown tracks, by id. */
    val tracks: StateFlow<Map<Long, TrackEntity>> = state
        .map { it.shown.trackIds.distinct() }
        .distinctUntilChanged()
        .flatMapLatest { ids -> if (ids.isEmpty()) flowOf(emptyList()) else dao.observeByIds(ids) }
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun select(index: Int) {
        register.value = index
    }

    /** Appends the track, or takes it out if the playlist already has it. */
    fun toggle(trackId: Long) = edit {
        it.copy(trackIds = if (trackId in it.trackIds) it.trackIds - trackId else it.trackIds + trackId)
    }

    fun remove(at: Int) = edit { it.copy(trackIds = it.trackIds.filterIndexed { i, _ -> i != at }) }

    fun move(from: Int, to: Int) = edit {
        if (from !in it.trackIds.indices || to !in it.trackIds.indices) return@edit it
        val ids = it.trackIds.toMutableList()
        ids.add(to, ids.removeAt(from))
        it.copy(trackIds = ids)
    }

    fun rename(name: String) = edit { it.copy(name = name.trim()) }

    fun save() {
        val current = state.value
        viewModelScope.launch {
            store.setPlaylist(current.register, current.shown)
            drafts.update { it - current.register }
        }
    }

    /** Empties a register, including its name and unsaved changes. */
    fun delete(index: Int) {
        viewModelScope.launch {
            store.setPlaylist(index, Playlist())
            drafts.update { it - index }
        }
    }

    private fun edit(change: (Playlist) -> Playlist) {
        val current = state.value
        // Read the draft itself: two quick taps must not both start from the same shown state.
        drafts.update { it + (current.register to change(it[current.register] ?: current.stored)) }
    }
}
