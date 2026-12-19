package com.onthecrow.wallper.wallpapers.view

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Selecting the grid's cards with a finger: a card held is selected ([onStart]), and the finger may then go on
 * over others without lifting ([onDrag], with the card it is over each time that changes) until it lifts
 * ([onEnd]). Held near the grid's top or bottom, the grid scrolls by itself under the finger, the faster the
 * nearer.
 *
 * Once a card is held the gesture is this one's alone: the grid doesn't scroll with the finger and the card under
 * it gets no tap when the finger lifts. Until then nothing is taken from the cards or the scroll.
 *
 * @param idOfKey the wallpaper of a grid item's key, null for what can't be selected (a title, a catalog offer).
 * @param startPadding the grid's content padding at its start: its items' offsets leave it out.
 */
@Composable
internal fun Modifier.selectionGestures(
    gridState: LazyGridState,
    idOfKey: (Any) -> Int?,
    startPadding: Dp,
    onStart: (Int) -> Unit,
    onDrag: (Int) -> Unit,
    onEnd: () -> Unit,
): Modifier {
    val currentIdOfKey by rememberUpdatedState(idOfKey)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnEnd by rememberUpdatedState(onEnd)
    val startPaddingPx = with(LocalDensity.current) { startPadding.toPx() }
    val edge = with(LocalDensity.current) { ScrollEdge.toPx() }
    val maxSpeed = with(LocalDensity.current) { MaxScrollSpeed.toPx() }

    // Where the finger that selects is, null while none does, and the card it was over last.
    var finger by remember { mutableStateOf<Offset?>(null) }
    var lastId by remember { mutableStateOf<Int?>(null) }
    // Pixels a second the grid scrolls by itself, down when positive.
    var scrollSpeed by remember { mutableFloatStateOf(0f) }

    fun idAt(position: Offset): Int? {
        val info = gridState.layoutInfo
        // An item's offset is from where the content starts, after the content padding.
        val x = position.x - startPaddingPx
        val y = position.y + info.viewportStartOffset
        val item = info.visibleItemsInfo.firstOrNull { item ->
            x >= item.offset.x && x < item.offset.x + item.size.width &&
                y >= item.offset.y && y < item.offset.y + item.size.height
        }
        return item?.key?.let(currentIdOfKey)
    }

    fun moveTo(position: Offset) {
        val id = idAt(position) ?: return
        if (id != lastId) {
            lastId = id
            currentOnDrag(id)
        }
    }

    val isScrolling = scrollSpeed != 0f
    LaunchedEffect(isScrolling) {
        if (!isScrolling) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            gridState.scrollBy(scrollSpeed * (now - last) / 1e9f)
            last = now
            // The finger is still; the cards move under it.
            finger?.let(::moveTo)
        }
    }

    return pointerInput(gridState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // Null once the finger lifts or moves away first: a tap or a scroll, not this gesture's.
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val first = idAt(held.position) ?: return@awaitEachGesture
            lastId = first
            finger = held.position
            currentOnStart(first)
            try {
                // Before the grid and its cards see them: the finger no longer scrolls or taps.
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == held.id }
                    event.changes.forEach { it.consume() }
                    if (change == null || !change.pressed) break
                    finger = change.position
                    moveTo(change.position)
                    val info = gridState.layoutInfo
                    // The list shows under the bar, in its top padding: the top edge is where the bar ends.
                    val top = info.beforeContentPadding.toFloat()
                    val bottom = (info.viewportSize.height - info.afterContentPadding).toFloat()
                    scrollSpeed = when {
                        change.position.y < top + edge ->
                            -maxSpeed * ((top + edge - change.position.y) / edge).coerceIn(0f, 1f)
                        change.position.y > bottom - edge ->
                            maxSpeed * ((change.position.y - (bottom - edge)) / edge).coerceIn(0f, 1f)
                        else -> 0f
                    }
                }
            } finally {
                finger = null
                lastId = null
                scrollSpeed = 0f
                currentOnEnd()
            }
        }
    }
}

/** How near the grid's top or bottom the finger scrolls it, and how fast at the very edge, a second. */
private val ScrollEdge = 72.dp
private val MaxScrollSpeed = 900.dp
