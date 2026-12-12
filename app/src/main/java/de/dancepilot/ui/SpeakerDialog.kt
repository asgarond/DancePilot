package de.dancepilot.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dancepilot.R
import de.dancepilot.media.BluetoothSpeakers
import de.dancepilot.media.Speaker

/** Loudspeaker symbol: box, cone and two sound waves, drawn so no icon library is needed. */
@Composable
fun SpeakerIcon(tint: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cone = Path().apply {
            moveTo(w * 0.08f, h * 0.36f)
            lineTo(w * 0.26f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.50f, h * 0.86f)
            lineTo(w * 0.26f, h * 0.64f)
            lineTo(w * 0.08f, h * 0.64f)
            close()
        }
        drawPath(cone, tint)
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
        for (r in listOf(0.20f, 0.36f)) {
            drawArc(
                color = tint,
                startAngle = -50f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(w * 0.50f - w * r, h * 0.5f - h * r),
                size = Size(w * r * 2f, h * r * 2f),
                style = stroke,
            )
        }
    }
}

/**
 * Speaker window: what the music plays on now, the paired Bluetooth speakers, and a search for new ones nearby.
 * Ultimate Ears speakers are ordinary Bluetooth speakers here and get a note in their status line.
 */
@Composable
fun SpeakerDialog(speakers: SpeakerViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val bluetooth = speakers.bluetooth
    val external by speakers.external.collectAsStateWithLifecycle()
    val list by bluetooth.speakers.collectAsStateWithLifecycle()
    val scanning by bluetooth.scanning.collectAsStateWithLifecycle()
    val enabled by bluetooth.enabled.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(bluetooth.hasPermission()) }
    var denied by remember { mutableStateOf(false) }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = bluetooth.hasPermission()
        denied = !granted
    }
    val askEnable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        bluetooth.open()
    }
    // Coming back from the system settings: permission or Bluetooth may have changed there.
    LifecycleResumeEffect(Unit) {
        granted = bluetooth.hasPermission()
        onPauseOrDispose { }
    }
    DisposableEffect(granted) {
        bluetooth.open()
        onDispose { bluetooth.close() }
    }

    fun openBluetoothSettings() = context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = ChamferShape(14.dp)
        Column(
            Modifier
                .padding(16.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(HudColors.PanelBottom)
                .border(2.dp, HudColors.Accent, shape)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpeakerIcon(if (external.isEmpty()) HudColors.TextDim else HudColors.Connected)
                Text(
                    stringResource(R.string.speakers_title).uppercase(),
                    color = HudColors.Text,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 20.sp),
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            Column {
                Text(stringResource(R.string.speakers_playing_on), color = HudColors.TextDim, fontSize = 13.sp)
                if (external.isEmpty()) {
                    Name(stringResource(R.string.speakers_internal), HudColors.Text)
                } else {
                    external.forEach { Name(it.name.ifBlank { stringResource(R.string.speakers_unnamed) }, HudColors.Connected) }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(HudColors.Line))

            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    !bluetooth.available -> Hint(stringResource(R.string.speakers_no_bluetooth))
                    !granted -> {
                        Hint(stringResource(if (denied) R.string.speakers_permission_denied else R.string.speakers_permission))
                        HudButton(
                            label = stringResource(R.string.speakers_allow),
                            onClick = { askPermission.launch(BluetoothSpeakers.PERMISSIONS) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (denied) {
                            HudButton(
                                label = stringResource(R.string.speakers_app_settings),
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    !enabled -> {
                        Hint(stringResource(R.string.speakers_bluetooth_off))
                        HudButton(
                            label = stringResource(R.string.speakers_bluetooth_on),
                            onClick = { askEnable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> {
                        val paired = list.filter { it.bonded }
                        val nearby = list.filter { !it.bonded }
                        if (paired.isNotEmpty()) {
                            Section(stringResource(R.string.speakers_paired))
                            paired.forEach { speaker ->
                                SpeakerRow(speaker, onClick = { if (!speaker.connected) openBluetoothSettings() })
                            }
                        }
                        Section(stringResource(R.string.speakers_nearby))
                        nearby.forEach { speaker -> SpeakerRow(speaker, onClick = { bluetooth.pair(speaker.address) }) }
                        if (nearby.isEmpty()) {
                            Hint(stringResource(if (scanning) R.string.speakers_searching else R.string.speakers_none_found))
                        }
                        Hint(stringResource(R.string.speakers_reconnect_hint))
                        HudButton(
                            label = stringResource(if (scanning) R.string.speakers_searching_short else R.string.speakers_search),
                            onClick = { bluetooth.scan() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HudButton(
                            label = stringResource(R.string.speakers_bluetooth_settings),
                            onClick = ::openBluetoothSettings,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            HudButton(label = stringResource(R.string.close), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SpeakerRow(speaker: Speaker, onClick: () -> Unit) {
    val shape = ChamferShape(8.dp)
    val status = stringResource(
        when {
            speaker.connected -> R.string.speakers_connected
            speaker.bonding -> R.string.speakers_pairing
            speaker.bonded -> R.string.speakers_not_connected
            else -> R.string.speakers_tap_to_pair
        },
    ) + if (speaker.ultimateEars) " · Ultimate Ears" else ""
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(HudColors.PanelTop)
            .border(1.dp, if (speaker.connected) HudColors.Connected else HudColors.Line, shape)
            .clickable(role = Role.Button, enabled = !speaker.connected && !speaker.bonding, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeakerIcon(if (speaker.connected) HudColors.Connected else HudColors.TextDim, Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Name(speaker.name, HudColors.Text)
            Text(
                status,
                color = when {
                    speaker.connected -> HudColors.Connected
                    !speaker.bonded && !speaker.bonding -> HudColors.Accent
                    else -> HudColors.TextDim
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp),
            )
        }
    }
}

/** A device name: shrinks first, then ends with dots (UI rule). */
@Composable
private fun Name(text: String, color: Color) {
    Text(
        text,
        color = color,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 17.sp),
    )
}

@Composable
private fun Section(text: String) {
    Text(text.uppercase(), color = HudColors.Accent, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp)
}

@Composable
private fun Hint(text: String) {
    Text(text, color = HudColors.TextDim, fontSize = 14.sp)
}
