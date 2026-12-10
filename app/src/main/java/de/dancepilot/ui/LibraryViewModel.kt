package de.dancepilot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.DanceCount
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The music library for the screens: counts per dance, the titles of a dance and the favourite toggle. */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.get(application).tracks()

    val counts: StateFlow<Map<String, DanceCount>> = dao.observeCounts()
        .map { list -> list.associateBy { it.danceCode } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun tracksOf(dance: DanceType): Flow<List<TrackEntity>> = dao.observeByDance(dance.code)

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch { dao.setFavorite(track.id, !track.isFavorite) }
    }
}
