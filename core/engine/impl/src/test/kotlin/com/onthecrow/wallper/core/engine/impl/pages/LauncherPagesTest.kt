package com.onthecrow.wallper.core.engine.impl.pages

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LauncherPagesTest {

    private val pages = LauncherPages(slop = 20f, flickSpeed = 1000f, startsAtRight = false)
    private var now = 0L

    /** A flick, after which everything settles; [launcher] is told how much of the way is done, as a launcher is. */
    private fun flick(toTheRight: Boolean, launcher: (Float) -> Unit = {}) {
        val byX = if (toTheRight) -400f else 400f
        pages.onDown(500f, 1000f, now)
        for (i in 1..10) {
            now += 10
            pages.onMove(500f + byX * i / 10, 1000f, now, WIDTH)
            launcher(i / 20f)
        }
        pages.onUp(500f + byX, now)
        for (i in 1..10) {
            now += 30
            launcher(0.5f + i / 20f)
        }
        now += 2000
    }

    /** A launcher with [step] that goes from the page at [from] to the next one, or the one before. */
    private fun answered(from: Float, step: Float, toTheRight: Boolean) = flick(toTheRight) { way ->
        pages.onOffset(from + (if (toTheRight) way else -way) * step, step, now)
    }

    private fun offset() = pages.at(now).offset

    @Test
    fun `a launcher that sends nothing is followed by the finger from the first swipe`() {
        // What Android gives the wallpaper on its own.
        pages.onOffset(0f, -1f, now)
        assertEquals(PageOffset(0f, 1f / 3), pages.at(now))

        flick(toTheRight = true)
        assertEquals(1f / 3, offset())
        flick(toTheRight = false)
        assertEquals(0f, offset())
    }

    @Test
    fun `one fixed offset, as One UI Home sends, is no answer`() {
        pages.onOffset(0.5f, -1f, now)
        assertTrue(pages.isSilent)
        assertEquals(0f, offset())

        flick(toTheRight = true)
        assertEquals(1f / 3, offset())
        // The launcher restarted while nobody swiped.
        now += 5000
        pages.onOffset(0f, -1f, now)
        assertTrue(pages.isSilent)
        assertEquals(1f / 3, offset())
    }

    @Test
    fun `a launcher that speaks is believed, whatever the finger does`() {
        pages.onOffset(0f, 0.5f, now)
        answered(from = 0f, step = 0.5f, toTheRight = true)
        assertEquals(PageOffset(0.5f, 0.5f), pages.at(now))
        answered(from = 0.5f, step = 0.5f, toTheRight = true)

        // On its last page there is nothing to answer with.
        repeat(10) { flick(toTheRight = true) }
        assertFalse(pages.isSilent)
        assertEquals(1f, offset())
    }

    @Test
    fun `a launcher with one page is believed too`() {
        pages.onOffset(0f, Float.POSITIVE_INFINITY, now)
        repeat(10) { flick(toTheRight = it % 2 == 0) }

        assertFalse(pages.isSilent)
        assertEquals(0f, offset())
    }

    @Test
    fun `a launcher that moves the offset without a step is believed from its first swipe`() {
        pages.onOffset(0f, -1f, now)
        answered(from = 0f, step = 0.25f, toTheRight = true)
        // What it sent had no step.
        pages.onOffset(0.25f, -1f, now)

        assertFalse(pages.isSilent)
        assertEquals(PageOffset(0.25f, 1f), pages.at(now))
    }

    @Test
    fun `a launcher that moves the offset only once the page has settled is believed`() {
        pages.onOffset(0f, -1f, now)
        flick(toTheRight = true) { way -> if (way == 1f) pages.onOffset(0.5f, -1f, now) }

        assertFalse(pages.isSilent)
        assertEquals(0.5f, offset())
    }

    @Test
    fun `after a change to a silent launcher the finger takes over from where the picture is`() {
        pages.onOffset(0f, 0.5f, now)
        answered(from = 0f, step = 0.5f, toTheRight = true)

        // The system goes on with the last launcher's offset and step.
        repeat(LauncherPages.MAX_MISSES) {
            flick(toTheRight = it % 2 == 0)
            assertFalse(pages.isSilent)
            assertEquals(0.5f, offset())
        }
        pages.onDown(500f, 1000f, now)
        pages.onMove(470f, 1000f, now + 10, WIDTH)
        assertTrue(pages.isSilent)
        assertEquals(0.5f, pages.at(now + 10).offset)
        pages.onMove(170f, 1000f, now + 20, WIDTH)
        assertEquals(0.6f, pages.at(now + 20).offset, 0.001f)
    }

    @Test
    fun `a silent launcher that begins to speak is believed at once`() {
        pages.onOffset(0f, 0.5f, now)
        repeat(LauncherPages.MAX_MISSES + 1) { flick(toTheRight = true) }
        assertTrue(pages.isSilent)

        answered(from = 0f, step = 0.5f, toTheRight = true)
        assertFalse(pages.isSilent)
        assertEquals(0.5f, offset())
    }

    @Test
    fun `under the drawer and the recents nothing is swiped and nothing missed`() {
        pages.onOffset(0f, 0.5f, now)
        pages.onZoom(1f, now)
        repeat(10) { flick(toTheRight = true) }
        pages.onZoom(0f, now)
        assertFalse(pages.isSilent)

        val silent = LauncherPages(slop = 20f, flickSpeed = 1000f, startsAtRight = false)
        silent.onZoom(1f, 0)
        silent.onDown(500f, 1000f, 0)
        silent.onMove(100f, 1000f, 50, WIDTH)
        silent.onUp(100f, 60)
        assertEquals(0f, silent.at(2000).offset)
    }

    @Test
    fun `only a picture on its way asks for frames`() {
        pages.onOffset(0f, -1f, now)
        assertFalse(pages.isSettling(now))
        pages.onDown(500f, 1000f, now)
        pages.onMove(400f, 1000f, now + 10, WIDTH)
        pages.onMove(200f, 1000f, now + 20, WIDTH)
        // Each move of the finger brings its own.
        assertFalse(pages.isSettling(now + 20))
        pages.onUp(100f, now + 30)

        assertTrue(pages.isSettling(now + 30))
        assertFalse(pages.isSettling(now + 2000))
    }

    private companion object {
        const val WIDTH = 1000
    }
}
