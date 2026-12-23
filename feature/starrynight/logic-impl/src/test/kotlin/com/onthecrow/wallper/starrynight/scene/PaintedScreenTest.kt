package com.onthecrow.wallper.starrynight.scene

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaintedScreenTest {

    private val screen = PaintedScreen(width = 1080, height = 2400, spare = 129)
    private val view = PaintingView(centerX = 0.6f, centerY = 0.5f, width = 0.45f, height = 1f)

    @Test
    fun `a picture that stays is painted pixel for pixel`() {
        assertEquals(PaintedPart(view, 1080, 2400), screen.ahead(view, before = null))
        assertEquals(PaintedPart(view, 1080, 2400), screen.ahead(view, before = view))
        // What is left of a sum of floats is no way to go.
        assertEquals(1080, screen.ahead(view, before = view.copy(centerX = view.centerX + 1e-7f)).width)
        assertTrue(screen.isIn(screen.exactly(view), view))
    }

    @Test
    fun `while it moves the frames until the next painting are in what is painted`() {
        val zooming = view.copy(centerY = 0.45f, width = 0.36f, height = 0.8f)
        val turned = view.copy(width = 0.3f, height = 0.6667f, rotation = 30f)
        val steps = listOf<(PaintingView) -> PaintingView>(
            { it.copy(centerX = it.centerX + 0.004f) },
            { it.copy(centerX = it.centerX - 0.004f) },
            { it.copy(centerY = it.centerY - 0.005f) },
            { it.copy(centerX = it.centerX - 0.002f, centerY = it.centerY + 0.002f, width = it.width * 1.003f, height = it.height * 1.003f) },
            { it.copy(centerX = it.centerX + 0.001f, rotation = it.rotation + 0.2f) },
        )
        for (start in listOf(view, zooming, turned)) for (step in steps) {
            var now = step(start)
            val part = screen.ahead(now, before = start)
            repeat(3) {
                assertTrue(screen.isIn(part, now), "$start, frame $it")
                now = step(now)
            }
        }
    }

    @Test
    fun `what is painted has the screen's own pixels`() {
        val start = view.copy(rotation = -20f, width = 0.36f, height = 0.8f)
        val now = start.copy(centerX = 0.603f, centerY = 0.502f)
        val part = screen.ahead(now, before = start)
        assertTrue(part.width > 1080 && part.width <= 1080 + 129, "${part.width}")
        val (across, down) = part.view.placeOf(now.corner.first, now.corner.second)
        for (pixels in listOf(across * part.width, down * part.height)) assertEquals(pixels, Math.round(pixels).toFloat(), 0.01f)
        assertEquals(now.height / 2400, part.view.height / part.height, 1e-7f)
        assertEquals(now.width / 1080, part.view.width / part.width, 1e-7f)
    }

    @Test
    fun `there is no more of it than there is room for, however far it goes`() {
        for (before in listOf(view.copy(centerX = 0.3f), view.copy(centerY = 0.9f), view.copy(width = 0.2f, height = 0.444f), view.copy(rotation = 80f))) {
            val part = screen.ahead(view, before)
            assertTrue(part.width in 1080..1080 + 129 && part.height in 2400..2400 + 129, "$before: ${part.width} x ${part.height}")
            assertTrue(screen.isIn(part, view), "$before")
        }
        assertEquals(1080, screen.copy(spare = 0).ahead(view, before = view.copy(centerX = 0.3f)).width)
    }

    @Test
    fun `another place, or one much nearer, isn't in what is painted`() {
        val part = screen.exactly(view)
        assertFalse(screen.isIn(part, view.copy(centerX = 0.602f)))
        assertFalse(screen.isIn(part, view.copy(width = 0.4f, height = 0.4f / 0.45f)))
        assertTrue(screen.isIn(part, view.copy(width = 0.45f * 0.99f, height = 0.99f)))
    }

    @Test
    fun `a place on the painting is where the screen shows it`() {
        val turned = view.copy(rotation = 25f)
        val expected = listOf(Pair(0f, 0f), Pair(1f, 0f), Pair(0f, 1f), Pair(1f, 1f))
        turned.corners().map { (x, y) -> turned.placeOf(x, y) }.zip(expected).forEach { (place, corner) ->
            assertTrue(abs(place.first - corner.first) < 1e-5f && abs(place.second - corner.second) < 1e-5f, "$place, not $corner")
        }
    }
}
