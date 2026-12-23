package com.onthecrow.wallper.starrynight.scene

import com.onthecrow.wallper.core.engine.VsyncPacing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StarryNightSceneTest {

    @Test
    fun `the painting moves by the time between frames`() {
        val scene = StarryNightScene()
        assertEquals(0f, scene.frame(5 * SECOND).seconds)
        assertEquals(0.05f, scene.frame(5 * SECOND + 50 * MS).seconds, 1e-5f)
    }

    @Test
    fun `after a pause it goes on from where it was`() {
        val scene = StarryNightScene()
        scene.frame(0)
        scene.frame(40 * MS)
        assertEquals(0.14f, scene.frame(3600 * SECOND).seconds, 1e-5f)
        // A clock that goes back moves nothing.
        assertEquals(0.14f, scene.frame(0).seconds, 1e-5f)
    }

    @Test
    fun `a frame that waits shows the moment before it, and the next one makes up for its time`() {
        val scene = StarryNightScene()
        scene.frame(0)
        scene.frame(50 * MS)
        scene.pageOffset = 0.5f
        val waiting = scene.frame(67 * MS, waits = true)
        assertEquals(0.05f, waiting.seconds, 1e-5f)
        assertEquals(0.5f, waiting.pageOffset)
        assertEquals(0.1f, scene.frame(100 * MS).seconds, 1e-5f)
    }

    @Test
    fun `a still picture keeps its strokes and its light but goes with the pages`() {
        val scene = StarryNightScene()
        scene.frame(0)
        scene.light.onUp(9.81f, 0f, 0f, 0)
        scene.pageOffset = 0.8f
        scene.settings = StarryNightSettings(lastPage = PaintingCrop(0.7f))
        val frame = scene.frame(40 * MS, moves = false)
        assertEquals(StarryNightFrame(seconds = 0f, settings = scene.settings, pageOffset = 0.8f), frame)
        // The time that stood still isn't made up for.
        assertEquals(0.04f, scene.frame(80 * MS).seconds, 1e-5f)
    }

    @Test
    fun `the time starts over after its loop and stays exact until then`() {
        val loop = StarryNightFrame.LOOP_SECONDS * SECOND
        assertEquals(0f, StarryNightFrame.at(loop).seconds)
        assertEquals(1.5f, StarryNightFrame.at(1000 * loop + 1500 * MS).seconds)
        val step = StarryNightFrame.at(loop - 10 * MS).seconds - StarryNightFrame.at(loop - 50 * MS).seconds
        assertEquals(0.04f, step, 1e-3f)
    }

    @Test
    fun `frames cost what the moment needs`() {
        for (savesBattery in listOf(false, true)) {
            assertEquals(24, fps(savesBattery = savesBattery))
            assertEquals(60, fps(isSwiped = true, savesBattery = savesBattery, heat = Heat.WARM))
            assertEquals(15, fps(savesBattery = savesBattery, heat = Heat.WARM))
        }
    }

    @Test
    fun `with «Save battery» the picture stands still in Battery Saver and on a hot phone`() {
        assertEquals(VsyncPacing.STILL, fps(savesBattery = true, inBatterySaver = true))
        assertTrue(fps(isSwiped = true, savesBattery = true, inBatterySaver = true) in 1..30)
        assertEquals(VsyncPacing.STILL, fps(isSwiped = true, savesBattery = true, heat = Heat.HOT))
    }

    @Test
    fun `without «Save battery» nothing stops the picture`() {
        assertEquals(24, fps(inBatterySaver = true))
        assertEquals(60, fps(isSwiped = true, inBatterySaver = true))
        assertEquals(15, fps(inBatterySaver = true, heat = Heat.HOT))
        assertTrue(fps(isSwiped = true, heat = Heat.HOT) in 1..30)
    }

    private fun fps(
        isSwiped: Boolean = false,
        savesBattery: Boolean = false,
        inBatterySaver: Boolean = false,
        heat: Heat = Heat.NONE,
    ) = PaintingPace.fps(isSwiped, savesBattery, inBatterySaver, heat)

    private companion object {
        const val MS = 1_000_000L
        const val SECOND = 1000 * MS
    }
}
