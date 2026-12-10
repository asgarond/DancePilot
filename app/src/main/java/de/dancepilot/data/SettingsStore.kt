package de.dancepilot.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.dancepilot.domain.DanceSequence
import de.dancepilot.domain.PlayMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** App settings kept in DataStore: the chosen music folder (specification 3.1) the play mode (5.2) and the five dance sequences (6). */
class SettingsStore(private val context: Context) {
    private val sourceTreeKey = stringPreferencesKey("source_tree_uri")
    private val playModeKey = stringPreferencesKey("play_mode")

    /** The `content://` tree URI chosen through the Storage Access Framework, or null. */
    val sourceTreeUri: Flow<String?> = context.settingsDataStore.data.map { it[sourceTreeKey] }

    /** What happens when a track ends. Playing the whole list is the default. */
    val playMode: Flow<PlayMode> = context.settingsDataStore.data.map { prefs ->
        PlayMode.entries.firstOrNull { it.name == prefs[playModeKey] } ?: PlayMode.PLAY_ALL
    }

    suspend fun setPlayMode(value: PlayMode) {
        context.settingsDataStore.edit { it[playModeKey] = value.name }
    }

    /** The five sequence registers; an unused one is an empty sequence. */
    val sequences: Flow<List<DanceSequence>> = context.settingsDataStore.data.map { prefs ->
        List(DanceSequence.REGISTERS) { DanceSequence.decode(prefs[sequenceNameKey(it)], prefs[sequenceDancesKey(it)]) }
    }

    suspend fun setSequence(register: Int, value: DanceSequence) {
        context.settingsDataStore.edit {
            it[sequenceNameKey(register)] = value.name
            it[sequenceDancesKey(register)] = value.encodeDances()
        }
    }

    private fun sequenceNameKey(register: Int) = stringPreferencesKey("sequence_${register + 1}_name")

    private fun sequenceDancesKey(register: Int) = stringPreferencesKey("sequence_${register + 1}_dances")

    suspend fun setSourceTreeUri(value: String) {
        context.settingsDataStore.edit { it[sourceTreeKey] = value }
    }
}
