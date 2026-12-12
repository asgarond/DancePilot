package de.dancepilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import de.dancepilot.R

// Parts shared by the sequence and the playlist registers.

private const val MAX_NAME = 30

/** Space between the register buttons. */
val RegisterGap = 6.dp

/** Width of one of the five register buttons in a row [total] wide. */
fun registerWidth(total: Dp): Dp = (total - RegisterGap * 4) / 5

/**
 * The row of five registers: the number, and a dot if something is stored in it. A long press on a stored one shows an
 * "✕" below it for deleting; tapping the register again closes it.
 */
@Composable
fun RegisterRow(
    occupied: List<Boolean>,
    selected: Int,
    description: @Composable (number: Int) -> String,
    onSelect: (Int) -> Unit,
    onDelete: (Int) -> Unit,
) {
    // The register whose "✕" is showing, and the one whose deletion is being confirmed.
    var offered by remember { mutableStateOf<Int?>(null) }
    var confirming by rememberSaveable { mutableStateOf<Int?>(null) }
    val gap = with(LocalDensity.current) { RegisterGap.roundToPx() }
    BackHandler(enabled = offered != null) { offered = null }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RegisterGap)) {
        occupied.forEachIndexed { index, used ->
            val shape = ChamferShape(8.dp)
            val label = description(index + 1)
            var size by remember { mutableStateOf(IntSize.Zero) }
            Box(Modifier.weight(1f).onSizeChanged { size = it }) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(shape)
                        .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
                        .border(
                            if (index == selected) 2.dp else 1.dp,
                            if (index == selected) HudColors.Accent else HudColors.Line,
                            shape,
                        )
                        .combinedClickable(
                            role = Role.Button,
                            onClickLabel = label,
                            onLongClickLabel = stringResource(R.string.delete),
                            onLongClick = {
                                onSelect(index)
                                offered = if (used) index else null
                            },
                            onClick = {
                                if (offered != index) onSelect(index)
                                offered = null
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (used) "${index + 1} •" else "${index + 1}",
                        color = if (used) HudColors.Text else HudColors.TextDim,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (offered == index) {
                    Popup(offset = IntOffset(0, size.height + gap)) {
                        val width = with(LocalDensity.current) { size.width.toDp() }
                        HudIconButton(
                            description = stringResource(R.string.delete),
                            onClick = {
                                offered = null
                                confirming = index
                            },
                            modifier = Modifier.width(width).height(48.dp),
                        ) {
                            Text("✕", color = HudColors.Accent, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        }
                    }
                }
            }
        }
    }

    confirming?.let { index ->
        AlertDialog(
            onDismissRequest = { confirming = null },
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.delete_title, description(index + 1))) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(index)
                    confirming = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Name of the shown register with a pencil; tapping it renames. */
@Composable
fun RegisterName(name: String, onRename: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clickable(onClickLabel = stringResource(R.string.rename), onClick = onRename),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FitText(text = name, color = HudColors.Text, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
        Text(
            "✎",
            color = HudColors.Accent,
            fontSize = 18.sp,
            modifier = Modifier.padding(horizontal = 6.dp).scale(scaleX = -1f, scaleY = 1f),
        )
    }
}

@Composable
fun RenameDialog(current: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HudColors.PanelBottom,
        title = { Text(stringResource(R.string.rename)) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it.take(MAX_NAME) }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = {
                onApply(text)
                onDismiss()
            }) { Text(stringResource(R.string.apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asked before a stored register is replaced (specification 6). */
@Composable
fun OverwriteDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HudColors.PanelBottom,
        title = { Text(title) },
        text = { Text(stringResource(R.string.overwrite_text)) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text(stringResource(R.string.overwrite)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "Speichern" and "Start" under a register. Saving is highlighted while there are unsaved changes. */
@Composable
fun SaveStartButtons(unsaved: Boolean, onSave: () -> Unit, onStart: () -> Unit) {
    // Lower on short phones, so the list above keeps more lines.
    val height = if (LocalShortLayout.current) 42.dp else 52.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        HudButton(
            label = stringResource(R.string.save),
            onClick = onSave,
            selected = unsaved,
            marker = false,
            minHeight = height,
            modifier = Modifier.weight(1.3f),
        )
        HudButton(
            label = stringResource(R.string.start),
            onClick = onStart,
            marker = false,
            minHeight = height,
            modifier = Modifier.weight(1f),
        )
    }
}
