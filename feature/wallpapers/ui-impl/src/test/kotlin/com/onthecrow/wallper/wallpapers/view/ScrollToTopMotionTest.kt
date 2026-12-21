package com.onthecrow.wallper.wallpapers.view

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScrollToTopMotionTest {

    private val viewport = 2000f
    private val frame = 1 / 60f

    @Test
    fun `the rows above are taken to be like those on screen`() {
        // Six cards in three rows of 500 on screen, twelve cards above, the first row 100 scrolled off.
        assertEquals(3100f, ScrollToTopMotion.distance(firstIndex = 12, firstOffset = 100, items = 6, rows = 3, height = 1500))
        // One item above is still a row above: the guess is never nothing.
        assertTrue(ScrollToTopMotion.distance(firstIndex = 1, firstOffset = 0, items = 6, rows = 3, height = 1500) > 0f)
        assertEquals(40f, ScrollToTopMotion.distance(firstIndex = 3, firstOffset = 40, items = 0, rows = 0, height = 0))
    }

    @Test
    fun `it starts softly and gets to its top speed`() {
        val first = ScrollToTopMotion.speed(remaining = 50_000f, previous = 0f, seconds = frame, viewport = viewport)
        assertTrue(first < viewport * 2)

        var speed = 0f
        repeat(30) { speed = ScrollToTopMotion.speed(50_000f, speed, frame, viewport) }
        assertEquals(viewport * 7, speed)
    }

    @Test
    fun `it reaches the top in one move, slowing all the way and never standing`() {
        var remaining = 20_000f
        var speed = 0f
        var frames = 0
        var slowing = false
        while (remaining >= 0.5f) {
            val next = ScrollToTopMotion.speed(remaining, speed, frame, viewport)
            assertTrue(next > 0f)
            // Once it slows it goes on slowing.
            if (slowing) assertTrue(next <= speed)
            if (next < speed) slowing = true
            speed = next
            remaining -= minOf(speed * frame, remaining)
            frames++
            assertTrue(frames < 600, "never got there")
        }
        // The last frames are slow: it comes to rest.
        assertTrue(speed < viewport * 0.5f)
    }
}
