package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import de.dancepilot.data.TrackEntity
import de.dancepilot.domain.DanceType

/**
 * "Playlist": five registers on top, the titles of the selected one on the left, the dance tiles on the right. A tile
 * opens the titles of that dance, where they are added. "Start" plays exactly these titles in this order.
 */
@Composable
fun PlaylistScreen(
    playlists: PlaylistViewModel,
    player: PlayerViewModel,
    library: LibraryViewModel,
    onShowTitles: (DanceType) -> Unit,
    onStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by playlists.state.collectAsStateWithLifecycle()
    val tracks by playlists.tracks.collectAsStateWithLifecycle()
    val counts by library.counts.collectAsStateWithLifecycle()
    var opened by remember(state.register) { mutableStateOf<Int?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmSave by rememberSaveable { mutableStateOf(false) }
    val playlist = state.shown
    val name = playlist.name.ifEmpty { stringResource(R.string.playlist_default, state.register + 1) }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RegisterRow(
            occupied = state.occupied,
            selected = state.register,
            description = { stringResource(R.string.playlist_default, it) },
            onSelect = playlists::select,
            onDelete = playlists::delete,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        val tileWidth = registerWidth(maxWidth)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(RegisterGap)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RegisterName(name, onRename = { renaming = true })
                // On short phones the orange frame of "Speichern" says it alone; the line would cost a list entry.
                if (state.unsaved && !LocalShortLayout.current) {
                    Text(stringResource(R.string.unsaved), color = HudColors.Warning, fontSize = 12.sp)
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (playlist.isEmpty) {
                        Text(stringResource(R.string.playlist_empty), color = HudColors.TextDim, fontSize = 14.sp)
                    } else {
                        val listState = rememberLazyListState()
                        val reorder = rememberReorderState(listState, playlist.trackIds)
                        LazyColumn(
                            Modifier.fillMaxSize().reorderable(
                                reorder,
                                onStart = { opened = null },
                                onRemove = playlists::remove,
                                onMove = playlists::move,
                            ),
                            state = listState,
                        ) {
                            itemsIndexed(reorder.order) { _, (index, id) ->
                                PlaylistRow(
                                    modifier = Modifier.reorderItem(reorder, index),
                                    track = tracks[id],
                                    opened = index == opened,
                                    first = index == 0,
                                    last = index == playlist.trackIds.lastIndex,
                                    onTap = { opened = if (opened == index) null else index },
                                    onUp = {
                                        playlists.move(index, index - 1)
                                        opened = index - 1
                                    },
                                    onDown = {
                                        playlists.move(index, index + 1)
                                        opened = index + 1
                                    },
                                    onRemove = {
                                        playlists.remove(index)
                                        opened = null
                                    },
                                )
                            }
                        }
                    }
                }
                SaveStartButtons(
                    unsaved = state.unsaved,
                    onSave = {
                        when {
                            !state.unsaved -> Unit
                            state.stored.isEmpty -> playlists.save()
                            else -> confirmSave = true
                        }
                    },
                    onStart = { if (!playlist.isEmpty) player.startPlaylist(playlist.trackIds, onStarted) },
                )
            }
            DanceColumns(columnWidth = tileWidth) { dance, tileModifier ->
                val total = counts[dance.code]?.total ?: 0
                DanceTile(
                    dance = dance,
                    info = "$total",
                    available = total > 0,
                    selected = false,
                    onClick = { onShowTitles(dance) },
                    onLongClick = { onShowTitles(dance) },
                    modifier = tileModifier,
                )
            }
        }
        }
    }

    if (renaming) {
        RenameDialog(playlist.name, onApply = playlists::rename, onDismiss = { renaming = false })
    }
    if (confirmSave) {
        OverwriteDialog(
            title = stringResource(R.string.playlist_overwrite_title, state.register + 1),
            onConfirm = playlists::save,
            onDismiss = { confirmSave = false },
        )
    }
}

@Composable
private fun PlaylistRow(
    track: TrackEntity?,
    opened: Boolean,
    first: Boolean,
    last: Boolean,
    onTap: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onTap)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FitText(
                    text = DanceType.fromCode(track?.danceCode)?.label.orEmpty(),
                    color = HudColors.Text,
                    weight = FontWeight.Bold,
                    maxLines = 1,
                    maxSp = 15f,
                    oneLineMinSp = 9f,
                    modifier = Modifier.weight(1f),
                )
                track?.bpmSaved?.let {
                    Text(
                        stringResource(R.string.bpm_value, it),
                        color = HudColors.Accent,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            Text(
                listOfNotNull(track?.title, track?.artist).joinToString(" - "),
                color = HudColors.TextDim,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track?.available == false) {
                Text(stringResource(R.string.file_missing), color = HudColors.Warning, fontSize = 12.sp)
            }
        }
        if (opened) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!first) QueueAction("▲", stringResource(R.string.instant_up), onUp, Modifier.weight(1f))
                if (!last) QueueAction("▼", stringResource(R.string.instant_down), onDown, Modifier.weight(1f))
                QueueAction("✕", stringResource(R.string.instant_remove), onRemove, Modifier.weight(1f))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line.copy(alpha = 0.35f)))
    }
}
