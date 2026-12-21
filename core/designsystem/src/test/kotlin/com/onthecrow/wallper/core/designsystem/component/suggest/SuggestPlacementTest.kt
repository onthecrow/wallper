package com.onthecrow.wallper.core.designsystem.component.suggest

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SuggestPlacementTest {

    private val area = IntRect(40, 100, 1040, 2300)
    private val bubble = IntSize(600, 300)

    @Test
    fun `the bubble goes under its element, centred on it`() {
        val placed = SuggestPlacement.bubble(IntRect(300, 400, 800, 900), bubble, area, gap = 30, inset = 70)

        assertFalse(placed.isAbove)
        assertEquals(IntOffset(250, 930), placed.offset)
    }

    @Test
    fun `with no room under the element it goes over it`() {
        val placed = SuggestPlacement.bubble(IntRect(300, 1700, 800, 2200), bubble, area, gap = 30, inset = 70)

        assertTrue(placed.isAbove)
        assertEquals(IntOffset(250, 1370), placed.offset)
    }

    @Test
    fun `it stays inside the screen by an element at its side, or one that leaves no room`() {
        val atSide = SuggestPlacement.bubble(IntRect(40, 400, 540, 900), bubble, area, gap = 30, inset = 70)
        assertEquals(40, atSide.offset.x)

        val atEnd = SuggestPlacement.bubble(IntRect(700, 400, 1040, 900), bubble, area, gap = 30, inset = 70)
        assertEquals(440, atEnd.offset.x)

        // As tall as the screen: over or under, the bubble is still on it.
        val tall = SuggestPlacement.bubble(IntRect(300, 150, 800, 2250), bubble, area, gap = 30, inset = 70)
        assertTrue(tall.offset.y >= area.top && tall.offset.y + bubble.height <= area.bottom)
    }

    @Test
    fun `the tail points at the element's middle`() {
        val placed = SuggestPlacement.bubble(IntRect(300, 400, 800, 900), bubble, area, gap = 30, inset = 70)
        assertEquals(SuggestPlacement.Tail.MIDDLE, placed.tail)
        assertEquals(550, placed.offset.x + placed.tipX)

        // Off the element's middle the bubble can't be centred, but the tail still finds it.
        val aside = SuggestPlacement.bubble(IntRect(40, 400, 440, 900), bubble, area, gap = 30, inset = 70)
        assertEquals(SuggestPlacement.Tail.MIDDLE, aside.tail)
        assertEquals(240, aside.offset.x + aside.tipX)
    }

    @Test
    fun `by the screen's side the bubble's own side runs on into the tail`() {
        // A button in the bar's right corner, its middle 74 from the edge.
        val right = SuggestPlacement.bubble(IntRect(943, 110, 1069, 236), bubble, area, gap = 30, inset = 70, tipInset = 9)
        assertEquals(SuggestPlacement.Tail.RIGHT, right.tail)
        // The tip, a little in from the bubble's end, is at the button's middle.
        assertEquals(bubble.width - 9, right.tipX)
        assertEquals(1006, right.offset.x + right.tipX)

        val left = SuggestPlacement.bubble(IntRect(21, 2100, 147, 2226), bubble, area, gap = 30, inset = 70, tipInset = 9)
        assertEquals(SuggestPlacement.Tail.LEFT, left.tail)
        assertEquals(9, left.tipX)
        assertEquals(84, left.offset.x + left.tipX)
        assertTrue(left.isAbove)
    }

    @Test
    fun `what is around the hole covers the screen but the hole`() {
        val size = IntSize(1080, 2400)
        val hole = IntRect(100, 300, 500, 700)

        val around = SuggestPlacement.around(hole, size)

        assertEquals(size.width * size.height - hole.width * hole.height, around.sumOf { it.width * it.height })
        assertTrue(around.none { it.overlaps(hole) })
        // A hole half off the screen leaves nothing of a negative size.
        assertTrue(SuggestPlacement.around(IntRect(-50, 2300, 300, 2500), size).all { it.width >= 0 && it.height >= 0 })
    }
}
