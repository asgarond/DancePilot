package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.dancepilot.R

/** Top bar: app title on the left, settings button on the right. */
@Composable
fun HudTopBar(onSettings: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = HudColors.Text)) { append("DANCE") }
                    withStyle(SpanStyle(color = HudColors.Accent)) { append("PILOT") }
                },
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 26.sp),
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            HudIconButton(description = stringResource(R.string.settings), onClick = onSettings) {
                GearIcon(tint = HudColors.Text)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line))
    }
}

/** Main screen with the three playback modes. Their content follows in later steps. */
@Composable
fun MainScreen(folderUri: String?, library: LibraryViewModel, onOpenSettings: () -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf(R.string.mode_instant, R.string.mode_sequence, R.string.mode_playlist)
    Column(Modifier.fillMaxSize()) {
        HudTopBar(onSettings = onOpenSettings)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            titles.forEachIndexed { index, title ->
                HudButton(
                    label = stringResource(title),
                    onClick = { mode = index },
                    selected = mode == index,
                    maxLines = 2,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (folderUri == null) {
                Text(stringResource(R.string.setup_missing_folder), color = HudColors.Text, fontSize = 16.sp)
                HudButton(
                    label = stringResource(R.string.open_settings),
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (mode == 2) {
                LibraryScreen(library)
            } else {
                Text(stringResource(R.string.not_built_yet), color = HudColors.TextDim, fontSize = 14.sp)
            }
        }
    }
}
