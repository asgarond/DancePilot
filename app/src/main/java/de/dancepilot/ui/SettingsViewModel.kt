package de.dancepilot.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.LibraryImporter
import de.dancepilot.data.LibraryResult
import de.dancepilot.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ScanState {
    data object Idle : ScanState

    /** [reading] false: walking the folders ([done] files, [folders] folders so far). True: reading tags ([done] of [total]). */
    data class Running(val reading: Boolean, val done: Int, val total: Int, val folders: Int) : ScanState

    data class Done(val result: LibraryResult) : ScanState

    data object Failed : ScanState
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val importer = LibraryImporter(application, AppDatabase.get(application))
    private var scanJob: Job? = null

    /** The chosen music folder; null until the user picks one. */
    val folderUri: StateFlow<String?> =
        store.sourceTreeUri.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val keepScreenOn: StateFlow<Boolean> =
        store.keepScreenOn.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setKeepScreenOn(value: Boolean) {
        viewModelScope.launch { store.setKeepScreenOn(value) }
    }

    val announce: StateFlow<Boolean> =
        store.announce.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setAnnounce(value: Boolean) {
        viewModelScope.launch { store.setAnnounce(value) }
    }

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState

    fun setFolder(uri: String) {
        viewModelScope.launch {
            store.setSourceTreeUri(uri)
            scan(uri)
        }
    }

    /** Reads the folder and all its sub folders into the library, in the background. */
    fun scan(uri: String) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _scanState.value = ScanState.Running(reading = false, done = 0, total = 0, folders = 0)
            val state = withContext(Dispatchers.IO) {
                runCatching {
                    importer.import(
                        treeUri = Uri.parse(uri),
                        onWalk = { files, folders -> _scanState.value = ScanState.Running(false, files, 0, folders) },
                        onTags = { done, total -> _scanState.value = ScanState.Running(true, done, total, 0) },
                    )
                }.fold({ ScanState.Done(it) }, { ScanState.Failed })
            }
            _scanState.value = state
        }
    }
}
