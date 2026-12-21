package com.onthecrow.wallper.wallpapers.view

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Takes the list back to its top in one move. Not `animateScrollToItem`: that one animates to where it guesses
 * the top is, from the rows on screen, and a grid whose rows differ (a section's title, a row of cards) has it
 * stop short and start again for the rest. Here every frame goes by where the list is: how far the top seems
 * to be says how fast ([ScrollToTopMotion]), exactly once the first row is on screen. From far away it jumps
 * near first, as the system's does.
 */
internal suspend fun LazyGridState.scrollToTop() {
    val viewport = layoutInfo.viewportSize.height.toFloat()
    if (viewport <= 0f) return
    val jumpTo = layoutInfo.visibleItemsInfo.size * ScrollToTopMotion.FAR_VIEWPORTS
    if (jumpTo > 0 && firstVisibleItemIndex > jumpTo) scrollToItem(jumpTo)
    scroll {
        var speed = 0f
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = ((now - last) / NANOS_IN_SECOND).coerceAtMost(ScrollToTopMotion.LONGEST_FRAME)
            last = now
            val remaining = distanceToTop()
            if (remaining < 0.5f) break
            speed = ScrollToTopMotion.speed(remaining, speed, seconds, viewport)
            val step = min(speed * seconds, remaining)
            // Less than asked: the list is at its top, whatever the guess said.
            if (abs(scrollBy(-step)) < step - 0.5f) break
        }
    }
}

/** How far the list is scrolled from its top: exactly once its first row is on screen, a guess before. */
private fun LazyGridState.distanceToTop(): Float {
    val items = layoutInfo.visibleItemsInfo
    if (firstVisibleItemIndex == 0 || items.isEmpty()) return firstVisibleItemScrollOffset.toFloat()
    val first = items.first()
    val last = items.last()
    return ScrollToTopMotion.distance(
        firstIndex = firstVisibleItemIndex,
        firstOffset = firstVisibleItemScrollOffset,
        items = items.size,
        rows = items.distinctBy { it.offset.y }.size,
        height = last.offset.y + last.size.height - first.offset.y,
    )
}

/** How the list moves to its top: tested on the JVM. */
internal object ScrollToTopMotion {

    /** From farther than this many screens of items the list jumps nearer first. */
    const val FAR_VIEWPORTS = 5

    /** A frame that took longer (a stall) moves the list as one of this length, in seconds. */
    const val LONGEST_FRAME = 0.05f

    /** The fastest it goes, in screens a second. */
    private const val TOP_SPEED = 7f

    /** It gets to that speed in this many seconds, from standing. */
    private const val RAMP = 0.12f

    /** Near the top the speed is what is left over this many seconds: it comes to rest, never stops short. */
    private const val SETTLE = 0.12f

    /** The slowest it goes, in screens a second: the last pixels take no time. */
    private const val SLOWEST = 0.1f

    /**
     * A guess of how far the top is while the first row isn't on screen, in pixels: the rows above, as tall and
     * as full as those on screen ([items] in [rows], [height] together). Never nothing: there is a row above.
     */
    fun distance(firstIndex: Int, firstOffset: Int, items: Int, rows: Int, height: Int): Float {
        if (items <= 0 || rows <= 0) return firstOffset.toFloat()
        val rowsAbove = firstIndex * rows / items.toFloat()
        return firstOffset + rowsAbove * height / rows
    }

    /**
     * The speed for the next frame, in pixels a second: as fast as it goes while the top is far, slower as it
     * comes near ([remaining] pixels), and no faster than it can get from the speed it had ([previous])
     * [seconds] ago, so that it starts softly.
     */
    fun speed(remaining: Float, previous: Float, seconds: Float, viewport: Float): Float {
        val top = viewport * TOP_SPEED
        val wanted = min(remaining / SETTLE, top)
        val reachable = previous + top / RAMP * seconds
        return max(min(wanted, reachable), viewport * SLOWEST)
    }
}

private const val NANOS_IN_SECOND = 1_000_000_000f
