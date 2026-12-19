package de.dancepilot.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.dancepilot.domain.DanceSequence
import de.dancepilot.domain.PlayMode
import de.dancepilot.domain.Playlist
import de.dancepilot.domain.SavedQueue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** App settings kept in DataStore: the chosen music folder (specification 3.1) the play mode (5.2), the five dance sequences (6) and the five playlists (7). */
class SettingsStore(private val context: Context) {
    private val sourceTreeKey = stringPreferencesKey("source_tree_uri")
    private val playModeKey = stringPreferencesKey("play_mode")
    private val keepScreenOnKey = booleanPreferencesKey("keep_screen_on")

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

    /** The five playlist registers; an unused one is an empty playlist. */
    val playlists: Flow<List<Playlist>> = context.settingsDataStore.data.map { prefs ->
        List(Playlist.REGISTERS) { Playlist.decode(prefs[playlistNameKey(it)], prefs[playlistTracksKey(it)]) }
    }

    suspend fun setPlaylist(register: Int, value: Playlist) {
        context.settingsDataStore.edit {
            it[playlistNameKey(register)] = value.name
            it[playlistTracksKey(register)] = value.encodeTracks()
        }
    }

    private fun playlistNameKey(register: Int) = stringPreferencesKey("playlist_${register + 1}_name")

    private fun playlistTracksKey(register: Int) = stringPreferencesKey("playlist_${register + 1}_tracks")

    private fun sequenceNameKey(register: Int) = stringPreferencesKey("sequence_${register + 1}_name")

    private fun sequenceDancesKey(register: Int) = stringPreferencesKey("sequence_${register + 1}_dances")

    /** Whether the screen stays on while music plays. Off by default. */
    val keepScreenOn: Flow<Boolean> = context.settingsDataStore.data.map { it[keepScreenOnKey] ?: false }

    suspend fun setKeepScreenOn(value: Boolean) {
        context.settingsDataStore.edit { it[keepScreenOnKey] = value }
    }

    private val announceKey = booleanPreferencesKey("announce_dance")

    /** Whether a voice calls out the dance when a title starts. Off by default. */
    val announce: Flow<Boolean> = context.settingsDataStore.data.map { it[announceKey] ?: false }

    suspend fun setAnnounce(value: Boolean) {
        context.settingsDataStore.edit { it[announceKey] = value }
    }

    private val endlessKey = booleanPreferencesKey("endless_shuffle")

    /** The endless shuffle is on: the playback service keeps appending dances, fast and slow in turn. */
    val endless: Flow<Boolean> = context.settingsDataStore.data.map { it[endlessKey] ?: false }

    suspend fun setEndless(value: Boolean) {
        context.settingsDataStore.edit { it[endlessKey] = value }
    }

    private val queueKey = stringPreferencesKey("queue_entries")
    private val queueIndexKey = intPreferencesKey("queue_index")
    private val queuePositionKey = longPreferencesKey("queue_position")

    /** The playing queue as it was when the app was last used. */
    suspend fun savedQueue(): SavedQueue {
        val prefs = context.settingsDataStore.data.first()
        return SavedQueue.decode(prefs[queueKey], prefs[queueIndexKey], prefs[queuePositionKey])
    }

    suspend fun setSavedQueue(value: SavedQueue) {
        context.settingsDataStore.edit {
            it[queueKey] = value.encodeEntries()
            it[queueIndexKey] = value.index
            it[queuePositionKey] = value.positionMs
        }
    }

    suspend fun setSourceTreeUri(value: String) {
        context.settingsDataStore.edit { it[sourceTreeKey] = value }
    }
}
