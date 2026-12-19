package de.dancepilot.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.DanceType

/**
 * Adding titles: pick files, tap one to hear it, tap a dance tile on the right to file it. Before anything is written
 * a dialog shows title and artist, which can be corrected there.
 */
@Composable
fun AddTitlesScreen(
    treeUri: String,
    titles: AddTitlesViewModel,
    player: PlayerViewModel,
    onBack: () -> Unit,
) {
    val state by titles.state.collectAsStateWithLifecycle()
    val listeningTo by player.previewId.collectAsStateWithLifecycle()
    // The dance tapped for the selected file, while its dialog is open.
    var chosen by remember { mutableStateOf<DanceType?>(null) }
    // The row that shows its remove button after a long press.
    var removable by remember { mutableStateOf<Long?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { titles.pick(it) }
    DisposableEffect(Unit) { onDispose { player.stopPreview() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.stopPreview() }
    val selected = state.items.firstOrNull { it.id == state.selected && it.storedAs == null && !it.saving }

    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = stringResource(R.string.settings), onBack = onBack)
        Row(
            Modifier.fillMaxSize().navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HudButton(
                    label = stringResource(R.string.add_titles),
                    // "audio/*" leaves out some OGG files, which Android lists as "application/ogg".
                    onClick = { picker.launch(arrayOf("audio/*", "application/ogg")) },
                    maxLines = 2,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val recognised = state.recognised.size
                if (recognised > 0) {
                    HudButton(
                        label = stringResource(R.string.add_all, recognised),
                        onClick = {
                            player.stopPreview()
                            titles.storeRecognised(treeUri)
                        },
                        maxLines = 2,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.loading) Text(stringResource(R.string.add_loading), color = HudColors.TextDim, fontSize = 13.sp)
                if (state.rejected > 0) {
                    Text(pluralStringResource(R.plurals.add_rejected, state.rejected, state.rejected), color = HudColors.Warning, fontSize = 13.sp)
                }
                if (state.items.isEmpty()) {
                    if (!state.loading) Text(stringResource(R.string.add_empty), color = HudColors.TextDim, fontSize = 14.sp)
                } else {
                    Text(stringResource(R.string.add_hint), color = HudColors.TextDim, fontSize = 12.sp)
                    LazyColumn(Modifier.weight(1f)) {
                        items(state.items, key = { it.id }) { item ->
                            AddRow(
                                item = item,
                                selected = item.id == state.selected,
                                listening = item.id == listeningTo,
                                removable = item.id == removable && !item.saving,
                                onTap = {
                                    // A tap on a row with the remove button only closes the button again.
                                    if (removable == item.id) {
                                        removable = null
                                    } else {
                                        removable = null
                                        titles.select(item.id)
                                        player.togglePreview(item.id, item.candidate.file)
                                    }
                                },
                                onLongPress = { removable = if (removable == item.id) null else item.id },
                                onRemove = {
                                    if (listeningTo == item.id) player.stopPreview()
                                    removable = null
                                    titles.remove(item.id)
                                },
                            )
                        }
                    }
                }
            }
            DanceColumns { dance, tileModifier ->
                DanceTile(
                    dance = dance,
                    info = if (selected?.candidate?.suggestion == dance) "?" else "",
                    available = selected != null,
                    selected = selected?.candidate?.suggestion == dance,
                    onClick = { if (selected != null) chosen = dance },
                    onLongClick = { if (selected != null) chosen = dance },
                    modifier = tileModifier,
                )
            }
        }
    }

    val dance = chosen
    if (dance != null && selected != null) {
        SaveDialog(
            dance = dance,
            item = selected,
            onSave = { title, artist ->
                player.stopPreview()
                titles.store(treeUri, selected.id, dance, title, artist)
                chosen = null
            },
            onDismiss = { chosen = null },
        )
    }
}

@Composable
private fun AddRow(
    item: AddItem,
    selected: Boolean,
    listening: Boolean,
    removable: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.background(if (selected) HudColors.Accent.copy(alpha = 0.18f) else Color.Transparent)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .combinedClickable(role = Role.Button, onClick = onTap, onLongClick = onLongPress)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (listening) "■" else PLAY_GLYPH,
                color = if (listening) HudColors.Accent else HudColors.TextDim,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(28.dp),
            )
            Column(Modifier.weight(1f).padding(end = 4.dp)) {
                Text(
                    item.candidate.title,
                    color = HudColors.Text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.candidate.artist.ifEmpty { stringResource(R.string.add_no_artist) },
                    color = HudColors.TextDim,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    item.storedAs != null -> Text(
                        "✓ " + item.storedAs.label,
                        color = HudColors.Accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    )
                    item.saving -> Text(stringResource(R.string.add_saving), color = HudColors.TextDim, fontSize = 12.sp)
                    item.failed -> Text(stringResource(R.string.add_failed), color = HudColors.Warning, fontSize = 12.sp)
                }
            }
            if (removable) QueueAction("✕", stringResource(R.string.add_remove), onRemove, Modifier.width(44.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line.copy(alpha = 0.35f)))
    }
}

/** Last check before the file is written: title and artist can be corrected. */
@Composable
private fun SaveDialog(dance: DanceType, item: AddItem, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var title by remember(item.id) { mutableStateOf(item.candidate.title) }
    var artist by remember(item.id) { mutableStateOf(item.candidate.artist) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HudColors.PanelBottom,
        title = { Text(stringResource(R.string.add_save_as, dance.label)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.add_title_label)) },
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(stringResource(R.string.add_artist_label)) },
                )
                // The two name parts may be the other way round in a downloaded file.
                TextButton(onClick = { title = artist.also { artist = title } }) {
                    Text(stringResource(R.string.add_swap))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, artist) }, enabled = title.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
