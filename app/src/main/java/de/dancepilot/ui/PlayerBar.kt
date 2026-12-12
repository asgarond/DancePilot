package de.dancepilot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.PlayMode
import de.dancepilot.domain.formatTime

private enum class Transport { Previous, Play, Pause, Stop, Next }

/**
 * Player zone, shown while the queue has entries (specification 8): under every mode in portrait, or with [side] as a
 * column at the right in landscape on a tablet, with larger text and a taller waveform.
 */
@Composable
fun PlayerBar(player: PlayerViewModel, onTempo: () -> Unit, modifier: Modifier = Modifier, side: Boolean = false) {
    val state by player.state.collectAsStateWithLifecycle()
    val playMode by player.playMode.collectAsStateWithLifecycle()
    val waveform by player.waveform.collectAsStateWithLifecycle()
    val savedTempos by player.savedTempos.collectAsStateWithLifecycle()
    val current = state.current ?: return
    // Times are shown as they pass in the room, so they depend on the playing speed.
    val elapsed = (state.positionMs / state.speed).toLong()
    val remaining = ((state.durationMs - state.positionMs).coerceAtLeast(0) / state.speed).toLong()
    val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f

    val big = if (side) 1.25f else 1f
    // On short phones the bar gets lower, so the lists above keep more lines.
    val short = LocalShortLayout.current && !side
    val outer = if (side) modifier.fillMaxHeight() else modifier.fillMaxWidth()
    Box(outer.background(HudColors.PanelBottom)) {
        // The line towards the content: above the bar in portrait, left of the column in landscape.
        if (side) {
            Box(Modifier.fillMaxHeight().width(1.dp).background(HudColors.Line))
        } else {
            Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line))
        }
        Column(
            Modifier.padding(horizontal = if (side) 20.dp else 12.dp, vertical = if (side) 16.dp else if (short) 4.dp else 6.dp)
                .then(if (side) Modifier.fillMaxHeight() else Modifier),
            verticalArrangement = Arrangement.spacedBy(if (side) 14.dp else if (short) 2.dp else 4.dp),
        ) {
            // In the side column the cover sits at the top; title, times, waveform and controls follow at the bottom edge.
            if (side) {
                val cover by player.cover.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                    cover?.let {
                        Image(
                            bitmap = it,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            // As large as fits, at the top, with the HUD corners on the picture itself.
                            modifier = Modifier
                                .fillMaxSize()
                                .wrapContentSize(Alignment.TopCenter)
                                .aspectRatio(it.width.toFloat() / it.height.coerceAtLeast(1))
                                .clip(ChamferShape(10.dp)),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(current.dance?.code, current.title, current.artist.ifEmpty { null }).joinToString("  ·  "),
                    color = HudColors.Text,
                    fontWeight = FontWeight.Medium,
                    fontSize = (15 * big).sp,
                    maxLines = if (side) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                HudIconButton(
                    description = stringResource(R.string.tempo_change),
                    onClick = onTempo,
                    modifier = Modifier.size(width = 56.dp, height = if (short) 34.dp else 40.dp),
                ) {
                    Text("+/−", color = HudColors.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, softWrap = false)
                }
            }
            if (state.failed) {
                Text(stringResource(R.string.playback_failed), color = HudColors.Warning, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(elapsed), color = HudColors.TextDim, fontSize = (13 * big).sp)
                Text(
                    savedTempos[current.trackId]?.let { stringResource(R.string.bpm_value, it) }.orEmpty(),
                    color = HudColors.Accent,
                    fontSize = (13 * big).sp,
                )
                Text("-" + formatTime(remaining), color = HudColors.TextDim, fontSize = (13 * big).sp)
            }
            WaveformView(waveform = waveform, fraction = fraction, onSeek = player::seekTo, height = if (side) 120.dp else if (short) 34.dp else 48.dp)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Larger targets in the side column, where there is room for them.
                val button = when {
                    side -> Modifier.weight(1f).height(64.dp)
                    short -> Modifier.weight(1f).height(40.dp)
                    else -> Modifier.weight(1f)
                }
                val glyph = if (side) 28.dp else if (short) 18.dp else 20.dp
                TransportButton(Transport.Previous, stringResource(R.string.player_previous), player::previous, button, glyph)
                TransportButton(
                    if (state.isPlaying) Transport.Pause else Transport.Play,
                    stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                    player::playPause,
                    button,
                    glyph,
                )
                TransportButton(Transport.Stop, stringResource(R.string.player_stop), player::stop, button, glyph)
                TransportButton(Transport.Next, stringResource(R.string.player_next), player::next, button, glyph)
                val (icon, description) = when (playMode) {
                    PlayMode.PLAY_ALL -> R.drawable.ic_mode_all to R.string.play_mode_all
                    PlayMode.REPEAT_ONE -> R.drawable.ic_mode_one to R.string.play_mode_one
                    PlayMode.STOP_AFTER -> R.drawable.ic_mode_stop to R.string.play_mode_stop
                }
                HudIconButton(description = stringResource(description), onClick = player::cyclePlayMode, modifier = button) {
                    Icon(painterResource(icon), stringResource(description), tint = HudColors.Text, modifier = Modifier.size(if (side) 36.dp else if (short) 24.dp else 28.dp))
                }
            }
        }
    }
}

@Composable
private fun TransportButton(kind: Transport, description: String, onClick: () -> Unit, modifier: Modifier, glyph: Dp) {
    HudIconButton(description = description, onClick = onClick, modifier = modifier) {
        Canvas(Modifier.size(glyph)) {
            val w = size.width
            val h = size.height
            val color = if (kind == Transport.Play || kind == Transport.Pause) HudColors.Accent else HudColors.Text
            fun triangle(from: Float, to: Float) = drawPath(
                Path().apply {
                    moveTo(from, 0f)
                    lineTo(to, h / 2f)
                    lineTo(from, h)
                    close()
                },
                color,
            )
            fun bar(x: Float, width: Float) = drawRect(color, Offset(x, 0f), Size(width, h))
            when (kind) {
                Transport.Play -> triangle(w * 0.15f, w)
                Transport.Pause -> {
                    bar(w * 0.15f, w * 0.25f)
                    bar(w * 0.60f, w * 0.25f)
                }
                Transport.Stop -> drawRect(color, Offset(w * 0.1f, h * 0.1f), Size(w * 0.8f, h * 0.8f))
                Transport.Previous -> {
                    bar(0f, w * 0.18f)
                    triangle(w, w * 0.22f)
                }
                Transport.Next -> {
                    triangle(0f, w * 0.78f)
                    bar(w * 0.82f, w * 0.18f)
                }
            }
        }
    }
}
