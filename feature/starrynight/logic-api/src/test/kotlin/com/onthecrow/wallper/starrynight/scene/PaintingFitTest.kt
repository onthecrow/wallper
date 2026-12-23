package com.onthecrow.wallper.starrynight.scene

import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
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

        assertEquals(1f, still.height, 1e-5f)
        assertEquals(0.45f, still.width, 1e-5f)
        assertEquals(PaintingCrop().x, still.centerX / PaintingFit.ASPECT, 1e-5f)
        // What the frame of the settings has is on the first page, and there when nothing moves.
        assertEquals(still, first)
        assertEquals(first.width / 4, middle.centerX - first.centerX, 1e-5f)
        assertEquals(first.width / 2, last.centerX - first.centerX, 1e-5f)
        listOf(still, first, middle, last).forEach(::assertCovered)
    }

    @Test
    fun `a screen turned shows the whole width at the height that was chosen`() {
        val first = turned.view(defaults, 0f)

        assertFalse(turned.canMove(defaults.firstPage))
        assertEquals(PaintingFit.ASPECT, first.width, 1e-5f)
        assertEquals(PaintingFit.ASPECT / (2400f / 1080), first.height, 1e-5f)
        assertEquals(PaintingCrop().y, first.centerY, 1e-5f)
        assertEquals(first, turned.view(defaults, 1f))
        assertEquals(0.5f, turned.position(defaults.firstPage))
        assertCovered(first)
        // Nearer, there is more of the width than the screen shows.
        assertTrue(turned.canMove(defaults.firstPage.copy(zoom = 2f)))
    }

    @Test
    fun `any screen, page and crop shows a part of the painting in its own proportions`() {
        val chosen = listOf(
            defaults,
            StarryNightSettings(still = PaintingCrop(-1f, 3f, 0.2f, 400f), firstPage = PaintingCrop(0f, 0f, 9f, -170f), lastPage = PaintingCrop(1f, 1f, 1f, 170f)),
            StarryNightSettings(firstPage = PaintingCrop(0.9f, 0.1f, 2f, 45f), lastPage = PaintingCrop(0.2f, 0.8f, 3f, 90f)),
            StarryNightSettings(firstPage = PaintingCrop(rotation = 30f)),
        )
        for ((width, height) in listOf(1080 to 2400, 1600 to 2560, 2560 to 1600, 1812 to 2176, 1000 to 1000, 400 to 2000)) {
            for (settings in chosen) for (page in listOf(null, -1f, 0f, 0.1f, 0.3f, 0.77f, 1f, 2f)) {
                val view = PaintingFit(width, height).view(settings, page)
                assertCovered(view)
                assertEquals(width.toFloat() / height, view.width / view.height, 1e-3f)
            }
        }
    }

    @Test
    fun `the picture goes from the first page's crop to the last one's, either way`() {
        val settings = StarryNightSettings(firstPage = PaintingCrop(0.7f, 0.5f), lastPage = PaintingCrop(0.3f, 0.5f))

        assertEquals(0.7f, placeOf(phone.view(settings, 0f)), 1e-5f)
        assertEquals(0.6f, placeOf(phone.view(settings, 0.25f)), 1e-5f)
        assertEquals(0.3f, placeOf(phone.view(settings, 1f)), 1e-5f)
        // A picture that stays shows the first one's, unless it has its own.
        assertEquals(0.7f, placeOf(phone.view(settings, null)), 1e-5f)
        assertEquals(0.5f, placeOf(phone.view(settings.copy(still = PaintingCrop(0.5f)), null)), 1e-5f)
    }

    @Test
    fun `on its way it comes nearer evenly and turns the short way round`() {
        val settings = StarryNightSettings(firstPage = PaintingCrop(0.5f, 0.5f, 1f, 170f), lastPage = PaintingCrop(0.5f, 0.5f, 4f, -170f))
        val first = phone.view(settings, 0f)
        val middle = phone.view(settings, 0.5f)
        val last = phone.view(settings, 1f)

        assertEquals(170f, first.rotation, 1e-3f)
        assertEquals(180f, abs(middle.rotation), 1e-3f)
        assertEquals(-170f, last.rotation, 1e-3f)
        assertEquals(first.height / middle.height, middle.height / last.height, 1e-3f)
    }

    @Test
    fun `the last page follows from the first one, as far as the pages take a picture`() {
        val first = PaintingCrop(0.3f, 0.4f, 2f, 90f)
        val settings = defaults.with(PaintingFrame.FIRST_PAGE, first)
        val from = phone.view(settings, 0f)
        val to = phone.view(settings, 1f)

        assertTrue(phone.crop(settings, PaintingFrame.FIRST_PAGE).isNear(first))
        assertEquals(from.copy(centerX = to.centerX, centerY = to.centerY), to)
        // Half the screen's width along its own horizontal, which the turn has made the painting's up and down.
        assertEquals(from.width / 2, hypot(to.centerX - from.centerX, to.centerY - from.centerY), 1e-4f)
        assertEquals(from.centerX, to.centerX, 1e-4f)
    }

    @Test
    fun `where the pages go left, the picture goes as far to the left`() {
        val settings = StarryNightSettings(firstPage = PaintingCrop(0.6f, 0.5f, 2f))
        val first = placeOf(phone.view(settings, 0f, pagesGoLeft = true))

        assertEquals(0.6f, first, 1e-5f)
        assertEquals(placeOf(phone.view(settings, 1f)) - first, first - placeOf(phone.view(settings, 1f, pagesGoLeft = true)), 1e-5f)
        // What was chosen for the last page stays where it was chosen.
        val chosen = settings.copy(lastPage = PaintingCrop(0.7f, 0.5f, 2f))
        assertEquals(phone.view(chosen, 1f), phone.view(chosen, 1f, pagesGoLeft = true))
    }

    @Test
    fun `where the painting ends the way over the pages does too`() {
        val near = phone.at(PaintingCrop(), 0.9f)
        val settings = StarryNightSettings(firstPage = near)
        assertEquals(1f, phone.position(phone.crop(settings, PaintingFrame.LAST_PAGE)), 1e-4f)
        val atTheEdge = StarryNightSettings(firstPage = phone.at(PaintingCrop(), 1f))
        assertTrue(phone.crop(atTheEdge, PaintingFrame.LAST_PAGE).isNear(phone.crop(atTheEdge, PaintingFrame.FIRST_PAGE)))
    }

    @Test
    fun `a position is the way from the painting's left edge to its right one`() {
        assertEquals(0f, edges(phone.view(phone.at(PaintingCrop(), 0f))).left, 1e-5f)
        assertEquals(PaintingFit.ASPECT, edges(phone.view(phone.at(PaintingCrop(), 1f))).right, 1e-5f)
        for (crop in listOf(PaintingCrop(), PaintingCrop(zoom = 2f, rotation = 20f))) {
            for (position in listOf(0f, 0.001f, 0.379f, 0.5f, 0.999f, 1f)) {
                val moved = phone.at(crop, position)
                assertEquals(position, phone.position(moved), 1e-4f)
                assertTrue(moved.copy(x = crop.x).isNear(phone.inside(crop)), "Only across: $moved")
            }
        }
    }

    @Test
    fun `a crop inside stays as it is`() {
        for (crop in listOf(PaintingCrop(0.4f, 0.5f), PaintingCrop(0.4f, 0.55f, 2f, 33f))) assertTrue(phone.inside(crop).isNear(crop))
        // An upright phone shows all of the height: there is only one place for its middle.
        assertEquals(0.5f, phone.inside(PaintingCrop()).y, 1e-6f)
    }

    @Test
    fun `the corners of a turned part are where the screen has them`() {
        // The painting turned a quarter clockwise: its left edge is on the screen's top.
        val view = PaintingView(centerX = 0.6f, centerY = 0.5f, width = 0.2f, height = 0.4f, rotation = 90f)

        assertEquals(0.4f, view.corner.first, 1e-6f)
        assertEquals(0.6f, view.corner.second, 1e-6f)
        assertEquals(0f, view.across.first, 1e-6f)
        assertEquals(-0.2f, view.across.second, 1e-6f)
        assertEquals(0.4f, view.down.first, 1e-6f)
        assertEquals(0f, view.down.second, 1e-6f)
    }

    @Test
    fun `the proportions are the painting's own`() {
        val data = File("../logic-impl/src/main/assets/starry-night/painting.json").readText()
        assertEquals(PaintingFit.ASPECT, Regex("\"aspect\": ([0-9.]+)").find(data)!!.groupValues[1].toFloat())
    }

    /** What is under the middle of the screen, in widths of the painting. */
    private fun placeOf(view: PaintingView) = view.centerX / PaintingFit.ASPECT

    private fun assertCovered(view: PaintingView) = with(edges(view)) {
        assertTrue(left >= -1e-4f && top >= -1e-4f && right <= PaintingFit.ASPECT + 1e-4f && bottom <= 1 + 1e-4f, "$view")
    }

    /** How far to every side the part of the painting reaches. */
    private fun edges(view: PaintingView): Edges {
        val halfWidth = (abs(view.across.first) + abs(view.down.first)) / 2
        val halfHeight = (abs(view.across.second) + abs(view.down.second)) / 2
        return Edges(view.centerX - halfWidth, view.centerY - halfHeight, view.centerX + halfWidth, view.centerY + halfHeight)
    }

    private class Edges(val left: Float, val top: Float, val right: Float, val bottom: Float)
}
