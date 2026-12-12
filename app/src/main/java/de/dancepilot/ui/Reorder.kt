package de.dancepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Moving and removing the entries of a list by pressing and dragging. A long press lifts an entry. Dragging it up or
 * down moves it: the others make room, and letting go moves it there with one call of `onMove(from, to)`; near the
 * top or bottom edge the list scrolls along. Dragging it to the left instead slides it out: let go past a third of
 * the width and it is removed with `onRemove(index)`, let go earlier and it slides back.
 *
 * The list shows [order] instead of its own items: each entry with the index it has in the real list. While the real
 * list has not caught up with a drop yet, the dropped order stays on screen, so nothing jumps back.
 */
@Stable
class ReorderState<T> internal constructor(val listState: LazyListState) {
    internal var items: List<T> by mutableStateOf(emptyList())

    /** Index in [items] of the lifted entry, or -1. */
    var from by mutableIntStateOf(-1)
        internal set

    /** Where the lifted entry would land now. */
    var to by mutableIntStateOf(-1)
        internal set

    internal var fingerY by mutableFloatStateOf(0f)
    internal var grabY = 0f

    /** How the lifted entry is being dragged; decided by the first clear movement. */
    internal enum class Mode { UNDECIDED, MOVE, SWIPE }

    internal var mode by mutableStateOf(Mode.UNDECIDED)

    /** Sideways shift of the lifted entry while sliding it out (0 or less). */
    internal var swipeX by mutableFloatStateOf(0f)

    /** True while letting go would remove the lifted entry. */
    val removing: Boolean
        get() = mode == Mode.SWIPE && -swipeX > listState.layoutInfo.viewportSize.width / 3f

    // The order right after a drop, kept until the real list changes.
    private var dropped: List<IndexedValue<T>>? by mutableStateOf(null)
    private var droppedFor: List<T>? = null

    val dragging: Boolean get() = from >= 0

    /** The entries to show, in their shown order, each with its index in the real list. */
    val order: List<IndexedValue<T>>
        get() {
            if (dragging) {
                val list = items.withIndex().toMutableList()
                list.add(to, list.removeAt(from))
                return list
            }
            val kept = dropped
            return if (kept != null && droppedFor === items) kept else items.withIndex().toList()
        }

    internal fun drop(onMove: (Int, Int) -> Unit, onRemove: ((Int) -> Unit)?) {
        if (from >= 0 && removing && onRemove != null) {
            dropped = items.withIndex().filter { it.index != from }
            droppedFor = items
            onRemove(from)
        } else if (from >= 0 && to >= 0 && from != to) {
            dropped = order
            droppedFor = items
            onMove(from, to)
        }
        from = -1
        to = -1
        mode = Mode.UNDECIDED
        swipeX = 0f
    }

    internal fun update(newItems: List<T>) {
        if (newItems !== items) {
            items = newItems
            dropped = null
            droppedFor = null
        }
    }

    /** Shown position under the finger, among the entries of the list (not a button after them). */
    internal fun slotUnderFinger(): Int? {
        val info = listState.layoutInfo.visibleItemsInfo.filter { it.index < items.size }
        if (info.isEmpty()) return null
        val hit = info.firstOrNull { fingerY >= it.offset && fingerY < it.offset + it.size }
        return hit?.index ?: if (fingerY < info.first().offset) info.first().index else info.last().index
    }

    /** Vertical shift of the lifted entry, so it stays under the finger. */
    internal fun liftOffset(): Float {
        val slot = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == to } ?: return 0f
        return fingerY - grabY - slot.offset
    }
}

@Composable
fun <T> rememberReorderState(listState: LazyListState, items: List<T>): ReorderState<T> {
    val state = remember(listState) { ReorderState<T>(listState) }
    state.update(items)
    return state
}

/** Goes on the LazyColumn: a long press lifts the entry under the finger, dragging moves it. */
@Composable
fun <T> Modifier.reorderable(
    state: ReorderState<T>,
    onStart: () -> Unit = {},
    onRemove: ((Int) -> Unit)? = null,
    onMove: (Int, Int) -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentMove by rememberUpdatedState(onMove)
    val currentRemove by rememberUpdatedState(onRemove)
    val decide = with(LocalDensity.current) { 12.dp.toPx() }
    val currentStart by rememberUpdatedState(onStart)
    val edge = with(LocalDensity.current) { 48.dp.toPx() }

    // Scrolls while the finger rests near the top or bottom edge.
    LaunchedEffect(state.dragging) {
        while (isActive && state.dragging) {
            if (state.mode != ReorderState.Mode.MOVE) {
                delay(16)
                continue
            }
            val height = state.listState.layoutInfo.viewportSize.height
            val step = when {
                state.fingerY < edge -> -(edge - state.fingerY) / 4f
                state.fingerY > height - edge -> (state.fingerY - (height - edge)) / 4f
                else -> 0f
            }
            if (step != 0f) {
                state.listState.scrollBy(step)
                state.slotUnderFinger()?.let { state.to = it }
            }
            delay(16)
        }
    }

    // A short buzz when sliding out passes the point where letting go removes.
    LaunchedEffect(state.removing) {
        if (state.removing) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    return pointerInput(state) {
        var dx = 0f
        var dy = 0f
        detectDragGesturesAfterLongPress(
            onDragStart = { start ->
                state.fingerY = start.y
                val item = state.listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index < state.items.size && start.y >= it.offset && start.y < it.offset + it.size }
                    ?: return@detectDragGesturesAfterLongPress
                state.grabY = start.y - item.offset
                dx = 0f
                dy = 0f
                state.mode = ReorderState.Mode.UNDECIDED
                state.swipeX = 0f
                state.from = item.index
                state.to = item.index
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentStart()
            },
            onDrag = { change, amount ->
                if (!state.dragging) return@detectDragGesturesAfterLongPress
                change.consume()
                dx += amount.x
                dy += amount.y
                if (state.mode == ReorderState.Mode.UNDECIDED && maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) > decide) {
                    state.mode = if (currentRemove != null && dx < 0 && -dx > kotlin.math.abs(dy)) {
                        ReorderState.Mode.SWIPE
                    } else {
                        ReorderState.Mode.MOVE
                    }
                }
                when (state.mode) {
                    ReorderState.Mode.SWIPE -> state.swipeX = dx.coerceAtMost(0f)
                    ReorderState.Mode.MOVE -> {
                        state.fingerY += amount.y
                        state.slotUnderFinger()?.let { state.to = it }
                    }
                    ReorderState.Mode.UNDECIDED -> state.fingerY += amount.y
                }
            },
            onDragEnd = { state.drop(currentMove, currentRemove) },
            onDragCancel = { state.drop(currentMove, null) },
        )
    }
}

/** Goes on each entry: lifts the dragged one above the others and keeps it under the finger. */
fun <T> Modifier.reorderItem(state: ReorderState<T>, realIndex: Int): Modifier =
    if (state.dragging && realIndex == state.from) {
        zIndex(1f)
            .graphicsLayer {
                if (state.mode == ReorderState.Mode.MOVE) translationY = state.liftOffset()
                translationX = state.swipeX
                shadowElevation = 12f
            }
            .background(if (state.removing) RemoveRed else HudColors.PanelBottom)
    } else {
        this
    }

/** Background of an entry that is removed when let go. */
private val RemoveRed = androidx.compose.ui.graphics.Color(0xFF8E2A1E)
