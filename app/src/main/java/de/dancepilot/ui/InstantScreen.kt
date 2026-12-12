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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.DanceType
import de.dancepilot.domain.formatTime

/**
 * "Sofort Tanzen": the order of dances on the left, the dance tiles on the right. Tapping a tile appends a random
 * favourite of that dance; a long press, or a tap on a dance without favourites, opens all its titles. Tapping an
 * entry of the list opens its actions.
 */
@Composable
fun InstantScreen(
    player: PlayerViewModel,
    library: LibraryViewModel,
    onShowTitles: (DanceType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by player.state.collectAsStateWithLifecycle()
    val counts by library.counts.collectAsStateWithLifecycle()
    val savedTempos by player.savedTempos.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<Int?>(null) }

    Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (state.queue.isEmpty()) {
                    Text(stringResource(R.string.instant_empty), color = HudColors.TextDim, fontSize = 14.sp)
                } else {
                    val listState = rememberLazyListState()
                    val reorder = rememberReorderState(listState, state.queue)
                    LazyColumn(
                        Modifier.fillMaxSize().reorderable(
                            reorder,
                            onStart = { opened = null },
                            onRemove = player::remove,
                            onMove = player::move,
                        ),
                        state = listState,
                    ) {
                        itemsIndexed(reorder.order) { _, (index, entry) ->
                            QueueRow(
                                entry = entry,
                                bpm = savedTempos[entry.trackId],
                                current = index == state.index,
                                opened = index == opened,
                                first = index == 0,
                                last = index == state.queue.lastIndex,
                                onTap = { opened = if (opened == index) null else index },
                                onPlay = {
                                    player.playAt(index)
                                    opened = null
                                },
                                onUp = {
                                    player.move(index, index - 1)
                                    opened = index - 1
                                },
                                onDown = {
                                    player.move(index, index + 1)
                                    opened = index + 1
                                },
                                onRemove = {
                                    player.remove(index)
                                    opened = null
                                },
                                modifier = Modifier.reorderItem(reorder, index),
                            )
                        }
                        item {
                            HudButton(
                                label = stringResource(R.string.instant_clear),
                                onClick = {
                                    player.clear()
                                    opened = null
                                },
                                compact = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        DanceColumns { dance, tileModifier ->
            val favorites = counts[dance.code]?.favorites ?: 0
            DanceTile(
                dance = dance,
                info = "★$favorites",
                available = favorites > 0,
                selected = false,
                onClick = { if (favorites > 0) player.addDance(dance) else onShowTitles(dance) },
                onLongClick = { onShowTitles(dance) },
                modifier = tileModifier,
            )
        }
    }
}

@Composable
private fun QueueRow(
    entry: QueueEntry,
    bpm: Int?,
    current: Boolean,
    opened: Boolean,
    first: Boolean,
    last: Boolean,
    onTap: () -> Unit,
    onPlay: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.background(if (current) HudColors.Accent.copy(alpha = 0.18f) else HudColors.Background.copy(alpha = 0f))) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onTap)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.dance?.label.orEmpty(),
                    color = if (current) HudColors.Accent else HudColors.Text,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 16.sp),
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                )
                Text(
                    entry.durationMs?.let(::formatTime).orEmpty(),
                    color = HudColors.TextDim,
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOf(entry.title, entry.artist).filter { it.isNotEmpty() }.joinToString(" - "),
                    color = HudColors.TextDim,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (bpm != null) {
                    Text(
                        stringResource(R.string.bpm_value, bpm),
                        color = HudColors.Accent,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
        if (opened) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QueueAction(PLAY_GLYPH, stringResource(R.string.player_play), onPlay, Modifier.weight(1f))
                if (!first) QueueAction("▲", stringResource(R.string.instant_up), onUp, Modifier.weight(1f))
                if (!last) QueueAction("▼", stringResource(R.string.instant_down), onDown, Modifier.weight(1f))
                QueueAction("✕", stringResource(R.string.instant_remove), onRemove, Modifier.weight(1f))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line.copy(alpha = 0.35f)))
    }
}

@Composable
internal fun QueueAction(symbol: String, description: String, onClick: () -> Unit, modifier: Modifier) {
    HudIconButton(description = description, onClick = onClick, modifier = modifier) {
        Text(symbol, color = HudColors.Text, fontSize = 18.sp)
    }
}
