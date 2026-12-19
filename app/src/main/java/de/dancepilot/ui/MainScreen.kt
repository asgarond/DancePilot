package de.dancepilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.dancepilot.R
import de.dancepilot.domain.DanceType

/** Top bar: app title on the left; speaker and settings buttons on the right. */
@Composable
fun HudTopBar(onSettings: () -> Unit, speakerConnected: Boolean, onSpeakers: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = HudColors.Text)) { append("DANCE") }
                    withStyle(SpanStyle(color = HudColors.Accent)) { append("PILOT") }
                },
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 26.sp),
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            // Blue while the music goes to an external speaker, grey on the device's own speaker.
            HudIconButton(description = stringResource(R.string.speakers_button), onClick = onSpeakers) {
                SpeakerIcon(tint = if (speakerConnected) HudColors.Connected else HudColors.TextDim)
            }
            Spacer(Modifier.width(8.dp))
            HudIconButton(description = stringResource(R.string.settings), onClick = onSettings) {
                GearIcon(tint = HudColors.Text)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line))
    }
}

/** Main screen with the three playback modes. */
@Composable
fun MainScreen(folderUri: String?, library: LibraryViewModel, player: PlayerViewModel, onOpenSettings: () -> Unit) {
    val sequences: SequenceViewModel = viewModel()
    val playlists: PlaylistViewModel = viewModel()
    var mode by rememberSaveable { mutableIntStateOf(0) }
    // Code of the dance whose titles cover the content area, or null.
    var titlesFor by rememberSaveable { mutableStateOf<String?>(null) }
    val titlesDance = DanceType.fromCode(titlesFor)
    BackHandler(enabled = titlesDance != null) { titlesFor = null }
    var tempoOpen by rememberSaveable { mutableStateOf(false) }
    // Id of the title whose tempo is being set from the title list, or null.
    var tempoFor by rememberSaveable { mutableStateOf<Long?>(null) }
    // Only one tempo window at a time.
    val openPlayerTempo = {
        tempoFor = null
        tempoOpen = true
    }
    val speakers: SpeakerViewModel = viewModel()
    val external by speakers.external.collectAsStateWithLifecycle()
    var speakersOpen by rememberSaveable { mutableStateOf(false) }
    if (speakersOpen) SpeakerDialog(speakers, onDismiss = { speakersOpen = false })
    val titles = listOf(R.string.mode_instant, R.string.mode_sequence, R.string.mode_playlist)
    val endless by player.endless.collectAsStateWithLifecycle()
    val hold = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
        // Landscape on a tablet: the player becomes a column at the right instead of a bar at the bottom.
        val wide = maxWidth > maxHeight && maxWidth >= 720.dp
        val short = !wide && maxHeight < 700.dp
        CompositionLocalProvider(LocalWideLayout provides wide, LocalShortLayout provides short) {
            Column(Modifier.fillMaxSize()) {
                HudTopBar(onSettings = onOpenSettings, speakerConnected = external.isNotEmpty(), onSpeakers = { speakersOpen = true })
                @Composable
                fun ColumnScope.ModesAndContent() {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        titles.forEachIndexed { index, title ->
                            // Holding "Sofort Tanzen" while it is chosen fills it in 3 s and starts the endless
                            // shuffle; while that runs the button stays full and holding empties it to stop.
                            val holdable = index == 0 && mode == 0
                            HudButton(
                                fill = if (index == 0 && endless) 1f - hold.value else if (index == 0) hold.value else 0f,
                                label = stringResource(title),
                                onClick = {
                                    mode = index
                                    titlesFor = null
                                    tempoFor = null
                                },
                                selected = mode == index,
                                maxLines = 2,
                                compact = true,
                                modifier = Modifier.weight(1f).then(
                                    if (holdable) Modifier.holdToTrigger(hold, HOLD_MILLIS) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (endless) player.stopEndless() else player.startEndless()
                                    } else Modifier,
                                ),
                            )
                        }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (folderUri == null) {
                                Text(stringResource(R.string.setup_missing_folder), color = HudColors.Text, fontSize = 16.sp)
                                HudButton(
                                    label = stringResource(R.string.open_settings),
                                    onClick = onOpenSettings,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else if (titlesDance != null) {
                                DanceTitlesScreen(
                                    dance = titlesDance,
                                    library = library,
                                    player = player,
                                    onBack = { titlesFor = null },
                                    playlist = if (mode == 2) playlists else null,
                                    onTempo = {
                                        tempoOpen = false
                                        tempoFor = it.id
                                    },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            } else if (mode == 0) {
                                InstantScreen(
                                    player = player,
                                    library = library,
                                    onShowTitles = { titlesFor = it.code },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            } else if (mode == 1) {
                                SequenceScreen(
                                    sequences = sequences,
                                    player = player,
                                    library = library,
                                    onShowTitles = { titlesFor = it.code },
                                    // The chosen titles show up in the list of the first tab.
                                    onStarted = { mode = 0 },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            } else if (mode == 2) {
                                PlaylistScreen(
                                    playlists = playlists,
                                    player = player,
                                    library = library,
                                    onShowTitles = { titlesFor = it.code },
                                    onStarted = { mode = 0 },
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                        // Lies over the list and the tiles; the player below stays usable.
                        tempoFor?.let { TempoPopup(player, it, fromList = true, onClose = { tempoFor = null }) }
                        if (tempoOpen) TempoPopup(player, onClose = { tempoOpen = false })
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        Column(Modifier.weight(0.62f).fillMaxHeight()) { ModesAndContent() }
                        PlayerBar(player, onTempo = openPlayerTempo, side = true, modifier = Modifier.weight(0.38f))
                    }
                } else {
                    ModesAndContent()
                    PlayerBar(player, onTempo = openPlayerTempo)
                }
            }
        }
    }
}

private const val HOLD_MILLIS = 3_000

/**
 * Runs [onHeld] when the element is held for [millis]; [fill] grows from 0 to 1 meanwhile and falls back on an earlier
 * release. Only watches the touch, so a normal tap still reaches the element.
 */
@Composable
private fun Modifier.holdToTrigger(fill: Animatable<Float, AnimationVector1D>, millis: Int, onHeld: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val action by rememberUpdatedState(onHeld)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val job = scope.launch {
                fill.snapTo(0f)
                fill.animateTo(1f, tween(millis, easing = LinearEasing))
                action()
                fill.snapTo(0f)
            }
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
            if (job.isActive) {
                job.cancel()
                scope.launch { fill.animateTo(0f, tween(200)) }
            }
        }
    }
}
