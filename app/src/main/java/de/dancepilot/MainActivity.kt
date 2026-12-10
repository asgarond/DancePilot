package de.dancepilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.dancepilot.ui.AddTitlesScreen
import de.dancepilot.ui.AddTitlesViewModel
import de.dancepilot.ui.DancePilotTheme
import de.dancepilot.ui.HudBackground
import de.dancepilot.ui.LibraryViewModel
import de.dancepilot.ui.MainScreen
import de.dancepilot.ui.PlayerViewModel
import de.dancepilot.ui.SettingsScreen
import de.dancepilot.ui.SettingsViewModel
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
                val newTitles: AddTitlesViewModel = viewModel()
                BackHandler(enabled = showSettings) {
                    if (addingTitles) addingTitles = false else showSettings = false
                }

                val keepScreenOn by settings.keepScreenOn.collectAsStateWithLifecycle()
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
                    if (showSettings && addingTitles && folder != null) {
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
                            onFolderPicked = settings::setFolder,
                            onRescan = { folderUri?.let(settings::scan) },
                            onAddTitles = { addingTitles = true },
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
                }
            }
        }
    }
}
