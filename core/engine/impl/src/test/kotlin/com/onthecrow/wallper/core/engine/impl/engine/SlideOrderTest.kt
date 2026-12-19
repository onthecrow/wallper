package com.onthecrow.wallper.core.engine.impl.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SlideOrderTest {

    /** The slides a series shows one after another, [steps] of them after the first. */
    private fun SlideOrder.run(steps: Int, failed: Set<Int> = emptySet()): List<Int> {
        val shown = mutableListOf(first())
        repeat(steps) {
            val next = next(after = shown.last(), failed = failed) ?: return shown
            onShown(next)
            shown += next
        }
        return shown
    }

    @Test
    fun `in order the slides come one after another, round the end`() {
        assertEquals(listOf(0, 1, 2, 0, 1), SlideOrder(count = 3, shuffle = false).run(steps = 4))
    }

    @Test
    fun `in order a slide that gave up is passed over, and the only one left stays`() {
        val order = SlideOrder(count = 3, shuffle = false)

        assertEquals(2, order.next(after = 0, failed = setOf(1)))
        assertEquals(0, order.next(after = 0, failed = setOf(1, 2)))
        assertNull(order.next(after = 0, failed = setOf(0, 1, 2)))
    }

    @Test
    fun `shuffled every slide shows once before any shows again`() {
        for (seed in 0..50) {
            val shown = SlideOrder(count = 5, shuffle = true, random = Random(seed)).run(steps = 14)

            shown.chunked(5).forEach { round -> assertEquals(setOf(0, 1, 2, 3, 4), round.toSet(), "seed $seed: $shown") }
        }
    }

    @Test
    fun `shuffled no slide shows twice in a row, also from one round to the next`() {
        for (seed in 0..200) {
            val shown = SlideOrder(count = 3, shuffle = true, random = Random(seed)).run(steps = 30)

            shown.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b, "seed $seed: $shown") }
        }
    }

    @Test
    fun `shuffled the order isn't the slides' own every time, nor the same from round to round`() {
        val rounds = (0..20).flatMap { seed ->
            SlideOrder(count = 4, shuffle = true, random = Random(seed)).run(steps = 7).chunked(4)
        }

        assertTrue(rounds.any { it != listOf(0, 1, 2, 3) })
        assertTrue(rounds.toSet().size > 2)
    }

    @Test
    fun `what comes next stays the same until it is shown`() {
        val order = SlideOrder(count = 6, shuffle = true, random = Random(7))
        val first = order.first()

        val prepared = order.next(after = first, failed = emptySet())
        assertEquals(prepared, order.next(after = first, failed = emptySet()))

        order.onShown(prepared!!)
        val after = order.next(after = prepared, failed = emptySet())
        assertNotEquals(prepared, after)
    }

    @Test
    fun `shuffled a slide that gave up is never drawn, also one already planned`() {
        val order = SlideOrder(count = 4, shuffle = true, random = Random(3))
        val first = order.first()
        val planned = order.next(after = first, failed = emptySet())!!

        val instead = order.next(after = first, failed = setOf(planned))
        assertNotEquals(planned, instead)

        val shown = SlideOrder(count = 4, shuffle = true, random = Random(3)).run(steps = 20, failed = setOf(2))
        assertTrue(2 !in shown.drop(1))
    }

    @Test
    fun `shuffled two slides take turns, and one alone stays`() {
        val two = SlideOrder(count = 2, shuffle = true, random = Random(1)).run(steps = 9)
        two.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
        assertEquals(listOf(0, 0, 0), SlideOrder(count = 1, shuffle = true).run(steps = 2))
        assertEquals(1, SlideOrder(count = 3, shuffle = true, random = Random(1)).next(after = 1, failed = setOf(0, 2)))
    }
}
