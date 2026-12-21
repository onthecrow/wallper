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
        val placed = SuggestPlacement.bubble(IntRect(300, 400, 800, 900), bubble, area, gap = 30)

        assertFalse(placed.isAbove)
        assertEquals(IntOffset(250, 930), placed.offset)
    }

    @Test
    fun `with no room under the element it goes over it`() {
        val placed = SuggestPlacement.bubble(IntRect(300, 1700, 800, 2200), bubble, area, gap = 30)

        assertTrue(placed.isAbove)
        assertEquals(IntOffset(250, 1370), placed.offset)
    }

    @Test
    fun `it stays inside the screen by an element at its side, or one that leaves no room`() {
        val atSide = SuggestPlacement.bubble(IntRect(40, 400, 540, 900), bubble, area, gap = 30)
        assertEquals(40, atSide.offset.x)

        val atEnd = SuggestPlacement.bubble(IntRect(700, 400, 1040, 900), bubble, area, gap = 30)
        assertEquals(440, atEnd.offset.x)

        // As tall as the screen: over or under, the bubble is still on it.
        val tall = SuggestPlacement.bubble(IntRect(300, 150, 800, 2250), bubble, area, gap = 30)
        assertTrue(tall.offset.y >= area.top && tall.offset.y + bubble.height <= area.bottom)
    }

    @Test
    fun `the tail points at the element's middle, off the bubble's corners`() {
        assertEquals(250, SuggestPlacement.tailTip(center = 250, width = 600, inset = 70))
        // An element by the screen's side, its middle beyond the bubble's end.
        assertEquals(70, SuggestPlacement.tailTip(center = 10, width = 600, inset = 70))
        assertEquals(530, SuggestPlacement.tailTip(center = 900, width = 600, inset = 70))
        assertEquals(50, SuggestPlacement.tailTip(center = 10, width = 100, inset = 70))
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
