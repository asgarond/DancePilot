package de.dancepilot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.dancepilot.domain.Waveform
import kotlin.math.pow

private const val CONTRAST = 1.6f

/**
 * The whole track as one curve (the louder of the two channels). The played part is orange, a bright line marks the
 * position. Tapping or dragging jumps to that place. Without data yet, a flat line is shown.
 */
@Composable
fun WaveformView(
    waveform: Waveform?,
    fraction: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
) {
    val seek by rememberUpdatedState(onSeek)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) { detectTapGestures { seek(it.x / size.width) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> seek(change.position.x / size.width) } },
    ) {
        val middle = size.height / 2f
        val room = middle - 1.dp.toPx()
        val barWidth = 2.dp.toPx()
        val step = barWidth + 1f
        val bars = (size.width / step).toInt().coerceAtLeast(1)
        val values = waveform?.let { w ->
            IntArray(w.left.size) { maxOf(w.left[it].toInt() and 0xFF, w.right[it].toInt() and 0xFF) }
        }
        // Scaled to the loudest part, so a quiet recording is still readable.
        val loudest = values?.maxOrNull() ?: 0

        for (bar in 0 until bars) {
            var peak = 0
            if (values != null && loudest > 0) {
                val from = bar * values.size / bars
                val to = maxOf(from + 1, (bar + 1) * values.size / bars)
                for (i in from until to) peak += values[i]
                peak /= to - from
            }
            // The power widens the gap between quiet and loud parts.
            val level = if (loudest > 0) (peak.toFloat() / loudest).pow(CONTRAST) else 0f
            val height = maxOf(1.dp.toPx(), room * level)
            val x = bar * step
            drawRect(
                if (x < size.width * fraction) HudColors.Accent else HudColors.Line,
                Offset(x, middle - height),
                Size(barWidth, height * 2),
            )
        }
        val marker = 2.dp.toPx()
        drawRect(HudColors.Text, Offset((size.width * fraction - marker / 2).coerceIn(0f, size.width - marker), 0f), Size(marker, size.height))
    }
}
