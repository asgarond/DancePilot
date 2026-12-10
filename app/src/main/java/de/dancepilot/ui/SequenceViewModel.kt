package de.dancepilot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.data.SettingsStore
import de.dancepilot.domain.DanceSequence
import de.dancepilot.domain.DanceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the sequence screen shows for the selected register. */
data class SequenceState(
    val register: Int = 0,
    /** The sequence as edited, which may differ from the stored one. */
    val shown: DanceSequence = DanceSequence(),
    /** The stored sequence of this register. */
    val stored: DanceSequence = DanceSequence(),
    /** Which registers hold a stored sequence. */
    val occupied: List<Boolean> = List(DanceSequence.REGISTERS) { false },
) {
    val unsaved: Boolean get() = shown != stored
}

/** The five sequence registers. Unsaved changes are kept per register while the app runs. */
class SequenceViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val register = MutableStateFlow(0)
    private val drafts = MutableStateFlow<Map<Int, DanceSequence>>(emptyMap())

    val state: StateFlow<SequenceState> = combine(store.sequences, register, drafts) { stored, index, edits ->
        SequenceState(
            register = index,
            shown = edits[index] ?: stored[index],
            stored = stored[index],
            occupied = stored.map { !it.isEmpty },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SequenceState())

    fun select(index: Int) {
        register.value = index
    }

    fun add(dance: DanceType) = edit { it.copy(dances = it.dances + dance) }

    fun remove(at: Int) = edit { it.copy(dances = it.dances.filterIndexed { i, _ -> i != at }) }

    fun move(from: Int, to: Int) = edit {
        if (from !in it.dances.indices || to !in it.dances.indices) return@edit it
        val dances = it.dances.toMutableList()
        dances.add(to, dances.removeAt(from))
        it.copy(dances = dances)
    }

    fun rename(name: String) = edit { it.copy(name = name.trim()) }

    fun save() {
        val current = state.value
        viewModelScope.launch {
            store.setSequence(current.register, current.shown)
            drafts.update { it - current.register }
        }
    }

    /** Empties a register, including its name and unsaved changes. */
    fun delete(index: Int) {
        viewModelScope.launch {
            store.setSequence(index, DanceSequence())
            drafts.update { it - index }
        }
    }

    private fun edit(change: (DanceSequence) -> DanceSequence) {
        val current = state.value
        // Read the draft itself: two quick taps must not both start from the same shown state.
        drafts.update { it + (current.register to change(it[current.register] ?: current.stored)) }
    }
}
