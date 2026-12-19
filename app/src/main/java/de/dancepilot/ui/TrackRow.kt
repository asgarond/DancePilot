package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.dancepilot.R
import de.dancepilot.data.TrackEntity

/** One title with its star, as shown in the title list of a dance. */
@Composable
fun TrackRow(
    track: TrackEntity,
    onFavorite: () -> Unit,
    /** If set, tapping the title listens to it (and tapping again stops). */
    onListen: (() -> Unit)? = null,
    listening: Boolean = false,
    /** If set, a "+" adds the title to a playlist, or takes it out when [added]; the star is then left out. */
    onAdd: (() -> Unit)? = null,
    added: Boolean = false,
    /** If set, a ⟳ files the title under another dance; star and "+" are then left out. */
    onReassign: (() -> Unit)? = null,
    /** If set, a "+/−" left of the star opens the tempo window for the title. */
    onTempo: (() -> Unit)? = null,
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
                if (listening) "■" else PLAY_GLYPH,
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
        // Picking titles for a playlist shows a "+" in place of the favourite star, changing the dance a ⟳.
        if (onReassign != null) {
            HudIconButton(description = stringResource(R.string.reassign_action), onClick = onReassign) {
                ReassignIcon(tint = HudColors.Text)
            }
        } else if (onAdd != null) {
            HudIconButton(
                description = stringResource(if (added) R.string.instant_remove else R.string.add),
                onClick = onAdd,
            ) {
                Text(
                    "+",
                    color = if (added) HudColors.Accent else HudColors.Text,
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                )
            }
        } else {
            if (onTempo != null) {
                HudIconButton(
                    description = stringResource(R.string.tempo_change),
                    onClick = onTempo,
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text("+/−", color = HudColors.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, softWrap = false)
                }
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
}

/**
 * The play triangle as text. The variation selector U+FE0E asks for the plain text form; without it Android 9 draws
 * a blue emoji.
 */
const val PLAY_GLYPH = "\u25B6\uFE0E"
