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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.DanceType

/**
 * "Sequenz": five registers on top, the dances of the selected one on the left, the dance tiles on the right. "Start"
 * draws a random favourite for every dance and plays them.
 */
@Composable
fun SequenceScreen(
    sequences: SequenceViewModel,
    player: PlayerViewModel,
    library: LibraryViewModel,
    onShowTitles: (DanceType) -> Unit,
    onStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by sequences.state.collectAsStateWithLifecycle()
    val counts by library.counts.collectAsStateWithLifecycle()
    var opened by remember(state.register) { mutableStateOf<Int?>(null) }
    // Dances without favourites that kept the last start from happening.
    var missing by remember(state.register, state.shown) { mutableStateOf(emptyList<DanceType>()) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmSave by rememberSaveable { mutableStateOf(false) }
    val sequence = state.shown
    val name = sequence.name.ifEmpty { stringResource(R.string.sequence_default, state.register + 1) }

    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RegisterRow(
            occupied = state.occupied,
            selected = state.register,
            description = { stringResource(R.string.sequence_default, it) },
            onSelect = sequences::select,
            onDelete = sequences::delete,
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
                    if (sequence.isEmpty) {
                        Text(stringResource(R.string.sequence_empty), color = HudColors.TextDim, fontSize = 14.sp)
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            itemsIndexed(sequence.dances) { index, dance ->
                                SequenceRow(
                                    position = index + 1,
                                    dance = dance,
                                    opened = index == opened,
                                    first = index == 0,
                                    last = index == sequence.dances.lastIndex,
                                    onTap = { opened = if (opened == index) null else index },
                                    onUp = {
                                        sequences.move(index, index - 1)
                                        opened = index - 1
                                    },
                                    onDown = {
                                        sequences.move(index, index + 1)
                                        opened = index + 1
                                    },
                                    onRemove = {
                                        sequences.remove(index)
                                        opened = null
                                    },
                                )
                            }
                        }
                    }
                }
                if (missing.isNotEmpty()) {
                    Text(
                        stringResource(R.string.no_favorites_for, missing.joinToString { it.label }),
                        color = HudColors.Warning,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { onShowTitles(missing.first()) },
                    )
                }
                SaveStartButtons(
                    unsaved = state.unsaved,
                    onSave = {
                        when {
                            !state.unsaved -> Unit
                            state.stored.isEmpty -> sequences.save()
                            else -> confirmSave = true
                        }
                    },
                    onStart = {
                        if (!sequence.isEmpty) {
                            player.startSequence(sequence.dances, onMissing = { missing = it }, onStarted = onStarted)
                        }
                    },
                )
            }
            DanceColumns(columnWidth = tileWidth) { dance, tileModifier ->
                val favorites = counts[dance.code]?.favorites ?: 0
                DanceTile(
                    dance = dance,
                    info = "★$favorites",
                    available = favorites > 0,
                    selected = false,
                    onClick = { sequences.add(dance) },
                    onLongClick = { onShowTitles(dance) },
                    modifier = tileModifier,
                )
            }
        }
        }
    }

    if (renaming) {
        RenameDialog(sequence.name, onApply = sequences::rename, onDismiss = { renaming = false })
    }
    if (confirmSave) {
        OverwriteDialog(
            title = stringResource(R.string.sequence_overwrite_title, state.register + 1),
            onConfirm = sequences::save,
            onDismiss = { confirmSave = false },
        )
    }
}

@Composable
private fun SequenceRow(
    position: Int,
    dance: DanceType,
    opened: Boolean,
    first: Boolean,
    last: Boolean,
    onTap: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clickable(role = Role.Button, onClick = onTap)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$position.", color = HudColors.TextDim, fontSize = 14.sp, modifier = Modifier.width(28.dp))
            FitText(
                text = dance.label,
                color = HudColors.Text,
                weight = FontWeight.Bold,
                maxLines = 2,
                maxSp = 15f,
                modifier = Modifier.weight(1f),
            )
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
