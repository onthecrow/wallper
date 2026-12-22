package com.onthecrow.wallper.starrynight.scene

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TiltLightTest {

    @Test
    fun `held halfway up the light is where it is without a sensor`() {
        val light = settled(0f, HALF, HALF)

        assertEquals(TiltLight.RESTING_X, light.x, 0.01f)
        assertEquals(TiltLight.RESTING_Y, light.y, 0.01f)
    }

    @Test
    fun `the light stays above in the room as the phone tilts`() {
        // The left edge raised: up is towards the screen's left.
        assertTrue(settled(-0.3f, 0.6f, 0.7f).x < TiltLight.RESTING_X)
        assertTrue(settled(0.3f, 0.6f, 0.7f).x > TiltLight.RESTING_X)
        // Laid flat, it comes from straight above the screen.
        assertEquals(0f, settled(0f, 0f, 9.81f).y, 0.01f)
    }

    @Test
    fun `a phone turned with its screen has the same light`() {
        val upright = settled(0.2f, 0.6f, 0.7f)
        // The same tilt of the screen, the device turned under it.
        for (turned in listOf(settled(-0.6f, 0.2f, 0.7f, 90), settled(-0.2f, -0.6f, 0.7f, 180), settled(0.6f, -0.2f, 0.7f, 270))) {
            assertEquals(upright.x, turned.x, 1e-4f)
            assertEquals(upright.y, turned.y, 1e-4f)
        }
    }

    @Test
    fun `it follows smoothly and only so far`() {
        val light = TiltLight()
        light.onUp(9.81f, 0f, 0f, 0)
        light.advance(1 / 24f)
        assertTrue(light.x > TiltLight.RESTING_X && light.x < TiltLight.RESTING_X + 0.3f)
        repeat(500) { light.advance(1 / 24f) }
        assertEquals(1.15f, light.x, 0.01f)
    }

    @Test
    fun `no reading leaves it where it is`() {
        val light = settled(0f, 0f, 0f)
        assertEquals(TiltLight.RESTING_X, light.x)
        assertEquals(TiltLight.RESTING_Y, light.y)
    }

    private fun settled(x: Float, y: Float, z: Float, rotation: Int = 0) = TiltLight().apply {
        onUp(x, y, z, rotation)
        repeat(500) { advance(1 / 24f) }
    }

    private companion object {
        val HALF = sqrt(0.5f)
    }
}
