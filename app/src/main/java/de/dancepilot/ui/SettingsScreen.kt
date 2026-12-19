package de.dancepilot.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.dancepilot.BuildConfig
import de.dancepilot.R
import de.dancepilot.data.MusicFolder

/** Settings: the screen switch and the music folder (specification 3.1). */
@Composable
fun SettingsScreen(
    folderUri: String?,
    scanState: ScanState,
    keepScreenOn: Boolean,
    onKeepScreenOn: (Boolean) -> Unit,
    announce: Boolean,
    onAnnounce: (Boolean) -> Unit,
    onFolderPicked: (String) -> Unit,
    onRescan: () -> Unit,
    onAddTitles: () -> Unit,
    onReassign: () -> Unit,
    onTransfer: () -> Unit,
    onExport: (Uri) -> Unit,
    onImport: (Uri) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    var folderOpen by rememberSaveable { mutableStateOf(false) }
    val errorTemplate = stringResource(R.string.folder_permission_failed)
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri?.let(onExport)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImport)
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val uri = data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            val granted = data.flags and
                (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val ok = runCatching { context.contentResolver.takePersistableUriPermission(uri, granted) }.isSuccess
            if (ok) {
                error = null
                onFolderPicked(uri.toString())
            } else {
                error = errorTemplate
            }
        }
    }

    // Check the folder once when the screen opens, so the count is always current.
    LaunchedEffect(folderUri) { if (folderUri != null && scanState is ScanState.Idle) onRescan() }

    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = stringResource(R.string.settings), onBack = onBack)

        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SwitchRow(stringResource(R.string.keep_screen_on), keepScreenOn, onKeepScreenOn)
            SwitchRow(stringResource(R.string.announce), announce, onAnnounce)

            Text(stringResource(R.string.music_folder_label).uppercase(), color = HudColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)

            // Folded to the folder path; a tap shows access and scan details.
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)), ChamferShape(10.dp))
                    .border(1.dp, HudColors.Line, ChamferShape(10.dp))
                    .then(
                        if (folderUri != null) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(if (folderOpen) R.string.collapse else R.string.expand),
                            ) { folderOpen = !folderOpen }
                        } else {
                            Modifier
                        },
                    )
                    .animateContentSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (folderUri == null) {
                    Text(stringResource(R.string.setup_missing_folder), color = HudColors.Text, fontSize = 16.sp)
                } else {
                    val info = remember(folderUri) { MusicFolder.describe(context, folderUri) }
                    val accessOk = info.canRead && info.canWrite
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            info.displayPath,
                            // A folder problem stays visible while folded.
                            color = if (accessOk) HudColors.Text else HudColors.Warning,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                        )
                        Chevron(open = folderOpen, tint = HudColors.TextDim)
                    }
                    if (folderOpen) {
                        val statusRes = when {
                            accessOk -> R.string.folder_access_full
                            info.canRead -> R.string.folder_access_read_only
                            else -> R.string.folder_access_lost
                        }
                        Text(
                            stringResource(statusRes),
                            color = if (accessOk) HudColors.TextDim else HudColors.Warning,
                            fontSize = 13.sp,
                        )
                        ScanSummary(scanState)
                    }
                }
            }

            error?.let { Text(it, color = HudColors.Warning, fontSize = 13.sp) }

            HudButton(
                label = stringResource(R.string.choose_music_folder),
                onClick = {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
                    )
                    launcher.launch(intent)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (folderUri != null) {
                HudButton(
                    label = stringResource(R.string.rescan_folder),
                    onClick = onRescan,
                    modifier = Modifier.fillMaxWidth(),
                )
                HudButton(
                    label = stringResource(R.string.add_titles),
                    onClick = onAddTitles,
                    modifier = Modifier.fillMaxWidth(),
                )
                HudButton(
                    label = stringResource(R.string.reassign_button),
                    onClick = onReassign,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(stringResource(R.string.folder_hint), color = HudColors.TextDim, fontSize = 13.sp)

            Text(
                stringResource(R.string.transfer_section).uppercase(),
                color = HudColors.Accent,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
            HudButton(
                label = stringResource(R.string.transfer_bluetooth),
                onClick = onTransfer,
                modifier = Modifier.fillMaxWidth(),
            )
            HudButton(
                label = stringResource(R.string.transfer_export),
                onClick = { exportLauncher.launch("DancePilot-Einstellungen.txt") },
                modifier = Modifier.fillMaxWidth(),
            )
            HudButton(
                label = stringResource(R.string.transfer_import),
                onClick = { importLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.transfer_hint), color = HudColors.TextDim, fontSize = 13.sp)

            Text(
                stringResource(R.string.about_section).uppercase(),
                color = HudColors.Accent,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), color = HudColors.Text, fontSize = 14.sp)
            Text(stringResource(R.string.about_developer), color = HudColors.Text, fontSize = 14.sp)
        }
    }
}

