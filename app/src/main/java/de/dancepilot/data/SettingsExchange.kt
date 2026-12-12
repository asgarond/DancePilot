package de.dancepilot.data

import android.content.Context
import androidx.room.withTransaction
import de.dancepilot.domain.ImportMode
import de.dancepilot.domain.ImportPlan
import de.dancepilot.domain.LocalTrack
import de.dancepilot.domain.SettingsBundle
import de.dancepilot.domain.SettingsBundle.BundlePlaylist
import de.dancepilot.domain.SettingsBundle.TrackSetting
import de.dancepilot.domain.planImport
import de.dancepilot.domain.trackKey
import kotlinx.coroutines.flow.first

/** Collects the user's data of this device into a [SettingsBundle], and imports one from another device. */
class SettingsExchange(context: Context) {
    private val db = AppDatabase.get(context)
    private val dao = db.tracks()
    private val settings = SettingsStore(context)

    suspend fun export(): SettingsBundle {
        val sequences = settings.sequences.first()
        val playlists = settings.playlists.first()
        val tracks = dao.forExport(playlists.flatMap { it.trackIds }.distinct())
        val position = tracks.withIndex().associate { it.value.id to it.index }
        return SettingsBundle(
            tracks = tracks.map { TrackSetting(it.danceCode, it.title, it.artist.orEmpty(), it.bpmSaved, it.isFavorite) },
            sequences = sequences,
            playlists = playlists.map { p -> BundlePlaylist(p.name, p.trackIds.mapNotNull { position[it] }) },
        )
    }

    suspend fun import(bundle: SettingsBundle, mode: ImportMode): ImportPlan {
        val local = dao.allAvailable().map { LocalTrack(it.id, trackKey(it.danceCode, it.title, it.artist), it.bpmSaved, it.isFavorite) }
        val plan = planImport(bundle, local, settings.sequences.first(), settings.playlists.first(), mode)
        db.withTransaction {
            plan.tempos.forEach { (id, bpm) -> dao.setBpmSaved(id, bpm) }
            plan.favorites.forEach { (id, favorite) -> dao.setFavorite(id, favorite) }
        }
        plan.sequences.forEach { (register, sequence) -> settings.setSequence(register, sequence) }
        plan.playlists.forEach { (register, playlist) -> settings.setPlaylist(register, playlist) }
        return plan
    }
}
