package de.dancepilot.ui

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.dancepilot.R
import de.dancepilot.data.TrackEntity
import de.dancepilot.data.TrackReassigner
import de.dancepilot.domain.DanceGroup
import de.dancepilot.domain.DanceType
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Filing titles under another dance, from the settings. */
class ReassignViewModel(app: Application) : AndroidViewModel(app) {
    private val reassigner = TrackReassigner(app)

    sealed interface State {
        data object Idle : State
        data class Working(val title: String) : State
        data class Done(val title: String, val dance: DanceType, val oldKept: Boolean) : State
        data class Failed(val title: String, val reason: String) : State
    }

    val state = MutableStateFlow<State>(State.Idle)

    fun reassign(treeUri: String, track: TrackEntity, dance: DanceType, onMoved: (Long) -> Unit) {
        state.value = State.Working(track.title)
        viewModelScope.launch {
            state.value = try {
                val result = reassigner.reassign(Uri.parse(treeUri), track, dance)
                onMoved(track.id)
                State.Done(track.title, dance, result.oldKept)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                State.Failed(track.title, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun dismiss() {
        state.value = State.Idle
    }
}

/**
 * "Zuordnung ändern": the dance tiles at the right like in the playlist tab. A tile opens all titles of that dance;
 * each title has a ⟳ that asks for the new dance and then rewrites the genre tag and moves the file.
 */
@Composable
fun ReassignScreen(
    treeUri: String,
    reassign: ReassignViewModel,
    library: LibraryViewModel,
    player: PlayerViewModel,
    onBack: () -> Unit,
) {
    val counts by library.counts.collectAsStateWithLifecycle()
    val state by reassign.state.collectAsStateWithLifecycle()
    var danceCode by rememberSaveable { mutableStateOf<String?>(null) }
    // The title whose new dance is being chosen, then the one waiting for the confirmation with [confirming].
    var choosing by remember { mutableStateOf<TrackEntity?>(null) }
    var pending by remember { mutableStateOf<TrackEntity?>(null) }
    var confirming by remember { mutableStateOf<String?>(null) }
    val dance = DanceType.fromCode(danceCode)

    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = stringResource(R.string.reassign_title), onBack = onBack)
        val area = Modifier.fillMaxWidth().weight(1f).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
        if (dance != null) {
            // The titles over the full width, as in the playlist tab, so the names are readable.
            DanceTitlesScreen(
                dance = dance,
                library = library,
                player = player,
                onBack = { danceCode = null },
                onReassign = { choosing = it },
                modifier = area,
            )
        } else {
            Row(area, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.reassign_hint),
                    color = HudColors.TextDim,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                DanceColumns { tileDance, tileModifier ->
                    val total = counts[tileDance.code]?.total ?: 0
                    DanceTile(
                        dance = tileDance,
                        info = total.toString(),
                        available = total > 0,
                        selected = false,
                        onClick = { danceCode = tileDance.code },
                        onLongClick = { danceCode = tileDance.code },
                        modifier = tileModifier,
                    )
                }
            }
        }
    }

    // Step 1: the new dance.
    choosing?.let { track ->
        AlertDialog(
            onDismissRequest = { choosing = null },
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.reassign_choose, track.title)) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DanceGroup.entries.forEach { group ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DanceType.entries.filter { it.group == group }.forEach { target ->
                                HudButton(
                                    label = target.label,
                                    onClick = {
                                        confirming = target.code
                                        choosing = null
                                        pending = track
                                    },
                                    selected = target.code == track.danceCode,
                                    marker = false,
                                    minHeight = 40.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // Step 2: confirm what will happen to the file.
    val target = DanceType.fromCode(confirming)
    val track = pending
    if (target != null && track != null) {
        val from = DanceType.fromCode(track.danceCode)?.label ?: track.genreRaw.orEmpty()
        AlertDialog(
            onDismissRequest = { confirming = null },
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.reassign_confirm_title)) },
            text = { Text(stringResource(R.string.reassign_confirm_text, track.title, from, target.label)) },
            confirmButton = {
                TextButton(
                    enabled = target.code != track.danceCode,
                    onClick = {
                        reassign.reassign(treeUri, track, target) { player.refreshTrack(it) }
                        confirming = null
                        pending = null
                    },
                ) { Text(stringResource(R.string.reassign_do)) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // Step 3: working and the outcome.
    when (val s = state) {
        is ReassignViewModel.State.Working -> AlertDialog(
            onDismissRequest = { },
            containerColor = HudColors.PanelBottom,
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = HudColors.Accent)
                    Text(stringResource(R.string.reassign_working, s.title))
                }
            },
            confirmButton = { },
        )
        is ReassignViewModel.State.Done -> AlertDialog(
            onDismissRequest = reassign::dismiss,
            containerColor = HudColors.PanelBottom,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.reassign_done, s.title, s.dance.label))
                    if (s.oldKept) Text(stringResource(R.string.reassign_old_kept), color = HudColors.Warning)
                }
            },
            confirmButton = { TextButton(onClick = reassign::dismiss) { Text(stringResource(R.string.ok)) } },
        )
        is ReassignViewModel.State.Failed -> AlertDialog(
            onDismissRequest = reassign::dismiss,
            containerColor = HudColors.PanelBottom,
            text = { Text(stringResource(R.string.reassign_failed, s.title, s.reason), color = HudColors.Warning) },
            confirmButton = { TextButton(onClick = reassign::dismiss) { Text(stringResource(R.string.ok)) } },
        )
        ReassignViewModel.State.Idle -> Unit
    }
}

/** Two arcs chasing each other, each with an arrow head: the "change" symbol. Drawn, so no icon library is needed. */
@Composable
fun ReassignIcon(tint: Color, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    Canvas(modifier.size(size)) {
        val stroke = this.size.minDimension * 0.11f
        val radius = this.size.minDimension * 0.34f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val box = Size(radius * 2, radius * 2)
        val topLeft = Offset(center.x - radius, center.y - radius)
        // Upper arc from the left side over the top, lower arc from the right side under the bottom.
        drawArc(tint, startAngle = 160f, sweepAngle = 115f, useCenter = false, topLeft = topLeft, size = box, style = Stroke(stroke))
        drawArc(tint, startAngle = -20f, sweepAngle = 115f, useCenter = false, topLeft = topLeft, size = box, style = Stroke(stroke))
        fun head(angleDeg: Float, clockwise: Boolean) {
            val a = Math.toRadians(angleDeg.toDouble())
            val tip = Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat())
            // Direction of travel along the circle at that point.
            val dir = if (clockwise) Offset(-sin(a).toFloat(), cos(a).toFloat()) else Offset(sin(a).toFloat(), -cos(a).toFloat())
            val normal = Offset(-dir.y, dir.x)
            val len = this.size.minDimension * 0.22f
            val half = this.size.minDimension * 0.15f
            val point = tip + dir * (len * 0.6f)
            val back = tip - dir * (len * 0.4f)
            drawPath(
                Path().apply {
                    moveTo(point.x, point.y)
                    lineTo(back.x + normal.x * half, back.y + normal.y * half)
                    lineTo(back.x - normal.x * half, back.y - normal.y * half)
                    close()
                },
                tint,
            )
        }
        head(275f, clockwise = true)
        head(95f, clockwise = true)
    }
}
