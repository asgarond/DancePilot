package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.DanceType

private const val MAX_NAME = 30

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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.occupied.forEachIndexed { index, occupied ->
                RegisterButton(
                    number = index + 1,
                    occupied = occupied,
                    selected = index == state.register,
                    onClick = { sequences.select(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .clickable(onClickLabel = stringResource(R.string.sequence_rename)) { renaming = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FitText(
                        text = name,
                        color = HudColors.Text,
                        weight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    Text("✎", color = HudColors.Accent, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 6.dp))
                }
                if (state.unsaved) {
                    Text(stringResource(R.string.sequence_unsaved), color = HudColors.Warning, fontSize = 12.sp)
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudButton(
                        label = stringResource(R.string.sequence_save),
                        onClick = {
                            when {
                                !state.unsaved -> Unit
                                state.stored.isEmpty -> sequences.save()
                                else -> confirmSave = true
                            }
                        },
                        selected = state.unsaved,
                        marker = false,
                        modifier = Modifier.weight(1.3f),
                    )
                    HudButton(
                        label = stringResource(R.string.sequence_start),
                        onClick = {
                            if (!sequence.isEmpty) {
                                player.startSequence(sequence.dances, onMissing = { missing = it }, onStarted = onStarted)
                            }
                        },
                        marker = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            DanceColumns { dance, tileModifier ->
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

    if (renaming) {
        var text by remember { mutableStateOf(sequence.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.sequence_rename)) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it.take(MAX_NAME) }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    sequences.rename(text)
                    renaming = false
                }) { Text(stringResource(R.string.apply)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmSave) {
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.sequence_overwrite_title, state.register + 1)) },
            text = { Text(stringResource(R.string.sequence_overwrite_text)) },
            confirmButton = {
                TextButton(onClick = {
                    sequences.save()
                    confirmSave = false
                }) { Text(stringResource(R.string.overwrite)) }
            },
            dismissButton = { TextButton(onClick = { confirmSave = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** One of the five registers: its number, and a dot if something is stored in it. */
@Composable
private fun RegisterButton(number: Int, occupied: Boolean, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = ChamferShape(8.dp)
    val description = stringResource(R.string.sequence_default, number)
    Box(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
            .border(if (selected) 2.dp else 1.dp, if (selected) HudColors.Accent else HudColors.Line, shape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (occupied) "$number •" else "$number",
            color = if (occupied) HudColors.Text else HudColors.TextDim,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            maxLines = 1,
            softWrap = false,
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
