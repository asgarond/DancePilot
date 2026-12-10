package de.dancepilot.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** App settings kept in DataStore. Only the chosen music folder for now (specification 3.1). */
class SettingsStore(private val context: Context) {
    private val sourceTreeKey = stringPreferencesKey("source_tree_uri")

    /** The `content://` tree URI chosen through the Storage Access Framework, or null. */
    val sourceTreeUri: Flow<String?> = context.settingsDataStore.data.map { it[sourceTreeKey] }

    suspend fun setSourceTreeUri(value: String) {
        context.settingsDataStore.edit { it[sourceTreeKey] = value }
    }
}
