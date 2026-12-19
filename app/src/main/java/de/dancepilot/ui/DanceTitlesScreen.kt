package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType

/**
 * All titles of one dance over the full width, with a back button. It covers the area between the mode buttons and
 * the player. Tapping a title listens to it, tapping again stops; favourites are set with the star, the tempo with
 * "+/−" beside it. Opened from the
 * playlist tab ([playlist] set), every title has a "+" to add it instead of the star.
 */
@Composable
fun DanceTitlesScreen(
    dance: DanceType,
    library: LibraryViewModel,
    player: PlayerViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    playlist: PlaylistViewModel? = null,
    /** Set when opened from "Zuordnung ändern": every title gets a ⟳ to file it under another dance. */
    onReassign: ((TrackEntity) -> Unit)? = null,
    /** Opens the tempo window for a title; shown next to the star. */
    onTempo: ((TrackEntity) -> Unit)? = null,
) {
    val playlistState = playlist?.state?.collectAsStateWithLifecycle()?.value
    val listeningTo by player.previewId.collectAsStateWithLifecycle()
    // Listening ends with this list: on going back, and when the app leaves the screen.
    DisposableEffect(Unit) { onDispose { player.stopPreview() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.stopPreview() }

    // null until the database has answered, so "no titles" does not flash up first.
    val tracks by remember(dance) { library.tracksOf(dance) }.collectAsState(initial = null)

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HudIconButton(description = stringResource(R.string.back), onClick = onBack) {
                BackIcon(tint = HudColors.Text)
            }
            FitText(
                text = dance.label,
                color = HudColors.Text,
                weight = FontWeight.Bold,
                maxLines = 1,
                maxSp = 20f,
                modifier = Modifier.weight(1f),
            )
        }
        val hint = if (onReassign != null) {
            stringResource(R.string.titles_hint_reassign)
        } else if (playlistState == null) {
            stringResource(R.string.titles_hint)
        } else {
            val name = playlistState.shown.name.ifEmpty { stringResource(R.string.playlist_default, playlistState.register + 1) }
            stringResource(R.string.titles_hint_playlist, name, playlistState.shown.trackIds.size)
        }
        Text(hint, color = HudColors.TextDim, fontSize = 12.sp)
        val list = tracks
        when {
            list == null -> Unit
            list.isEmpty() -> Text(stringResource(R.string.no_tracks_for_dance), color = HudColors.Warning, fontSize = 14.sp)
            else -> LazyColumn(Modifier.weight(1f)) {
                items(list, key = { it.id }) { track ->
                    TrackRow(
                        track,
                        onFavorite = { library.toggleFavorite(track) },
                        onListen = { player.togglePreview(track) },
                        listening = track.id == listeningTo,
                        onAdd = playlist?.let { { it.toggle(track.id) } },
                        added = playlistState?.shown?.trackIds?.contains(track.id) == true,
                        onReassign = onReassign?.let { { it(track) } },
                        onTempo = onTempo?.let { { it(track) } },
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line.copy(alpha = 0.35f)))
                }
            }
        }
    }
}
