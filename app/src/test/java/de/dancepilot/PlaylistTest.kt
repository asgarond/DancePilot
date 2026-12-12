package de.dancepilot

import de.dancepilot.domain.Playlist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistTest {
    @Test
    fun theExactOrderSurvivesStoring() {
        val playlist = Playlist("Abschlussball", listOf(12, 5, 7, 5))
        assertEquals(playlist, Playlist.decode(playlist.name, playlist.encodeTracks()))
    }

    @Test
    fun missingOrBrokenContentGivesAnEmptyOrShorterPlaylist() {
        assertTrue(Playlist.decode(null, null).isEmpty)
        assertTrue(Playlist.decode("x", "").isEmpty)
        assertEquals(listOf(3L), Playlist.decode("", "a,3,").trackIds)
    }
}
