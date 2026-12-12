package de.dancepilot

import de.dancepilot.domain.DanceSequence
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.ImportMode
import de.dancepilot.domain.LocalTrack
import de.dancepilot.domain.Playlist
import de.dancepilot.domain.SettingsBundle
import de.dancepilot.domain.SettingsBundle.BundlePlaylist
import de.dancepilot.domain.SettingsBundle.TrackSetting
import de.dancepilot.domain.planImport
import de.dancepilot.domain.trackKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTransferTest {
    private val perfect = TrackSetting("VWZ", "Perfect", "Ed Sheeran", 180, true)
    private val angel = TrackSetting("SWZ", "Angel\tTab", "Sarah \\ McLachlan\nx", null, true)
    private val bundle = SettingsBundle(
        tracks = listOf(perfect, angel),
        sequences = listOf(DanceSequence("Turnier", listOf(DanceType.fromCode("SWZ")!!, DanceType.fromCode("TGO")!!))) +
            List(4) { DanceSequence() },
        playlists = listOf(BundlePlaylist("Abend", listOf(1, 0))) + List(4) { BundlePlaylist("", emptyList()) },
    )

    @Test
    fun roundTripKeepsEverythingIncludingTabsAndBackslashes() {
        val back = SettingsBundle.fromBytes(bundle.toBytes())
        assertEquals(bundle.tracks, back.tracks)
        assertEquals(bundle.sequences, back.sequences)
        assertEquals(bundle.playlists, back.playlists)
    }

    @Test(expected = IllegalArgumentException::class)
    fun foreignTextIsRejected() {
        SettingsBundle.decode("hello\nworld")
    }

    @Test
    fun keyIgnoresCaseAndSpaces() {
        assertEquals(trackKey("VWZ", "Perfect", "Ed Sheeran"), trackKey("VWZ", " perfect ", "ed  sheeran"))
    }

    private val localPerfect = LocalTrack(10, perfect.key, 190, false)
    private val localAngel = LocalTrack(11, angel.key, null, false)
    private val ownSequences = listOf(DanceSequence("Eigene", listOf(DanceType.fromCode("CHA")!!))) + List(4) { DanceSequence() }
    private val noPlaylists = List(5) { Playlist() }

    @Test
    fun allReplacesTemposFavouritesAndRegisters() {
        val plan = planImport(bundle, listOf(localPerfect, localAngel), ownSequences, noPlaylists, ImportMode.ALL)
        assertEquals(mapOf(10L to 180), plan.tempos)
        assertEquals(mapOf(10L to true, 11L to true), plan.favorites)
        assertEquals("Turnier", plan.sequences[0]?.name)
        assertEquals(Playlist("Abend", listOf(11, 10)), plan.playlists[0])
        assertEquals(0, plan.notFound)
    }

    @Test
    fun onlyUnadjustedKeepsOwnTempoAndFilledRegisters() {
        val plan = planImport(bundle, listOf(localPerfect, localAngel), ownSequences, noPlaylists, ImportMode.ONLY_UNADJUSTED)
        assertTrue(plan.tempos.isEmpty())
        assertEquals(mapOf(10L to true, 11L to true), plan.favorites)
        assertTrue(plan.sequences.isEmpty())
        assertEquals(Playlist("Abend", listOf(11, 10)), plan.playlists[0])
    }

    @Test
    fun onlyUnadjustedTakesTempoWhereNoneIsSet() {
        val plan = planImport(bundle, listOf(localPerfect.copy(bpmSaved = null)), ownSequences, noPlaylists, ImportMode.ONLY_UNADJUSTED)
        assertEquals(mapOf(10L to 180), plan.tempos)
    }

    @Test
    fun onlyUnadjustedNeverRemovesAFavourite() {
        val sentNotFav = bundle.copy(tracks = listOf(perfect.copy(favorite = false)))
        val plan = planImport(sentNotFav, listOf(localPerfect.copy(favorite = true)), ownSequences, noPlaylists, ImportMode.ONLY_UNADJUSTED)
        assertTrue(plan.favorites.isEmpty())
    }

    @Test
    fun missingTitlesAreCountedAndLeftOutOfPlaylists() {
        val plan = planImport(bundle, listOf(localPerfect), ownSequences, noPlaylists, ImportMode.ALL)
        assertEquals(1, plan.notFound)
        assertEquals(Playlist("Abend", listOf(10)), plan.playlists[0])
    }
}
