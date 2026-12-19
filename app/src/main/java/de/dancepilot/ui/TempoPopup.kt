package de.dancepilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import kotlin.math.roundToInt

/** Tempo of the current track, opened from the player. Closes when the next title starts. */
@Composable
fun TempoPopup(player: PlayerViewModel, onClose: () -> Unit) {
    val state by player.state.collectAsStateWithLifecycle()
    // The popup belongs to the title it was opened for.
    val openedFor = remember { state.current?.trackId }
    // The next title started: nothing left to change here.
    if (openedFor == null || state.current?.trackId != openedFor) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    TempoPopup(player, openedFor, fromList = false, onClose = onClose)
}

/**
 * Tempo of one title: minus, beats per minute, plus, and save below. A change is heard at once with the pitch
 * unchanged, if the title is playing. Closing without saving (tap beside it, or back) returns to the saved tempo.
 *
 * @param fromList opened from a title list: the title need not be playing, so its name and a button to listen are shown
 */
@Composable
fun TempoPopup(player: PlayerViewModel, trackId: Long, fromList: Boolean, onClose: () -> Unit) {
    val state by player.state.collectAsStateWithLifecycle()
    val unknown by player.tempoUnknown.collectAsStateWithLifecycle()
    val listeningTo by player.previewId.collectAsStateWithLifecycle()
    val track by remember(trackId) { player.observeTrack(trackId) }.collectAsStateWithLifecycle(initialValue = null)
    val original = track?.originalBpm
    var chosen by remember(trackId) { mutableStateOf<Int?>(null) }
    val bpm = chosen ?: track?.bpmSaved ?: original?.roundToInt()

    // The player measures its current title itself.
    val isCurrent = state.current?.trackId == trackId
    LaunchedEffect(trackId, isCurrent) { if (!isCurrent) player.measureTempo(trackId) }

    // Runs however the popup goes away, unless the tried tempo was saved.
    var saved by remember(trackId) { mutableStateOf(false) }
    val tried by rememberUpdatedState(track?.takeIf { chosen != null })
    DisposableEffect(trackId) { onDispose { if (!saved) tried?.let { player.restoreTempo(it) } } }
    BackHandler { onClose() }

    fun step(by: Int) {
        val t = track ?: return
        if (bpm == null || original == null) return
        val next = (bpm + by).coerceIn((original * 0.7).roundToInt(), (original * 1.3).roundToInt())
        chosen = next
        player.tryTempo(t.id, t.speedFor(next))
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        val shape = ChamferShape(14.dp)
        Column(
            Modifier
                .padding(16.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(HudColors.PanelBottom)
                .border(2.dp, HudColors.Accent, shape)
                // Taps inside must not reach the dimmed background, which closes the popup.
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (fromList) {
                Text(
                    track?.title.orEmpty(),
                    color = HudColors.Text,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (bpm == null || original == null) {
                Text(
                    stringResource(if (trackId in unknown) R.string.tempo_unknown else R.string.tempo_measuring),
                    color = HudColors.Text,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                )
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    StepButton("−", stringResource(R.string.tempo_slower)) { step(-1) }
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            bpm.toString(),
                            color = HudColors.Text,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false,
                            autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 48.sp),
                        )
                        Text("BPM", color = HudColors.TextDim, fontSize = 13.sp)
                    }
                    StepButton("+", stringResource(R.string.tempo_faster)) { step(1) }
                }
                Text(
                    stringResource(R.string.tempo_original, original.roundToInt()),
                    color = HudColors.TextDim,
                    fontSize = 13.sp,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (fromList) {
                        val listening = listeningTo == trackId
                        HudButton(
                            label = stringResource(if (listening) R.string.player_stop else R.string.listen),
                            onClick = { track?.let { player.togglePreview(it, it.speedFor(bpm)) } },
                            selected = listening,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HudButton(
                        label = stringResource(R.string.tempo_save),
                        onClick = {
                            player.saveTempo(trackId, bpm)
                            saved = true
                            onClose()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, onClick: () -> Unit) {
    val shape = ChamferShape(10.dp)
    Box(
        Modifier
            .size(64.dp)
            .clip(shape)
            .background(HudColors.PanelTop)
            .border(1.dp, HudColors.Line, shape)
            .clickable(onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = HudColors.Accent, fontWeight = FontWeight.Black, fontSize = 32.sp)
    }
}
