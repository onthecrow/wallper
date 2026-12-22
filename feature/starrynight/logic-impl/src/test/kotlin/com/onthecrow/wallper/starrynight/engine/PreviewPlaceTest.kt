package com.onthecrow.wallper.starrynight.engine

import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PreviewPlaceTest {

    private val chosen = StarryNightSettings(stillPlace = 0.7f, firstPagePlace = 0.3f, lastPagePlace = 0.5f)

    @Test
    fun `a picture shows the place the wallpaper has, halfway over the pages when it moves with them`() {
        assertEquals(0.7f, placeOf(PreviewPlace.of(chosen, movesWithPages = false)), 1e-5f)
        assertEquals(0.4f, placeOf(PreviewPlace.of(chosen, movesWithPages = true)), 1e-5f)
    }

    @Test
    fun `what the picture doesn't show makes no new one`() {
        val still = PreviewPlace.of(chosen, movesWithPages = false)
        assertEquals(still, PreviewPlace.of(chosen.copy(firstPagePlace = 0.2f), movesWithPages = false))
        assertNotEquals(still, PreviewPlace.of(chosen.copy(stillPlace = 0.2f), movesWithPages = false))

        val moving = PreviewPlace.of(chosen, movesWithPages = true)
        assertEquals(moving, PreviewPlace.of(chosen.copy(stillPlace = 0.2f), movesWithPages = true))
        assertNotEquals(moving, PreviewPlace.of(chosen.copy(lastPagePlace = 0.2f), movesWithPages = true))
    }

    @Test
    fun `the picture that comes with the app is for the places nobody chose`() {
        assertTrue(PreviewPlace.of(StarryNightSettings(), movesWithPages = false).isDefault)
        assertTrue(PreviewPlace.of(StarryNightSettings(), movesWithPages = true).isDefault)
        assertTrue(PreviewPlace.of(StarryNightSettings(lastPagePlace = 0.5f), movesWithPages = false).isDefault)
        assertFalse(PreviewPlace.of(chosen, movesWithPages = false).isDefault)
        assertFalse(PreviewPlace.of(chosen, movesWithPages = true).isDefault)
    }

    /** What is under the middle of a phone's screen, in widths of the painting. */
    private fun placeOf(place: PreviewPlace): Float {
        val frame = place.put(StarryNightFrame.at(0))
        val view = PaintingFit(1080, 2400).view(frame.settings, frame.pageOffset)
        return (view.x + view.width / 2) / PaintingFit.ASPECT
    }
}
