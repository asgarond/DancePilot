package de.dancepilot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.PlayMode
import de.dancepilot.domain.formatTime

private enum class Transport { Previous, Play, Pause, Stop, Next }

/** Player zone, shown under every mode while the queue has entries (specification 8). */
@Composable
fun PlayerBar(player: PlayerViewModel, onTempo: () -> Unit, modifier: Modifier = Modifier) {
    val state by player.state.collectAsStateWithLifecycle()
    val playMode by player.playMode.collectAsStateWithLifecycle()
    val waveform by player.waveform.collectAsStateWithLifecycle()
    val savedTempos by player.savedTempos.collectAsStateWithLifecycle()
    val current = state.current ?: return
    // Times are shown as they pass in the room, so they depend on the playing speed.
    val elapsed = (state.positionMs / state.speed).toLong()
    val remaining = ((state.durationMs - state.positionMs).coerceAtLeast(0) / state.speed).toLong()
    val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f

    Column(modifier.fillMaxWidth().background(HudColors.PanelBottom)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line))
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(current.dance?.code, current.title, current.artist.ifEmpty { null }).joinToString("  ·  "),
                    color = HudColors.Text,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                HudIconButton(
                    description = stringResource(R.string.tempo_change),
                    onClick = onTempo,
                    modifier = Modifier.size(width = 56.dp, height = 40.dp),
                ) {
                    Text("+/−", color = HudColors.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, softWrap = false)
                }
            }
            if (state.failed) {
                Text(stringResource(R.string.playback_failed), color = HudColors.Warning, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(elapsed), color = HudColors.TextDim, fontSize = 13.sp)
                Text(
                    savedTempos[current.trackId]?.let { stringResource(R.string.bpm_value, it) }.orEmpty(),
                    color = HudColors.Accent,
                    fontSize = 13.sp,
                )
                Text("-" + formatTime(remaining), color = HudColors.TextDim, fontSize = 13.sp)
            }
            WaveformView(waveform = waveform, fraction = fraction, onSeek = player::seekTo)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val button = Modifier.weight(1f)
                TransportButton(Transport.Previous, stringResource(R.string.player_previous), player::previous, button)
                TransportButton(
                    if (state.isPlaying) Transport.Pause else Transport.Play,
                    stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play),
                    player::playPause,
                    button,
                )
                TransportButton(Transport.Stop, stringResource(R.string.player_stop), player::stop, button)
                TransportButton(Transport.Next, stringResource(R.string.player_next), player::next, button)
                val (icon, description) = when (playMode) {
                    PlayMode.PLAY_ALL -> R.drawable.ic_mode_all to R.string.play_mode_all
                    PlayMode.REPEAT_ONE -> R.drawable.ic_mode_one to R.string.play_mode_one
                    PlayMode.STOP_AFTER -> R.drawable.ic_mode_stop to R.string.play_mode_stop
                }
                HudIconButton(description = stringResource(description), onClick = player::cyclePlayMode, modifier = button) {
                    Icon(painterResource(icon), stringResource(description), tint = HudColors.Text, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

@Composable
private fun TransportButton(kind: Transport, description: String, onClick: () -> Unit, modifier: Modifier) {
    HudIconButton(description = description, onClick = onClick, modifier = modifier) {
        Canvas(Modifier.size(20.dp)) {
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
