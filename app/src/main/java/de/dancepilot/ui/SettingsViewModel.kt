package de.dancepilot.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.data.AppDatabase
import de.dancepilot.data.FolderOrganizer
import de.dancepilot.data.LibraryImporter
import de.dancepilot.data.LibraryResult
import de.dancepilot.data.MusicFolder
import de.dancepilot.data.OrganizePlan
import de.dancepilot.data.OrganizeResult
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

/** Tidying the music folder after it was chosen. */
sealed interface OrganizeState {
    data object Idle : OrganizeState

    data class Ask(val treeUri: String, val plan: OrganizePlan) : OrganizeState

    data class Running(val done: Int, val total: Int) : OrganizeState

    data class Done(val result: OrganizeResult) : OrganizeState

    data object Failed : OrganizeState
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SettingsStore(application)
    private val importer = LibraryImporter(application, AppDatabase.get(application))
    private val organizer = FolderOrganizer(application)
    private var scanJob: Job? = null

    /** A folder that was just chosen: tidying is offered once it has been read. */
    private var justChosen: String? = null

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

    private val _organizeState = MutableStateFlow<OrganizeState>(OrganizeState.Idle)
    val organizeState: StateFlow<OrganizeState> = _organizeState

    private suspend fun offerOrganizing(uri: String) {
        if (!MusicFolder.describe(getApplication(), uri).canWrite) return
        val plan = withContext(Dispatchers.IO) { runCatching { organizer.plan(Uri.parse(uri)) }.getOrNull() }
        if (plan != null && !plan.isEmpty) _organizeState.value = OrganizeState.Ask(uri, plan)
    }

    /** Carries out the offered plan; [onMoved] gets the id of every title whose file moved. */
    fun organize(onMoved: (Long) -> Unit) {
        val ask = _organizeState.value as? OrganizeState.Ask ?: return
        _organizeState.value = OrganizeState.Running(0, ask.plan.files.size)
        viewModelScope.launch {
            _organizeState.value = withContext(Dispatchers.IO) {
                runCatching {
                    organizer.run(
                        treeUri = Uri.parse(ask.treeUri),
                        plan = ask.plan,
                        onProgress = { done, total -> _organizeState.value = OrganizeState.Running(done, total) },
                        onMoved = { withContext(Dispatchers.Main) { onMoved(it) } },
                    )
                }.onFailure { Log.w("DancePilot", "Cannot tidy the folder", it) }
                    .fold({ OrganizeState.Done(it) }, { OrganizeState.Failed })
            }
            scan(ask.treeUri)
        }
    }

    fun closeOrganizing() {
        _organizeState.value = OrganizeState.Idle
    }

    fun setFolder(uri: String) {
        justChosen = uri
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
            if (state is ScanState.Done && justChosen == uri) {
                justChosen = null
                offerOrganizing(uri)
            }
        }
    }
}
