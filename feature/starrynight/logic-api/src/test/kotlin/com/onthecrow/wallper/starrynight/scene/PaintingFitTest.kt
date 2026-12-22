package com.onthecrow.wallper.starrynight.scene

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaintingFitTest {

    private val phone = PaintingFit(1080, 2400)
    private val turned = PaintingFit(2400, 1080)
    private val defaults = StarryNightSettings()

    @Test
    fun `an upright screen shows the whole height and travels over the pages`() {
        val still = phone.view(defaults, pageOffset = null)
        val first = phone.view(defaults, 0f)
        val middle = phone.view(defaults, 0.5f)
        val last = phone.view(defaults, 1f)

        assertEquals(1f, still.height, 1e-6f)
        assertEquals(0.45f, still.width, 1e-6f)
        assertEquals(StarryNightSettings.DEFAULT_PLACE, placeOf(still), 1e-5f)
        assertEquals(still.x, middle.x, 1e-5f)
        assertEquals(middle.width / 2, last.x - first.x, 1e-5f)
        listOf(still, first, middle, last).forEach(::assertInside)
    }

    @Test
    fun `a screen turned shows the whole width and stays where it is`() {
        val first = turned.view(defaults, 0f)

        assertFalse(turned.canMove)
        assertEquals(PaintingFit.ASPECT, first.width, 1e-5f)
        assertEquals(PaintingFit.ASPECT / (2400f / 1080), first.height, 1e-5f)
        assertEquals(first, turned.view(defaults, 1f))
        assertEquals(first, turned.view(StarryNightSettings(stillPlace = 0.9f), null))
        assertEquals(0.5f, turned.position(defaults, PaintingFrame.STILL))
        assertInside(first)
    }

    @Test
    fun `any screen, page and place shows a part of the painting in its own proportions`() {
        val chosen = listOf(defaults, StarryNightSettings(-1f, 0f, 1f), StarryNightSettings(2f, 0.9f, 0.1f))
        for ((width, height) in listOf(1080 to 2400, 1600 to 2560, 2560 to 1600, 1812 to 2176, 1000 to 1000, 400 to 2000)) {
            for (settings in chosen) for (page in listOf(null, -1f, 0f, 0.3f, 1f, 2f)) {
                val view = PaintingFit(width, height).view(settings, page)
                assertInside(view)
                assertEquals(width.toFloat() / height, view.width / view.height, 1e-3f)
            }
        }
    }

    @Test
    fun `the picture goes from the first page's place to the last one's, either way`() {
        val settings = StarryNightSettings(firstPagePlace = 0.7f, lastPagePlace = 0.3f)

        assertEquals(0.7f, placeOf(phone.view(settings, 0f)), 1e-5f)
        assertEquals(0.6f, placeOf(phone.view(settings, 0.25f)), 1e-5f)
        assertEquals(0.3f, placeOf(phone.view(settings, 1f)), 1e-5f)
        // The place for a picture that stays is another one.
        assertEquals(StarryNightSettings.DEFAULT_PLACE, placeOf(phone.view(settings, null)), 1e-5f)
    }

    @Test
    fun `one end chosen leaves the other where it was`() {
        val settings = defaults.with(PaintingFrame.FIRST_PAGE, 0.2f)

        assertEquals(0.2f, placeOf(phone.view(settings, 0f)), 1e-5f)
        assertEquals(phone.view(defaults, 1f), phone.view(settings, 1f))
    }

    @Test
    fun `a position is the way from the painting's left edge to its right one`() {
        assertEquals(0f, phone.view(0f).x)
        assertEquals(PaintingFit.ASPECT, phone.view(1f).let { it.x + it.width }, 1e-5f)
        for (frame in PaintingFrame.entries) for (position in listOf(0f, 0.001f, 0.379f, 0.5f, 0.999f, 1f)) {
            val settings = defaults.with(frame, phone.placeAt(position))
            assertEquals(position, phone.position(settings, frame), 1e-5f)
        }
        assertEquals(phone.view(defaults, 0f).x, phone.view(phone.position(defaults, PaintingFrame.FIRST_PAGE)).x, 1e-5f)
    }

    @Test
    fun `the painting goes with the finger`() {
        val from = phone.view(0.3f)
        val to = phone.view(0.3f + phone.way(270f, screenWidth = 1080))
        // A quarter of the screen.
        assertEquals(phone.width / 4, to.x - from.x, 1e-5f)
        assertEquals(0f, turned.way(270f, screenWidth = 2400))
    }

    @Test
    fun `a part grown contains the part moved a little`() {
        val view = phone.view(defaults, null)
        val grown = view.grown(0.06f)

        assertTrue(grown.contains(view.copy(x = view.x + 0.05f)))
        assertFalse(grown.contains(view.copy(x = view.x + 0.07f)))
    }

    @Test
    fun `the proportions are the painting's own`() {
        val data = File("../logic-impl/src/main/assets/starry-night/painting.json").readText()
        assertEquals(PaintingFit.ASPECT, Regex("\"aspect\": ([0-9.]+)").find(data)!!.groupValues[1].toFloat())
    }

    /** What is under the middle of the screen, in widths of the painting. */
    private fun placeOf(view: PaintingView) = (view.x + view.width / 2) / PaintingFit.ASPECT

    private fun assertInside(view: PaintingView) =
        assertTrue(PaintingView(0f, 0f, PaintingFit.ASPECT, 1f).grown(1e-5f).contains(view), "$view")
}
