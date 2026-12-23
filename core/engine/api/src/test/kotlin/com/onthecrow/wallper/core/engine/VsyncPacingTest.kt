package com.onthecrow.wallper.core.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VsyncPacingTest {

    @Test
    fun `the loop sleeps through the vsyncs it would skip`() {
        val vsync120 = 8_333_333L

        // Just drew at 30 fps on 120 Hz: due at 29.2 ms, so wake at the vsync before it, after 20 ms.
        assertEquals(20, VsyncPacing.sleepMs(0, 0, 30, vsync120))
        // Woke at 25 ms: the frame is due at the next vsync, no sleeping.
        assertEquals(0, VsyncPacing.sleepMs(25_000_000, 0, 30, vsync120))
        // 60 fps on 120 Hz: due at 12.5 ms, a short sleep. A still frame or a first frame never sleeps.
        assertEquals(4, VsyncPacing.sleepMs(0, 0, 60, vsync120))
        assertEquals(0, VsyncPacing.sleepMs(0, 0, VsyncPacing.STILL, vsync120))
        assertEquals(0, VsyncPacing.sleepMs(0, Long.MIN_VALUE, 30, vsync120))
    }

    @Test
    fun `a still or hidden wallpaper expects no frames, on any API level`() {
        assertFalse(VsyncPacing.expectsFrames(visible = true, targetFps = VsyncPacing.STILL))
        assertFalse(VsyncPacing.expectsFrames(visible = false, targetFps = 30))
        assertTrue(VsyncPacing.expectsFrames(visible = true, targetFps = 30))
    }

    @Test
    fun `a 120 Hz display draws every second vsync at 60 fps`() {
        val vsync = 8_333_333L
        var last = Long.MIN_VALUE
        var drawn = 0
        for (i in 0 until 120) {
            val t = i * vsync
            if (VsyncPacing.isDue(t, last, 60, vsync)) { drawn++; last = t }
        }

        assertEquals(60, drawn)
    }

    @Test
    fun `a rate that doesn't divide the display's keeps an even gap, whatever the timestamp jitter`() {
        fun gaps(targetFps: Int, hz: Double): Set<Int> {
            val vsync = (1e9 / hz).toLong()
            val random = java.util.Random(1)
            var last = Long.MIN_VALUE
            var lastIndex = 0
            val gaps = mutableSetOf<Int>()
            for (i in 0 until 600) {
                val t = (i * 1e9 / hz).toLong() + random.nextInt(100_001) - 50_000 // ±50 µs
                if (VsyncPacing.isDue(t, last, targetFps, vsync)) {
                    if (last != Long.MIN_VALUE) gaps += i - lastIndex
                    last = t
                    lastIndex = i
                }
            }
            return gaps
        }

        assertEquals(setOf(2), gaps(60, 90.0)) // 45 fps, never above the target
        assertEquals(setOf(3), gaps(24, 60.0)) // 20 fps
        assertEquals(setOf(2), gaps(30, 60.0))
        assertEquals(setOf(4), gaps(30, 120.0))
        assertEquals(setOf(1), gaps(60, 60.0))
    }

    @Test
    fun `a 60 Hz display draws every second vsync at 30 fps`() {
        val vsync = 16_666_667L
        assertTrue(VsyncPacing.isDue(2 * vsync, 0, 30, vsync))
        assertFalse(VsyncPacing.isDue(vsync, 0, 30, vsync))
    }
}
