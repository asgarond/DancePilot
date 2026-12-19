package de.dancepilot.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.Candidate
import de.dancepilot.data.TrackAdder
import de.dancepilot.domain.DanceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One picked file in the list. */
data class AddItem(
    /** Negative, so it cannot be mistaken for a library track when listening. */
    val id: Long,
    val candidate: Candidate,
    /** Set once the file is in the music folder. */
    val storedAs: DanceType? = null,
    val saving: Boolean = false,
    val failed: Boolean = false,
)

data class AddState(
    val items: List<AddItem> = emptyList(),
    val selected: Long? = null,
    val loading: Boolean = false,
    /** Picked files that could not be taken over. */
    val rejected: Int = 0,
) {
    /** Titles still to be saved whose tag or file name names the dance. */
    val recognised get() = items.filter { it.storedAs == null && !it.saving && it.candidate.suggestion != null }
}

/** The "add titles" screen: picked files wait here until each one has its dance. */
class AddTitlesViewModel(application: Application) : AndroidViewModel(application) {
    private val adder = TrackAdder(application, AppDatabase.get(application))
    private val mutableState = MutableStateFlow(AddState())
    val state: StateFlow<AddState> = mutableState
    private var nextId = -1L

    fun pick(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            mutableState.update { it.copy(loading = true, rejected = 0) }
            for (uri in uris) {
                val candidate = withContext(Dispatchers.IO) {
                    runCatching { adder.stage(uri) }.onFailure { Log.w("DancePilot", "Cannot take over $uri", it) }.getOrNull()
                }
                mutableState.update {
                    if (candidate == null) {
                        it.copy(rejected = it.rejected + 1)
                    } else {
                        it.copy(items = it.items + AddItem(nextId--, candidate))
                    }
                }
            }
            mutableState.update { it.copy(loading = false) }
        }
    }

    fun select(id: Long) {
        mutableState.update { it.copy(selected = id) }
    }

    /** Takes a file off the list. Only the private copy is deleted; the original and a saved title stay. */
    fun remove(id: Long) {
        val item = mutableState.value.items.firstOrNull { it.id == id } ?: return
        if (item.saving) return
        mutableState.update { state ->
            state.copy(items = state.items.filter { it.id != id }, selected = state.selected.takeIf { it != id })
        }
        adder.discard(item.candidate)
    }

    fun store(treeUri: String, id: Long, dance: DanceType, title: String, artist: String) {
        viewModelScope.launch { storeNow(treeUri, id, dance, title, artist) }
    }

    /** Saves every title whose dance was recognised, one after the other, under that dance. */
    fun storeRecognised(treeUri: String) {
        val ids = mutableState.value.recognised.map { it.id }
        viewModelScope.launch {
            for (id in ids) {
                val candidate = mutableState.value.items.firstOrNull { it.id == id }?.candidate ?: continue
                storeNow(treeUri, id, candidate.suggestion ?: continue, candidate.title, candidate.artist)
            }
        }
    }

    private suspend fun storeNow(treeUri: String, id: Long, dance: DanceType, title: String, artist: String) {
        val item = mutableState.value.items.firstOrNull { it.id == id } ?: return
        if (item.saving || item.storedAs != null) return
        change(id) { it.copy(saving = true, failed = false) }
        val ok = withContext(Dispatchers.IO) {
            runCatching { adder.store(Uri.parse(treeUri), item.candidate, dance, title, artist) }
                .onFailure { Log.w("DancePilot", "Cannot save ${item.candidate.originalName}", it) }
                .isSuccess
        }
        change(id) {
            it.copy(
                saving = false,
                failed = !ok,
                storedAs = if (ok) dance else null,
                candidate = if (ok) it.candidate.copy(title = title.trim(), artist = artist.trim()) else it.candidate,
            )
        }
    }

    private fun change(id: Long, edit: (AddItem) -> AddItem) {
        mutableState.update { state -> state.copy(items = state.items.map { if (it.id == id) edit(it) else it }) }
    }

    override fun onCleared() {
        mutableState.value.items.forEach { adder.discard(it.candidate) }
    }
}
