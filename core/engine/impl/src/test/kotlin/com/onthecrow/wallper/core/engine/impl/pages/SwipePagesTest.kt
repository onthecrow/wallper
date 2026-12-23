package com.onthecrow.wallper.core.engine.impl.pages

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwipePagesTest {

    private val pages = SwipePages(slop = 20f, flickSpeed = 1000f, startsAtRight = false)

    /** A finger that goes [byX] and [byY] in [ms], ten moves on the way; when it lifted, and which way it turned. */
    private fun SwipePages.swipe(byX: Float, startMs: Long, ms: Long = 100, byY: Float = 0f): Pair<Long, Int> {
        onDown(500f, 1000f, startMs)
        for (i in 1..10) onMove(500f + byX * i / 10, 1000f + byY * i / 10, startMs + ms * i / 10, WIDTH)
        return startMs + ms to onUp(500f + byX, startMs + ms)
    }

    @Test
    fun `the pages go with the finger without a jump at the start`() {
        pages.onDown(800f, 1000f, 0)
        assertFalse(pages.onMove(790f, 1000f, 16, WIDTH))
        assertTrue(pages.onMove(770f, 1000f, 32, WIDTH))
        assertEquals(0f, pages.positionAt(32))

        pages.onMove(270f, 1000f, 48, WIDTH)
        assertEquals(0.5f, pages.positionAt(48), 0.001f)
    }

    @Test
    fun `a flick turns one page and the picture stays on it`() {
        val (lifted, turn) = pages.swipe(byX = -200f, startMs = 0)

        assertEquals(1, turn)
        assertTrue(pages.isSettling(lifted))
        assertFalse(pages.isSettling(lifted + 1000))
        assertEquals(1f, pages.positionAt(lifted + 1000))
    }

    @Test
    fun `a slow finger turns the page only from far enough`() {
        val (lifted, turn) = pages.swipe(byX = -300f, startMs = 0, ms = 1500)
        assertEquals(0, turn)
        assertEquals(0f, pages.positionAt(lifted + 1000))

        assertEquals(1, pages.swipe(byX = -500f, startMs = 5000, ms = 1500).second)
        assertEquals(1f, pages.positionAt(9000))
    }

    @Test
    fun `a flick back from far away returns the page`() {
        pages.onDown(900f, 1000f, 0)
        for (i in 1..10) pages.onMove(900f - 60f * i, 1000f, 30L * i, WIDTH)
        for (i in 1..5) pages.onMove(300f + 40f * i, 1000f, 300 + 20L * i, WIDTH)

        assertEquals(0, pages.onUp(500f, 400))
        assertEquals(0f, pages.positionAt(2000))
    }

    @Test
    fun `on its way to the page the picture never turns back or goes past it`() {
        for (byX in listOf(-900f, -400f, -150f)) {
            val fresh = SwipePages(slop = 20f, flickSpeed = 1000f, startsAtRight = false)
            val (lifted, _) = fresh.swipe(byX = byX, startMs = 0, ms = 60)
            val way = (0L..800L step 16).map { fresh.positionAt(lifted + it) }

            way.zipWithNext { a, b -> assertTrue(b >= a - 0.0001f, "$byX: $way") }
            assertTrue(way.all { it <= 1f }, "$byX: $way")
            // The last step of the way is no jump either.
            way.zipWithNext { a, b -> assertTrue(b - a < 0.35f, "$byX: $way") }
            assertTrue(1f - fresh.positionAt(lifted + 699) < 0.01f)
        }
    }

    @Test
    fun `quick flicks in a row turn a page each`() {
        pages.swipe(byX = -300f, startMs = 0)
        pages.swipe(byX = -300f, startMs = 200)

        assertEquals(2f, pages.positionAt(3000))
    }

    @Test
    fun `past the ends nothing moves, and the first page puts the guess right`() {
        repeat(6) { pages.swipe(byX = -300f, startMs = it * 2000L) }
        assertEquals(SwipePages.LAST_PAGE.toFloat(), pages.positionAt(20_000))

        repeat(6) { pages.swipe(byX = 300f, startMs = 30_000 + it * 2000L) }
        assertEquals(0f, pages.positionAt(50_000))
    }

    @Test
    fun `swipes up and down and a finger that was held move nothing`() {
        assertEquals(0, pages.swipe(byX = -200f, byY = -600f, startMs = 0).second)
        assertEquals(0f, pages.positionAt(1000))

        pages.onDown(800f, 1000f, 2000)
        assertFalse(pages.onMove(300f, 1000f, 2900, WIDTH))
        assertEquals(0, pages.onUp(300f, 3000))
        assertEquals(0f, pages.positionAt(4000))
    }

    @Test
    fun `a cancelled drag goes back`() {
        pages.onDown(800f, 1000f, 0)
        pages.onMove(770f, 1000f, 16, WIDTH)
        pages.onMove(200f, 1000f, 32, WIDTH)
        pages.onCancel(48)

        assertTrue(pages.positionAt(48) > 0.5f)
        assertEquals(0f, pages.positionAt(2000))
    }

    @Test
    fun `where the text goes from the right the first page is the rightmost`() {
        val fromRight = SwipePages(slop = 20f, flickSpeed = 1000f, startsAtRight = true)
        assertEquals(SwipePages.LAST_PAGE.toFloat(), fromRight.positionAt(0))

        fromRight.swipe(byX = 300f, startMs = 0)
        assertEquals(SwipePages.LAST_PAGE - 1f, fromRight.positionAt(2000))
    }

    private companion object {
        const val WIDTH = 1000
    }
}
