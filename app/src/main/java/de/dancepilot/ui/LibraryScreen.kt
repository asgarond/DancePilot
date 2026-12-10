package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.data.DanceCount
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType

/** Dance tiles on top (filter), the tracks of the selected dance below. */
@Composable
fun LibraryScreen(library: LibraryViewModel, modifier: Modifier = Modifier) {
    val counts by library.counts.collectAsStateWithLifecycle()
    val selected by library.selected.collectAsStateWithLifecycle()
    val tracks by library.tracks.collectAsStateWithLifecycle()

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DanceType.entries.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { dance ->
                    DanceTile(
                        dance = dance,
                        count = counts[dance.code],
                        selected = selected == dance,
                        onClick = { library.select(dance) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        when {
            selected == null -> Text(stringResource(R.string.pick_a_dance), color = HudColors.TextDim, fontSize = 14.sp)
            tracks.isEmpty() -> Text(stringResource(R.string.no_tracks_for_dance), color = HudColors.Warning, fontSize = 14.sp)
            else -> LazyColumn(Modifier.weight(1f, fill = false)) {
                items(tracks, key = { it.id }) { track ->
                    TrackRow(track, onFavorite = { library.toggleFavorite(track) })
                    Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line.copy(alpha = 0.35f)))
                }
            }
        }
    }
}

@Composable
private fun DanceTile(
    dance: DanceType,
    count: DanceCount?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = ChamferShape(8.dp)
    val countText = if (count == null) "0" else "${count.total}  ★${count.favorites}"
    Column(
        modifier
            .heightIn(min = 88.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
            .border(if (selected) 2.dp else 1.dp, if (selected) HudColors.Accent else HudColors.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(dance.code, color = HudColors.Text, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1, softWrap = false)
        FitText(
            text = dance.label,
            color = HudColors.TextDim,
            weight = FontWeight.Normal,
            maxLines = 2,
            maxSp = 11f,
            oneLineMinSp = 9f,
            minSp = 8f,
            textAlign = TextAlign.Center,
        )
        Text(
            countText,
            color = if (count == null) HudColors.TextDim else HudColors.Accent,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp),
        )
    }
}

@Composable
private fun TrackRow(track: TrackEntity, onFavorite: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(track.title, color = HudColors.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist.orEmpty(), color = HudColors.TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
