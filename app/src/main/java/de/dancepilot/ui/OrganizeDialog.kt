package de.dancepilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.TrackName

/** Asks before the chosen music folder is tidied, because the files themselves are changed; then progress and result. */
@Composable
fun OrganizeDialog(settings: SettingsViewModel, onMoved: (Long) -> Unit) {
    val state by settings.organizeState.collectAsStateWithLifecycle()
    when (val s = state) {
        OrganizeState.Idle -> Unit
        is OrganizeState.Ask -> AlertDialog(
            onDismissRequest = settings::closeOrganizing,
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.organize_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val files = s.plan.files.size
                    val folders = s.plan.newFolders
                    if (folders.isNotEmpty()) {
                        Text(pluralStringResource(R.plurals.organize_folders, folders.size, folders.size, folders.joinToString { TrackName.defaultWord(it) }))
                    }
                    if (files > 0) {
                        Text(pluralStringResource(R.plurals.organize_files, files, files))
                        Text(stringResource(R.string.organize_note), color = HudColors.TextDim)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { settings.organize(onMoved) }) { Text(stringResource(R.string.organize_do)) } },
            dismissButton = { TextButton(onClick = settings::closeOrganizing) { Text(stringResource(R.string.organize_not_now)) } },
        )
        is OrganizeState.Running -> AlertDialog(
            onDismissRequest = { },
            containerColor = HudColors.PanelBottom,
            text = { Text(stringResource(R.string.organize_running, s.done, s.total)) },
            confirmButton = { },
        )
        is OrganizeState.Done -> Result(settings) {
            Text(pluralStringResource(R.plurals.organize_done, s.result.moved, s.result.moved))
            if (s.result.failed > 0) {
                Text(pluralStringResource(R.plurals.organize_failed_files, s.result.failed, s.result.failed), color = HudColors.Warning)
            }
        }
        OrganizeState.Failed -> Result(settings) { Text(stringResource(R.string.organize_failed), color = HudColors.Warning) }
    }
}

@Composable
private fun Result(settings: SettingsViewModel, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = settings::closeOrganizing,
        containerColor = HudColors.PanelBottom,
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } },
        confirmButton = { TextButton(onClick = settings::closeOrganizing) { Text(stringResource(R.string.ok)) } },
    )
}
