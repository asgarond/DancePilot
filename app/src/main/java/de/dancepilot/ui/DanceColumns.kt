package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.dancepilot.R
import de.dancepilot.domain.DanceGroup
import de.dancepilot.domain.DanceType

/**
 * The dance tiles at the right edge of the screen: the left column holds the Standard dances, the right one the Latin
 * dances. The tiles share the height that is there, so all of them stay visible on small phones.
 */
@Composable
fun DanceColumns(
    modifier: Modifier = Modifier,
    columnWidth: Dp = if (LocalWideLayout.current) 84.dp else 60.dp,
    tile: @Composable (DanceType, Modifier) -> Unit,
) {
    // On the tablet in landscape the tiles may use the whole height; on phones they stop at a comfortable size.
    val maxHeight = if (LocalWideLayout.current) Dp.Infinity else 480.dp
    Row(modifier.heightIn(max = maxHeight).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DanceGroup.entries.forEach { group ->
            Column(Modifier.width(columnWidth).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DanceType.entries.filter { it.group == group }.forEach { dance ->
                    tile(dance, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

/** True in the two-pane landscape layout of a tablet. */
val LocalWideLayout = staticCompositionLocalOf { false }

/** True on short phones (less than 700 dp of height for the app, like the Galaxy A8): the player gets lower. */
val LocalShortLayout = staticCompositionLocalOf { false }

/** One dance: its code and one line of counts below. A long press opens all titles of the dance. */
@Composable
fun DanceTile(
    dance: DanceType,
    info: String,
    available: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = ChamferShape(8.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(HudColors.PanelTop, HudColors.PanelBottom)))
            .border(if (selected) 2.dp else 1.dp, if (selected) HudColors.Accent else HudColors.Line, shape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = dance.label,
                onLongClickLabel = stringResource(R.string.show_titles),
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Both lines share the height of the tile and shrink with it, so the counts never fall off the bottom.
        Text(
            dance.code,
            color = if (available) HudColors.Text else HudColors.TextDim,
            fontWeight = FontWeight.Black,
            lineHeight = 1.15.em,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = if (LocalWideLayout.current) 26.sp else 18.sp, stepSize = 0.5.sp),
            modifier = Modifier.weight(3f, fill = false),
        )
        if (info.isNotEmpty()) Text(
            info,
            color = if (available) HudColors.Accent else HudColors.TextDim,
            lineHeight = 1.15.em,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = if (LocalWideLayout.current) 15.sp else 11.sp, stepSize = 0.5.sp),
            modifier = Modifier.weight(2f, fill = false),
        )
    }
}
