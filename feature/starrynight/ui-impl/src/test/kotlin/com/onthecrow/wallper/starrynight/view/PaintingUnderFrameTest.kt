package com.onthecrow.wallper.starrynight.view

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaintingUnderFrameTest {

    private val fit = PaintingFit(0.45f)
    private val screen = Rect(left = 300f, top = 100f, right = 750f, bottom = 1100f)
    private val crops = listOf(
        PaintingCrop(0.423f, 0.5f),
        PaintingCrop(0.6f, 0.4f, 2f, 0f),
        PaintingCrop(0.5f, 0.5f, 1.8f, 37f),
        PaintingCrop(0.4f, 0.6f, 3.9f, -120f),
    )

    @Test
    fun `the frame shows what the wallpaper would`() {
        for (crop in crops) {
            val painting = laidOut(crop)
            // An area that is the frame's opening and nothing round it.
            val opening = Rect(0f, 0f, screen.width, screen.height)
            assertNear(fit.view(crop), painting.view(opening, opening.size)!!)
        }
    }

    @Test
    fun `round the frame the painting goes on at the same scale`() {
        val area = Size(1080f, 1300f)
        for (crop in crops) {
            val inFrame = fit.view(crop)
            val whole = laidOut(crop).view(screen, area)!!
            assertEquals(inFrame.height / screen.height, whole.height / area.height, 1e-5f)
            assertEquals(whole.width / area.width, whole.height / area.height, 1e-6f)
            // The opening's corner is the wallpaper's.
            val x = whole.corner.first + whole.across.first * screen.left / area.width + whole.down.first * screen.top / area.height
            val y = whole.corner.second + whole.across.second * screen.left / area.width + whole.down.second * screen.top / area.height
            assertEquals(inFrame.corner.first, x, 1e-3f)
            assertEquals(inFrame.corner.second, y, 1e-3f)
        }
    }

    @Test
    fun `nothing shows until the frame is laid out`() {
        assertNull(PaintingUnderFrame(fit, PaintingCrop()).view(screen, Size(1080f, 1300f)))
    }

    @Test
    fun `fingers that move nothing leave the crop as it was`() = runTest {
        for (crop in crops) {
            val painting = laidOut(crop)
            painting.cropState.onGestureStart()
            painting.cropState.onGestureEnd(animationScope())
            assertTrue(painting.onGestureEnd().isNear(crop), "$crop")
        }
    }

    @Test
    fun `what the fingers do is what is chosen`() = runTest {
        val painting = laidOut(PaintingCrop(0.5f, 0.5f))
        painting.cropState.onGestureStart()
        painting.cropState.onGesture(0f, 0f, panX = -45f, panY = 0f, zoom = 1f, rotation = 0f)
        painting.cropState.onGesture(0f, 0f, panX = 0f, panY = 0f, zoom = 2f, rotation = 0f)
        painting.cropState.onGestureEnd(animationScope())

        val crop = painting.onGestureEnd()
        // The painting went a tenth of the screen to the left, the screen over it to the right; then twice as near.
        assertTrue(crop.isNear(PaintingCrop(0.5f + 0.045f / PaintingFit.ASPECT, 0.5f, 2f)), "$crop")
    }

    @Test
    fun `a crop chosen by the slider shows at once, and again after the fingers`() = runTest {
        val painting = laidOut(PaintingCrop())
        val next = PaintingCrop(0.7f, 0.6f, 1.5f)
        painting.follow(next, atOnce = true, animationScope())
        val opening = Rect(0f, 0f, screen.width, screen.height)
        assertNear(fit.view(next), painting.view(opening, opening.size)!!)

        painting.follow(PaintingCrop(), atOnce = true, animationScope())
        assertNear(fit.view(PaintingCrop()), painting.view(opening, opening.size)!!)
    }

    private fun laidOut(crop: PaintingCrop) =
        PaintingUnderFrame(fit, crop).apply { cropState.onFrameSize(screen.width, screen.height) }

    private fun assertNear(expected: PaintingView, actual: PaintingView) {
        assertEquals(expected.centerX, actual.centerX, 2e-4f)
        assertEquals(expected.centerY, actual.centerY, 2e-4f)
        assertEquals(expected.width, actual.width, 2e-4f)
        assertEquals(expected.height, actual.height, 2e-4f)
        assertEquals(expected.rotation, actual.rotation, 1e-3f)
    }

    /** Animations get a frame every 16 ms, as fast as the test runs them. */
    private fun TestScope.animationScope() = CoroutineScope(coroutineContext + object : MonotonicFrameClock {
        private var time = 0L

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            time += 16_000_000L
            return onFrame(time)
        }
    })
}
