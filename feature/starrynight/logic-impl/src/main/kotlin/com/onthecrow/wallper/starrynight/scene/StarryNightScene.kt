package com.onthecrow.wallper.starrynight.scene

/**
 * The wallpaper's state from frame to frame: how far the painting has moved, the light, the launcher's page, the
 * user's settings. Free of Android types, on the engine's callback thread only.
 */
internal class StarryNightScene {
    val light = TiltLight()
    var settings = StarryNightSettings()

    /** Null when the picture doesn't move with the launcher's pages. */
    var pageOffset: Float? = null
    var pagesGoLeft = false

    private var movedNanos = 0L
    private var lastNanos = Long.MIN_VALUE

    /**
     * The frame at [nowNanos]. The painting moves by the time since the last one, and no more than a slow frame's
     * after a pause: it goes on from where it was. With [moves] false it stays as it was, the light too; with
     * [waits] only this frame does, and the next one makes up for its time.
     */
    fun frame(nowNanos: Long, moves: Boolean = true, waits: Boolean = false): StarryNightFrame {
        if (!waits) {
            val since = if (lastNanos == Long.MIN_VALUE) 0L else (nowNanos - lastNanos).coerceIn(0L, LONGEST_STEP_NANOS)
            lastNanos = nowNanos
            if (moves) {
                movedNanos += since
                light.advance(since / 1e9f)
            }
        }
        return StarryNightFrame.at(movedNanos)
            .copy(settings = settings, pageOffset = pageOffset, pagesGoLeft = pagesGoLeft, lightX = light.x, lightY = light.y)
    }

    private companion object {
        const val LONGEST_STEP_NANOS = 100_000_000L
    }
}
