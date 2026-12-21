package com.onthecrow.wallper.core.designsystem.component.suggest

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

/** Where a suggest's bubble goes by its element, and what of the screen takes touches around it: tested on the JVM. */
internal object SuggestPlacement {

    /** Where the bubble's tail leaves it. */
    enum class Tail {
        /** Out of its edge, a curve to each side. */
        MIDDLE,

        /** At its left end: the bubble's left side runs straight on into the tail's tip, as a chat's does. */
        LEFT,

        /** At its right end, the same way. */
        RIGHT,
    }

    /**
     * The bubble's corner, whether it is over the element (under it otherwise), and its tail: which kind, and
     * its tip's place from the bubble's left.
     */
    data class Bubble(val offset: IntOffset, val isAbove: Boolean, val tail: Tail, val tipX: Int)

    /**
     * A bubble of [size] by the element at [hole], inside [area] (the screen without the system's bars and a
     * margin): under the element, [gap] from it, or over it where there is no room under; centred on it as far
     * as [area] lets it. Where it fits neither way it goes where there is more room, and stays inside [area].
     *
     * Its tail points at the element's middle. Where that is nearer the bubble's end than [inset] (a tail out
     * of the edge needs that much: the corner and half its own width), an element by the screen's side, the
     * bubble moves so that its end is by the element's middle and the tail is that side going straight on: its
     * tip, round as any, is [tipInset] in from the side, and that is what is at the element's middle.
     */
    fun bubble(hole: IntRect, size: IntSize, area: IntRect, gap: Int, inset: Int, tipInset: Int = 0): Bubble {
        val below = hole.bottom + gap
        val above = hole.top - gap - size.height
        val fitsBelow = below + size.height <= area.bottom
        val fitsAbove = above >= area.top
        val isAbove = !fitsBelow && (fitsAbove || hole.top - area.top > area.bottom - hole.bottom)
        val y = (if (isAbove) above else below).coerceIn(area.top, maxOf(area.top, area.bottom - size.height))
        val middle = hole.center.x
        val centred = (middle - size.width / 2).coerceIn(area.left, maxOf(area.left, area.right - size.width))
        val tip = middle - centred
        return when {
            // Too narrow for anything else, or the element is beyond the screen: from its middle.
            size.width < inset * 2 || middle !in area.left..area.right ->
                Bubble(IntOffset(centred, y), isAbove, Tail.MIDDLE, size.width / 2)
            tip < inset -> Bubble(IntOffset(middle - tipInset, y), isAbove, Tail.LEFT, tipInset)
            tip > size.width - inset ->
                Bubble(IntOffset(middle - size.width + tipInset, y), isAbove, Tail.RIGHT, size.width - tipInset)
            else -> Bubble(IntOffset(centred, y), isAbove, Tail.MIDDLE, tip)
        }
    }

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
