package de.dancepilot.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.domain.ImportMode
import de.dancepilot.media.SettingsLink
import de.dancepilot.media.SettingsSender

/** Sending the settings to another device by Bluetooth: devices with DancePilot open nearby, tap one to send. */
@Composable
fun TransferScreen(transfer: TransferViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val sender = transfer.sender
    val found by sender.found.collectAsStateWithLifecycle()
    val scanning by sender.scanning.collectAsStateWithLifecycle()
    val state by sender.state.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(SettingsLink.hasPermissions(context)) }
    var bluetoothOn by remember { mutableStateOf(sender.bluetoothOn) }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = SettingsLink.hasPermissions(context)
    }
    val askEnable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        bluetoothOn = sender.bluetoothOn
    }
    LifecycleResumeEffect(Unit) {
        granted = SettingsLink.hasPermissions(context)
        bluetoothOn = sender.bluetoothOn
        onPauseOrDispose { }
    }
    DisposableEffect(granted, bluetoothOn) {
        if (granted && bluetoothOn) sender.scan()
        onDispose {
            sender.stopScan()
            sender.resetState()
        }
    }

    Column(Modifier.fillMaxSize()) {
        SettingsHeader(title = stringResource(R.string.transfer_title), onBack = onBack)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.transfer_intro), color = HudColors.TextDim, fontSize = 14.sp)
            when {
                !granted -> {
                    Text(stringResource(R.string.transfer_permission), color = HudColors.Text, fontSize = 15.sp)
                    HudButton(
                        label = stringResource(R.string.speakers_allow),
                        onClick = { askPermission.launch(SettingsLink.PERMISSIONS) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                !bluetoothOn -> {
                    Text(stringResource(R.string.speakers_bluetooth_off), color = HudColors.Text, fontSize = 15.sp)
                    HudButton(
                        label = stringResource(R.string.speakers_bluetooth_on),
                        onClick = { askEnable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    Text(
                        stringResource(R.string.transfer_devices).uppercase(),
                        color = HudColors.Accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                    val busy = state is SettingsSender.State.Sending
                    found.forEach { device ->
                        HudButton(
                            label = device.name,
                            onClick = { if (!busy) transfer.send(device) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (found.isEmpty()) {
                        Text(
                            stringResource(if (scanning) R.string.transfer_searching else R.string.transfer_none),
                            color = HudColors.TextDim,
                            fontSize = 14.sp,
                        )
                    }
                    when (val s = state) {
                        is SettingsSender.State.Sending ->
                            Text(stringResource(R.string.transfer_sending, s.name, s.percent), color = HudColors.Text, fontSize = 15.sp)
                        is SettingsSender.State.Sent ->
                            Text(stringResource(R.string.transfer_sent, s.name), color = HudColors.Connected, fontSize = 15.sp)
                        is SettingsSender.State.Failed ->
                            Text(stringResource(R.string.transfer_failed, s.name), color = HudColors.Warning, fontSize = 15.sp)
                        SettingsSender.State.Idle -> Unit
                    }
                    HudButton(
                        label = stringResource(if (scanning) R.string.speakers_searching_short else R.string.speakers_search),
                        onClick = { sender.scan() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * The questions and notes of the transfer, shown over any screen: settings arrived (decline, take all, take only what
 * is not set here yet), what an import changed, and short notes.
 */
@Composable
fun TransferDialogs(transfer: TransferViewModel) {
    val pending by transfer.pending.collectAsStateWithLifecycle()
    val result by transfer.result.collectAsStateWithLifecycle()
    val note by transfer.note.collectAsStateWithLifecycle()

    pending?.let { p ->
        AlertDialog(
            onDismissRequest = { },
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.import_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.import_text, p.source, p.bundle.tracks.size))
                    HudButton(
                        label = stringResource(R.string.import_all),
                        onClick = { transfer.answer(ImportMode.ALL) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HudButton(
                        label = stringResource(R.string.import_unadjusted),
                        onClick = { transfer.answer(ImportMode.ONLY_UNADJUSTED) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HudButton(
                        label = stringResource(R.string.import_decline),
                        onClick = { transfer.answer(null) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = { },
        )
    }

    result?.let { plan ->
        AlertDialog(
            onDismissRequest = { transfer.result.value = null },
            containerColor = HudColors.PanelBottom,
            title = { Text(stringResource(R.string.import_done_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(
                            R.string.import_done_text,
                            plan.tempos.size,
                            plan.favorites.size,
                            plan.sequences.size,
                            plan.playlists.size,
                        ),
                    )
                    if (plan.notFound > 0) {
                        Text(stringResource(R.string.import_not_found, plan.notFound), color = HudColors.Warning)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { transfer.result.value = null }) { Text(stringResource(R.string.ok)) } },
        )
    }

    note?.let { res ->
        AlertDialog(
            onDismissRequest = { transfer.note.value = null },
            containerColor = HudColors.PanelBottom,
            text = { Text(stringResource(res)) },
            confirmButton = { TextButton(onClick = { transfer.note.value = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}
