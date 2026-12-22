package com.onthecrow.wallper.core.engine

import kotlin.math.ceil
import kotlin.math.max

/**
 * How a built-in wallpaper keeps to a frame rate on a display with its own: a whole number of vsyncs from one
 * frame to the next, asleep in between. A rate of [STILL] is a picture redrawn only when something changes.
 */
object VsyncPacing {
    const val STILL = 0

    /**
     * Whether the GL thread should expect frames, which arms its heartbeat. From the paced rate, the same
     * on every API level: a still frame (heat, power save) expects none.
     */
    fun expectsFrames(visible: Boolean, targetFps: Int): Boolean = visible && targetFps != STILL

    /**
     * Vsyncs from one frame to the next: the same every frame, and never faster than [targetFps]. 60 fps on
     * 90 Hz is every second vsync (45 fps), 24 on 60 Hz every third (20 fps): a rate that doesn't divide the
     * display's would alternate gaps, and timestamp jitter would pick which.
     */
    fun vsyncsPerFrame(targetFps: Int, vsyncNanos: Long): Int =
        max(1, ceil(1e9 / targetFps / vsyncNanos - VSYNC_SLACK).toInt())

    /** Whether the vsync at [frameNanos] should be drawn; skips vsyncs on 90 and 120 Hz displays. */
    fun isDue(frameNanos: Long, lastDrawnNanos: Long, targetFps: Int, vsyncNanos: Long): Boolean {
        if (targetFps <= 0) return false
        if (lastDrawnNanos == Long.MIN_VALUE) return true
        val interval = vsyncsPerFrame(targetFps, vsyncNanos) * vsyncNanos
        return frameNanos - lastDrawnNanos >= max(0L, interval - vsyncNanos / 2)
    }

    /**
     * How long the frame loop may sleep after the vsync at [frameNanos] before the next frame at
     * [targetFps] is due: it wakes a vsync early and [isDue] decides. At 30 fps on a 120 Hz display
     * that is two wake-ups per frame instead of four.
     */
    fun sleepMs(frameNanos: Long, lastDrawnNanos: Long, targetFps: Int, vsyncNanos: Long): Long {
        if (targetFps <= 0 || lastDrawnNanos == Long.MIN_VALUE) return 0
        val dueNanos = lastDrawnNanos + vsyncsPerFrame(targetFps, vsyncNanos) * vsyncNanos - vsyncNanos / 2
        return max(0L, (dueNanos - frameNanos - vsyncNanos) / 1_000_000)
    }

    /** A display rate is a float: 30 fps on "60 Hz" must stay two vsyncs, not three. */
    private const val VSYNC_SLACK = 0.05
}
