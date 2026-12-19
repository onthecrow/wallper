package com.onthecrow.wallper.wallpapers.model

import kotlin.test.Test
import kotlin.test.assertEquals

class SelectionTest {

    private val order = listOf(7, 3, 9, 1, 4)

    @Test
    fun `a range is everything between its ends in the list's order, whichever comes first`() {
        assertEquals(setOf(3, 9, 1), selectionRange(order, from = 3, to = 1))
        assertEquals(setOf(3, 9, 1), selectionRange(order, from = 1, to = 3))
        assertEquals(setOf(9), selectionRange(order, from = 9, to = 9))
        assertEquals(order.toSet(), selectionRange(order, from = 7, to = 4))
    }

    @Test
    fun `an end that isn't in the list leaves the start alone, and a start that isn't leaves nothing`() {
        assertEquals(setOf(9), selectionRange(order, from = 9, to = 100))
        assertEquals(emptySet(), selectionRange(order, from = 100, to = 9))
    }
}