/** Top bar of the settings pages: back button and title. */
@Composable
fun SettingsHeader(title: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudIconButton(description = stringResource(R.string.back), onClick = onBack) {
                BackIcon(tint = HudColors.Text)
            }
            Text(
                text = title.uppercase(),
                color = HudColors.Text,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 24.sp),
                modifier = Modifier.weight(1f).padding(start = 16.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line))
    }
}

/** The result of the last folder check, one line per fact. */
@Composable
private fun ScanSummary(state: ScanState) {
    when (state) {
        ScanState.Idle -> Unit
        is ScanState.Running ->
            if (state.reading) {
                Line(stringResource(R.string.scan_reading_tags, state.done, state.total), warn = false)
            } else {
                Line(stringResource(R.string.scan_running, pluralStringResource(R.plurals.music_files, state.done, state.done), pluralStringResource(R.plurals.in_folders, state.folders, state.folders)), warn = false)
            }
        ScanState.Failed -> Line(stringResource(R.string.scan_failed), warn = true)
        is ScanState.Done -> {
            val r = state.result
            if (r.mp3Count == 0) {
                Line(stringResource(R.string.scan_none, pluralStringResource(R.plurals.in_folders, r.folderCount, r.folderCount)), warn = true)
            } else {
                Line(stringResource(R.string.scan_done, pluralStringResource(R.plurals.music_files, r.mp3Count, r.mp3Count), pluralStringResource(R.plurals.in_folders, r.folderCount, r.folderCount)), warn = false)
                Line(pluralStringResource(R.plurals.scan_by_tag, r.byTag, r.byTag), warn = false)
                if (r.byFileName > 0) Line(pluralStringResource(R.plurals.scan_by_file_name, r.byFileName, r.byFileName), warn = false)
                if (r.byFolder > 0) Line(pluralStringResource(R.plurals.scan_by_folder, r.byFolder, r.byFolder), warn = false)
                if (r.withoutDance > 0) Line(pluralStringResource(R.plurals.scan_without_dance, r.withoutDance, r.withoutDance), warn = true)
                if (r.tagErrors > 0) Line(pluralStringResource(R.plurals.scan_tag_errors, r.tagErrors, r.tagErrors), warn = true)
            }
            if (r.otherAudioCount > 0) Line(pluralStringResource(R.plurals.scan_other_audio, r.otherAudioCount, r.otherAudioCount), warn = false)
        }
    }
}

/** Small arrow: down while folded, up while open. */
@Composable
private fun Chevron(open: Boolean, tint: Color) {
    Canvas(Modifier.size(16.dp, 10.dp)) {
        val top = if (open) size.height else 0f
        val tip = if (open) 0f else size.height
        val path = Path().apply {
            moveTo(0f, top)
            lineTo(size.width / 2f, tip)
            lineTo(size.width, top)
        }
        drawPath(path, tint, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun Line(text: String, warn: Boolean) {
    Text(text, color = if (warn) HudColors.Warning else HudColors.Text, fontSize = 14.sp)
}

/** One on/off setting: label at the left, switch at the right, the whole row reacts to a tap. */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)), ChamferShape(10.dp))
            .border(1.dp, HudColors.Line, ChamferShape(10.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = HudColors.Text,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}
