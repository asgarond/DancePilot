package de.dancepilot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Rectangle with two cut corners (top left and bottom right). */
class ChamferShape(private val cut: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2f)
        val path = Path().apply {
            moveTo(c, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - c)
            lineTo(size.width - c, size.height)
            lineTo(0f, size.height)
            lineTo(0f, c)
            close()
        }
        return Outline.Generic(path)
    }
}

/** Dark background with a faint dot grid and a few large arcs, like a head-up display. */
@Composable
fun HudBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    Box(
        modifier
            .fillMaxSize()
            .background(HudColors.Background)
            .drawBehind {
                val step = with(density) { 14.dp.toPx() }
                val dot = Color.White.copy(alpha = 0.07f)
                var y = step / 2f
                while (y < size.height) {
                    var x = step / 2f
                    while (x < size.width) {
                        drawCircle(dot, radius = 1.2f, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
                val center = Offset(size.width * 0.9f, size.height * 0.1f)
                val stroke = Stroke(width = with(density) { 2.dp.toPx() })
                listOf(0.45f, 0.65f, 0.85f).forEachIndexed { i, f ->
                    val r = size.width * f
                    drawArc(
                        color = HudColors.Line.copy(alpha = 0.30f - i * 0.06f),
                        startAngle = 100f + i * 25f,
                        sweepAngle = 190f - i * 30f,
                        useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = Size(r * 2, r * 2),
                        style = stroke,
                    )
                }
            },
        content = content,
    )
}

/**
 * Slate button with an orange marker. The label shrinks before it wraps (UI rule); with [maxLines] above 1 it may
 * wrap between words once the smallest size is reached, and is never broken inside a word.
 */
@Composable
fun HudButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    maxLines: Int = 1,
    compact: Boolean = false,
    /** The orange triangle before the label; left out where room is short. */
    marker: Boolean = true,
    minHeight: Dp = 52.dp,
    /** Part of the button filled from the left, 0 to 1 (holding it; the endless shuffle being on). */
    fill: Float = 0f,
) {
    val shape = ChamferShape(10.dp)
    Row(
        modifier
            .heightIn(min = minHeight)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
            .drawBehind {
                if (fill > 0f) drawRect(HudColors.Accent.copy(alpha = 0.45f), size = Size(size.width * fill.coerceAtMost(1f), size.height))
            }
            .border(if (selected) 2.dp else 1.dp, if (selected) HudColors.Accent else HudColors.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact || !marker) 8.dp else 12.dp, vertical = if (minHeight < 52.dp) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (marker) {
            Canvas(Modifier.size(if (compact) 6.dp else 8.dp, 11.dp)) {
                val p = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(p, HudColors.Accent)
            }
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
        }
        if (maxLines > 1) {
            FitText(
                text = label.uppercase(),
                color = HudColors.Text,
                weight = FontWeight.Medium,
                maxLines = maxLines,
                // Small enough that two lines fit into the normal button height.
                maxSp = 14f,
                modifier = Modifier.weight(1f),
            )
        } else {
            Text(
                text = label.uppercase(),
                color = HudColors.Text,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 18.sp),
                textAlign = if (marker) null else TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Text that shrinks before it wraps and never breaks inside a word (UI rule). First it tries one line down to
 * [oneLineMinSp]; if that is too small it wraps between words at the largest size where every single word fits.
 */
@Composable
fun FitText(
    text: String,
    color: Color,
    weight: FontWeight,
    maxLines: Int,
    modifier: Modifier = Modifier,
    maxSp: Float = 16f,
    oneLineMinSp: Float = 11f,
    minSp: Float = 8f,
    textAlign: TextAlign? = null,
) {
    val measurer = rememberTextMeasurer()
    // Measure with the same style the text is drawn with; the theme adds letter spacing.
    val base = LocalTextStyle.current
    BoxWithConstraints(modifier) {
        val widthPx = constraints.maxWidth
        val words = text.split(' ').filter { it.isNotEmpty() }
        // Line height follows the font size; the theme's fixed one would make wrapped text far taller than needed.
        fun style(size: Float) = base.merge(TextStyle(fontSize = size.sp, fontWeight = weight, lineHeight = 1.15.em))
        fun oneLineFits(size: Float) =
            measurer.measure(text, style(size), softWrap = false, maxLines = 1).size.width <= widthPx
        fun wordsFit(size: Float) = words.all {
            measurer.measure(it, style(size), softWrap = false, maxLines = 1).size.width <= widthPx
        }
        var size = maxSp
        var wrap = false
        while (size > oneLineMinSp && !oneLineFits(size)) size -= 0.5f
        if (!oneLineFits(size)) {
            wrap = true
            size = maxSp
            while (size > minSp && !wordsFit(size)) size -= 0.5f
        }
        Text(
            text = text,
            color = color,
            style = style(size),
            maxLines = if (wrap) maxLines else 1,
            softWrap = wrap,
            textAlign = textAlign,
            modifier = if (textAlign != null) Modifier.fillMaxWidth() else Modifier,
        )
    }
}

/** Square panel button that holds a drawn icon (used for settings and back). */
@Composable
fun HudIconButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val shape = ChamferShape(8.dp)
    Box(
        modifier
            .size(48.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
            .border(1.dp, HudColors.Line, shape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

/** Gear symbol drawn as eight teeth around a ring, so no icon library is needed. */
@Composable
fun GearIcon(tint: Color, modifier: Modifier = Modifier.size(26.dp)) {
    Canvas(modifier) {
        val c = center
        val r = size.minDimension / 2f
        repeat(8) { i ->
            rotate(i * 45f, pivot = c) {
                drawRect(
                    tint,
                    topLeft = Offset(c.x - r * 0.15f, c.y - r),
                    size = Size(r * 0.30f, r * 0.40f),
                )
            }
        }
        drawCircle(tint, radius = r * 0.62f, center = c, style = Stroke(width = r * 0.24f))
    }
}

/** Left arrow for the back button. */
@Composable
fun BackIcon(tint: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.12f)
        val p = Path().apply {
            moveTo(w * 0.62f, h * 0.15f)
            lineTo(w * 0.28f, h * 0.5f)
            lineTo(w * 0.62f, h * 0.85f)
        }
        drawPath(p, tint, style = stroke)
    }
}
