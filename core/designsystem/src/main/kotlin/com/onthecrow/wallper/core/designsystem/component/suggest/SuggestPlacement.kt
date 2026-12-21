package com.onthecrow.wallper.core.designsystem.component.suggest

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

/** Where a suggest's bubble goes by its element, and what of the screen takes touches around it: tested on the JVM. */
internal object SuggestPlacement {

    /** The bubble's corner, and whether it is over the element (under it otherwise). */
    data class Bubble(val offset: IntOffset, val isAbove: Boolean)

    /**
     * A bubble of [size] by the element at [hole], inside [area] (the screen without the system's bars and a
     * margin): under the element, [gap] from it, or over it where there is no room under; centred on it as far
     * as [area] lets it. Where it fits neither way it goes where there is more room, and stays inside [area].
     */
    fun bubble(hole: IntRect, size: IntSize, area: IntRect, gap: Int): Bubble {
        val below = hole.bottom + gap
        val above = hole.top - gap - size.height
        val fitsBelow = below + size.height <= area.bottom
        val fitsAbove = above >= area.top
        val isAbove = !fitsBelow && (fitsAbove || hole.top - area.top > area.bottom - hole.bottom)
        val x = (hole.center.x - size.width / 2).coerceIn(area.left, maxOf(area.left, area.right - size.width))
        val y = (if (isAbove) above else below).coerceIn(area.top, maxOf(area.top, area.bottom - size.height))
        return Bubble(IntOffset(x, y), isAbove)
    }

    /**
     * Where the bubble's tail points from, along a bubble [width] wide: at the element's [center] (from the
     * bubble's left), kept [inset] from the bubble's ends, where its corners are; the middle of a bubble too
     * narrow for that.
     */
    fun tailTip(center: Int, width: Int, inset: Int): Int =
        if (width < inset * 2) width / 2 else center.coerceIn(inset, width - inset)

    /**
     * The screen ([size]) around [hole] as four rectangles, over, under and at its sides: what closes the
     * suggest when touched, while the element in the hole takes its own touches.
     */
    fun around(hole: IntRect, size: IntSize): List<IntRect> {
        val top = hole.top.coerceIn(0, size.height)
        val bottom = hole.bottom.coerceIn(top, size.height)
        val left = hole.left.coerceIn(0, size.width)
        val right = hole.right.coerceIn(left, size.width)
        return listOf(
            IntRect(0, 0, size.width, top),
            IntRect(0, bottom, size.width, size.height),
            IntRect(0, top, left, bottom),
            IntRect(right, top, size.width, bottom),
        )
    }
}
