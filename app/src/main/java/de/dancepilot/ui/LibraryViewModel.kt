package de.dancepilot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.DanceCount
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the library screen shows: counts per dance, the tracks of the selected dance and the favourite toggle. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.get(application).tracks()

    val selected = MutableStateFlow<DanceType?>(null)

    val counts: StateFlow<Map<String, DanceCount>> = dao.observeCounts()
        .map { list -> list.associateBy { it.danceCode } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val tracks: StateFlow<List<TrackEntity>> = selected
        .flatMapLatest { dance -> if (dance == null) flowOf(emptyList()) else dao.observeByDance(dance.code) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val withoutDance: StateFlow<Int> = dao.observeWithoutDance()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun tracksOf(dance: DanceType): Flow<List<TrackEntity>> = dao.observeByDance(dance.code)

    fun select(dance: DanceType) {
        selected.value = dance
    }

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch { dao.setFavorite(track.id, !track.isFavorite) }
    }
}
