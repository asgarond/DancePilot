package de.dancepilot.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Colour set of the HUD look: dark slate panels, steel-blue lines, one orange accent. */
object HudColors {
    val Background = Color(0xFF0D1117)
    val PanelTop = Color(0xFF3B4753)
    val PanelBottom = Color(0xFF232C36)
    val Line = Color(0xFF5E7791)
    val Accent = Color(0xFFE8602C)
    val Text = Color(0xFFF2F4F7)
    val TextDim = Color(0xFF9AA7B4)
    val Warning = Color(0xFFFFB04A)
    /** Speaker symbol while an external speaker is connected. */
    val Connected = Color(0xFF3DA5FF)
}

private val DanceDark = darkColorScheme(
    primary = HudColors.Accent,
    onPrimary = Color.White,
    secondary = HudColors.Line,
    background = HudColors.Background,
    surface = HudColors.PanelBottom,
    onBackground = HudColors.Text,
    onSurface = HudColors.Text,
)

/** Calm, high-contrast dark theme for dance halls (specification 4.2). */
@Composable
fun DancePilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DanceDark, content = content)
}
