package com.onthecrow.wallper.starrynight.engine

import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PreviewPlaceTest {

    private val chosen = StarryNightSettings(firstPage = PaintingCrop(0.3f), lastPage = PaintingCrop(0.5f), still = PaintingCrop(0.7f))

    @Test
    fun `a picture shows what the wallpaper does, on the first page when it moves with them`() {
        assertEquals(0.7f, placeOf(PreviewPlace.of(chosen, movesWithPages = false)), 1e-5f)
        assertEquals(0.3f, placeOf(PreviewPlace.of(chosen, movesWithPages = true)), 1e-5f)
    }

    @Test
    fun `what the user puts in the frame is in the picture either way`() {
        val settings = StarryNightSettings(firstPage = PaintingCrop(0.6f))
        val moving = PreviewPlace.of(settings, movesWithPages = true)
        assertEquals(0.6f, placeOf(moving), 1e-5f)
        assertEquals(moving, PreviewPlace.of(settings, movesWithPages = false))
    }

    @Test
    fun `what the picture doesn't show makes no new one`() {
        val still = PreviewPlace.of(chosen, movesWithPages = false)
        assertEquals(still, PreviewPlace.of(chosen.copy(firstPage = PaintingCrop(0.2f)), movesWithPages = false))
        assertNotEquals(still, PreviewPlace.of(chosen.copy(still = PaintingCrop(0.2f)), movesWithPages = false))

        val moving = PreviewPlace.of(chosen, movesWithPages = true)
        assertEquals(moving, PreviewPlace.of(chosen.copy(still = null, lastPage = null), movesWithPages = true))
        // The lists show their pictures without a tint.
        assertEquals(moving, PreviewPlace.of(chosen.copy(tintArgb = 0x4C000000), movesWithPages = true))
        assertEquals(moving, PreviewPlace.of(chosen.copy(speedups = PaintingSpeedups(paintsSmaller = true)), movesWithPages = true))
    }

    @Test
    fun `the picture that comes with the app is for the place nobody chose`() {
        for (moves in listOf(false, true)) {
            assertTrue(PreviewPlace.of(StarryNightSettings(lastPage = PaintingCrop(0.5f)), moves).isDefault)
            assertFalse(PreviewPlace.of(chosen, moves).isDefault)
        }
    }

    /** What is under the middle of a phone's screen, in widths of the painting. */
    private fun placeOf(place: PreviewPlace): Float {
        val frame = place.put(StarryNightFrame.at(0))
        val view = PaintingFit(1080, 2400).view(frame.settings, frame.pageOffset)
        return view.centerX / PaintingFit.ASPECT
    }
}
