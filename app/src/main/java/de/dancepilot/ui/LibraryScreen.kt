package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType

/** The tracks of the selected dance on the left, the dance tiles (filter) on the right. */
@Composable
fun LibraryScreen(library: LibraryViewModel, onShowTitles: (DanceType) -> Unit, modifier: Modifier = Modifier) {
    val counts by library.counts.collectAsStateWithLifecycle()
    val selected by library.selected.collectAsStateWithLifecycle()
    val tracks by library.tracks.collectAsStateWithLifecycle()

    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            when {
                selected == null -> Text(stringResource(R.string.pick_a_dance), color = HudColors.TextDim, fontSize = 14.sp)
                tracks.isEmpty() -> Text(stringResource(R.string.no_tracks_for_dance), color = HudColors.Warning, fontSize = 14.sp)
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(tracks, key = { it.id }) { track ->
                        TrackRow(track, onFavorite = { library.toggleFavorite(track) })
                        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line.copy(alpha = 0.35f)))
                    }
                }
            }
        }
        DanceColumns { dance, tileModifier ->
            val count = counts[dance.code]
            DanceTile(
                dance = dance,
                info = if (count == null) "0" else "${count.total} ★${count.favorites}",
                available = count != null,
                selected = selected == dance,
                onClick = { library.select(dance) },
                onLongClick = { onShowTitles(dance) },
                modifier = tileModifier,
            )
        }
    }
}

@Composable
fun TrackRow(
    track: TrackEntity,
    onFavorite: () -> Unit,
    /** If set, tapping the title listens to it (and tapping again stops). */
    onListen: (() -> Unit)? = null,
    listening: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(if (listening) HudColors.Accent.copy(alpha = 0.18f) else Color.Transparent)
            .then(
                if (onListen == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(if (listening) R.string.player_stop else R.string.listen),
                        onClick = onListen,
                    )
                },
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onListen != null) {
            Text(
                if (listening) "■" else "▶",
                color = if (listening) HudColors.Accent else HudColors.TextDim,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(32.dp),
            )
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(track.title, color = HudColors.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val bpm = track.bpmSaved?.let { stringResource(R.string.bpm_value, it) }
            Text(
                listOfNotNull(bpm, track.artist).joinToString("  ·  "),
                color = HudColors.TextDim,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HudIconButton(
            description = stringResource(if (track.isFavorite) R.string.favorite_remove else R.string.favorite_add),
            onClick = onFavorite,
        ) {
            Text(
                if (track.isFavorite) "★" else "☆",
                color = if (track.isFavorite) HudColors.Accent else HudColors.Text,
                fontSize = 24.sp,
            )
        }
    }
}
