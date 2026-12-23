package com.onthecrow.wallper.blackhole.physics

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SceneInputTest {

    private val frame = 16_666_667L

    /** A still orbit with the disk tilted 45° on screen, so disk axes and screen axes differ. */
    private fun scene(input: InputParams = InputParams(), elevationDeg: Double = 10.0) = BlackHoleScene(
        BlackHoleParams(
            camera = CameraParams(elevationDeg = elevationDeg, elevationSwingDeg = 0.0, orbitPeriodSec = 0.0, rollDeg = 45.0),
            input = input,
        ),
    )

    private fun BlackHoleScene.run(seconds: Double, from: Long = 0L): Pair<FrameState, Long> {
        var t = from
        var state = frame(t)
        repeat((seconds * 60).toInt()) {
            t += frame
            state = frame(t)
        }
        return state to t
    }

    @Test
    fun `the gyroscope turns the camera along the screen, not the tilted disk`() {
        val pitched = scene()
        val base = pitched.frame(0).pose
        pitched.setGyroTarget(pitchDeg = 3.0, yawDeg = 0.0)
        val up = pitched.run(3.0).first.pose.position - base.position

        val yawed = scene()
        yawed.frame(0)
        yawed.setGyroTarget(pitchDeg = 0.0, yawDeg = 3.0)
        val right = yawed.run(3.0).first.pose.position - base.position

        assertTrue(up dot base.up > 0)
        assertEquals(0.0, (up dot base.right) / up.length, 0.03)
        assertTrue(right dot base.right > 0)
        assertEquals(0.0, (right dot base.up) / right.length, 0.03)
    }

    @Test
    fun `the launcher turns the camera along the screen too`() {
        val scene = scene()
        val base = scene.frame(0).pose
        scene.setLauncherOffset(0f, hasPages = true)
        scene.setLauncherOffset(1f, hasPages = true)
        val moved = scene.run(0.5).first.pose.position - base.position

        assertTrue(moved dot base.right > 0.05 * base.position.length)
        assertEquals(0.0, (moved dot base.up) / moved.length, 0.1)
    }

    @Test
    fun `after a swipe the camera goes back to its place, whatever page is shown`() {
        val scene = scene()
        val base = scene.frame(0).pose.position
        scene.setLauncherOffset(0.25f, hasPages = true)
        scene.setLauncherOffset(0.75f, hasPages = true)

        var last = 0.0
        val (_, turned) = scene.run(0.7)
        var t = turned
        repeat(6) { second ->
            val (state, end) = scene.run(1.0, t)
            t = end
            val away = (state.pose.position - base).length
            // Never past its place, and nearer with every second.
            if (second > 0) assertTrue(away < last)
            last = away
        }
        val (back, _) = scene.run(9.0, t)

        assertEquals(0.0, (back.pose.position - base).length, 1e-3)
        assertFalse(scene.isReturning)
    }

    @Test
    fun `the page the launcher starts on turns nothing, nor does one it was hidden on`() {
        val scene = scene()
        val base = scene.frame(0).pose.position
        scene.setLauncherOffset(1f, hasPages = true)
        assertEquals(base, scene.run(1.0).first.pose.position)

        scene.setLauncherOffset(0f, hasPages = true)
        scene.resetInputs()
        scene.setLauncherOffset(0.5f, hasPages = true)
        assertEquals(base, scene.run(1.0).first.pose.position)

        scene.setLauncherOffset(1f, hasPages = false)
        assertEquals(base, scene.run(1.0).first.pose.position)
    }

    @Test
    fun `the end of the way back needs no active frame rate, but frames it needs`() {
        val scene = scene()
        scene.frame(0)
        scene.setLauncherOffset(0f, hasPages = true)
        scene.setLauncherOffset(0.5f, hasPages = true)

        val (_, end) = scene.run(8.0)

        assertFalse(scene.isActive(end))
        assertTrue(scene.isReturning)
    }

    @Test
    fun `left alone, the camera flies round the hole at the height it is given`() {
        val scene = BlackHoleScene()
        val heights = (0 until 600 step 7).map { scene.frame(it * 1_000_000_000L).elevationDeg }

        heights.forEach { assertEquals(CameraParams().elevationDeg, it, 1e-9) }
    }

    @Test
    fun `the preview's camera goes back once the finger lifts`() {
        val scene = scene()
        val base = scene.frame(0).pose.position
        scene.setOrbitOffset(elevationDeg = 5.0, azimuthDeg = 40.0)
        val (dragged, t) = scene.run(2.0)
        scene.letGoOfOrbit()
        val (halfway, later) = scene.run(0.3, t)
        val (back, _) = scene.run(4.0, later)

        assertTrue((dragged.pose.position - base).length > (halfway.pose.position - base).length)
        assertTrue((halfway.pose.position - base).length > 1)
        assertEquals(0.0, (back.pose.position - base).length, 1e-2)
    }

    @Test
    fun `a turn below the disk stops at the lowest elevation`() {
        val scene = scene(elevationDeg = 2.0)
        scene.frame(0)
        scene.setGyroTarget(pitchDeg = -20.0, yawDeg = 0.0)

        val state = scene.run(3.0).first

        assertEquals(CameraParams().elevationMinDeg, state.elevationDeg, 1e-6)
        assertEquals(1.0, state.pose.forward dot -state.pose.position.normalized(), 1e-9) // still on the hole
    }

    @Test
    fun `the hole recoils against a turn and settles back`() {
        val scene = scene()
        scene.frame(0)
        scene.setGyroTarget(pitchDeg = 2.0, yawDeg = 4.0)

        var t = 0L
        var mostLeft = 0.0
        var mostDown = 0.0
        repeat(30) {
            t += frame
            val state = scene.frame(t)
            mostLeft = minOf(mostLeft, state.recoilX)
            mostDown = minOf(mostDown, state.recoilY)
        }
        val (settled, end) = scene.run(4.0, t)

        assertTrue(mostLeft < -0.01) // turning right, the hole goes left
        assertTrue(mostDown < -0.005) // turning up, it goes down
        assertTrue(abs(settled.recoilX) < 1e-3 && abs(settled.recoilY) < 1e-3)
        assertTrue(!scene.isActive(end + (InputParams().activityHoldSec * 1e9).toLong() + 1))
    }

    @Test
    fun `no recoil at strength 0 or for the preview's drag`() {
        val off = scene(InputParams(recoilStrength = 0.0))
        off.frame(0)
        off.setGyroTarget(pitchDeg = 0.0, yawDeg = 4.0)
        val drag = scene()
        drag.frame(0)
        drag.setOrbitOffset(elevationDeg = 5.0, azimuthDeg = 40.0)

        var t = 0L
        repeat(60) {
            t += frame
            val a = off.frame(t)
            val b = drag.frame(t)
            assertEquals(0.0, a.recoilX, 1e-12)
            assertEquals(0.0, b.recoilX, 1e-12)
            assertEquals(0.0, b.recoilY, 1e-12)
        }
    }

    @Test
    fun `the preview's drag turns the orbit about the disk axis`() {
        val scene = scene()
        scene.frame(0)
        scene.setOrbitOffset(elevationDeg = 5.0, azimuthDeg = 40.0)

        val state = scene.run(3.0).first

        assertEquals(15.0, state.elevationDeg, 1e-3)
        assertEquals(40.0, state.azimuthDeg, 1e-3)
    }
}
