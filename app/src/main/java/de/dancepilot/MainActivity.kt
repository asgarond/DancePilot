package de.dancepilot

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.dancepilot.ui.AddTitlesScreen
import de.dancepilot.ui.AddTitlesViewModel
import de.dancepilot.ui.DancePilotTheme
import de.dancepilot.ui.HudBackground
import de.dancepilot.ui.LibraryViewModel
import de.dancepilot.ui.MainScreen
import de.dancepilot.ui.OrganizeDialog
import de.dancepilot.ui.PlayerViewModel
import de.dancepilot.ui.ReassignScreen
import de.dancepilot.ui.ReassignViewModel
import de.dancepilot.ui.SettingsScreen
import de.dancepilot.ui.SettingsViewModel
import de.dancepilot.ui.TransferDialogs
import de.dancepilot.ui.TransferScreen
import de.dancepilot.ui.TransferViewModel
import de.dancepilot.media.SettingsLink
import de.dancepilot.media.SettingsReceiver
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Single activity. Two screens for now: the main screen with the three modes, and the settings. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            DancePilotTheme {
                val settings: SettingsViewModel = viewModel()
                val library: LibraryViewModel = viewModel()
                val player: PlayerViewModel = viewModel()
                val folderUri by settings.folderUri.collectAsStateWithLifecycle()
                val scanState by settings.scanState.collectAsStateWithLifecycle()
                var showSettings by rememberSaveable { mutableStateOf(false) }
                var addingTitles by rememberSaveable { mutableStateOf(false) }
                var transferring by rememberSaveable { mutableStateOf(false) }
                var reassigning by rememberSaveable { mutableStateOf(false) }
                val reassign: ReassignViewModel = viewModel()
                val newTitles: AddTitlesViewModel = viewModel()
                val transfer: TransferViewModel = viewModel()
                BackHandler(enabled = showSettings) {
                    when {
                        transferring -> transferring = false
                        reassigning -> reassigning = false
                        addingTitles -> addingTitles = false
                        else -> showSettings = false
                    }
                }
                ReceiveSettings()

                val keepScreenOn by settings.keepScreenOn.collectAsStateWithLifecycle()
                val announce by settings.announce.collectAsStateWithLifecycle()
                // Only "is something playing", so the position updates do not redraw the whole app.
                val playing by remember(player) {
                    combine(player.state, player.previewId) { state, preview -> state.isPlaying || preview != null }
                        .distinctUntilChanged()
                }.collectAsStateWithLifecycle(false)
                val view = LocalView.current
                DisposableEffect(keepScreenOn && playing) {
                    view.keepScreenOn = keepScreenOn && playing
                    onDispose { view.keepScreenOn = false }
                }

                HudBackground {
                    val folder = folderUri
                    if (showSettings && reassigning && folder != null) {
                        ReassignScreen(
                            treeUri = folder,
                            reassign = reassign,
                            library = library,
                            player = player,
                            onBack = { reassigning = false },
                        )
                    } else if (showSettings && transferring) {
                        TransferScreen(transfer = transfer, onBack = { transferring = false })
                    } else if (showSettings && addingTitles && folder != null) {
                        AddTitlesScreen(
                            treeUri = folder,
                            titles = newTitles,
                            player = player,
                            onBack = { addingTitles = false },
                        )
                    } else if (showSettings) {
                        SettingsScreen(
                            folderUri = folderUri,
                            scanState = scanState,
                            keepScreenOn = keepScreenOn,
                            onKeepScreenOn = settings::setKeepScreenOn,
                            announce = announce,
                            onAnnounce = settings::setAnnounce,
                            onFolderPicked = settings::setFolder,
                            onRescan = { folderUri?.let(settings::scan) },
                            onAddTitles = { addingTitles = true },
                            onReassign = { reassigning = true },
                            onTransfer = { transferring = true },
                            onExport = transfer::exportTo,
                            onImport = { transfer.importFrom(it) },
                            onBack = { showSettings = false },
                        )
                    } else {
                        MainScreen(
                            folderUri = folderUri,
                            library = library,
                            player = player,
                            onOpenSettings = { showSettings = true },
                        )
                    }
                    TransferDialogs(transfer)
                    OrganizeDialog(settings, onMoved = player::refreshTrack)
                }
            }
        }
    }
}

/**
 * While the app is open, it can receive settings from another device. Bluetooth access is asked for once per start
 * when it is missing; the receiver runs whenever access is there and Bluetooth is on.
 */
@Composable
private fun ReceiveSettings() {
    val context = LocalContext.current
    val receiver = remember { SettingsReceiver(context.applicationContext) }
    var granted by remember { mutableStateOf(SettingsLink.hasPermissions(context)) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = SettingsLink.hasPermissions(context)
    }
    LaunchedEffect(Unit) {
        if (!granted && !asked) {
            asked = true
            ask.launch(SettingsLink.PERMISSIONS)
        }
    }
    // Bluetooth switched on or off while the app is open.
    DisposableEffect(Unit) {
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        val listener = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                    BluetoothAdapter.STATE_ON -> receiver.start()
                    BluetoothAdapter.STATE_OFF -> receiver.stop()
                }
            }
        }
        ContextCompat.registerReceiver(context, listener, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(listener) }
    }
    LifecycleResumeEffect(granted) {
        granted = SettingsLink.hasPermissions(context)
        receiver.start()
        onPauseOrDispose { receiver.stop() }
    }
}
