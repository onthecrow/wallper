package com.onthecrow.wallper.starrynight.scene

/**
 * How a screen [proportions] times as wide as it is high fits the painting: it shows as much of it as it can, an
 * upright phone all of its height, and has the rest of its width to move over.
 *
 * Where the screen is on that way is its position: 0 at the painting's left edge, 1 at its right one. The settings
 * keep the place in the painting instead (see [StarryNightSettings]), which is the same on any screen.
 */
data class PaintingFit(val proportions: Float) {

    constructor(screenWidth: Int, screenHeight: Int) : this(screenWidth.toFloat() / screenHeight)

    /** Of the part on the screen, in heights of the painting. */
    val height: Float = minOf(1f, ASPECT / proportions)
    val width: Float = minOf(ASPECT, height * proportions)

    private val room: Float = ASPECT - width

    /** False when the screen shows the painting from edge to edge: there is nowhere to move it. */
    val canMove: Boolean get() = room > 0f

    /** Where [frame] is, by [settings]: 0 to 1. */
    fun position(settings: StarryNightSettings, frame: PaintingFrame): Float =
        if (canMove) left(settings, frame) / room else MIDDLE

    /** What the settings keep for the screen at [position]: the place in the painting under its middle. */
    fun placeAt(position: Float): Float = (position.coerceIn(0f, 1f) * room + width / 2) / ASPECT

    /** How much further its position is once the screen, [screenWidth] wide, went [pixels] over the painting. */
    fun way(pixels: Float, screenWidth: Int): Float = if (canMove) pixels / screenWidth * width / room else 0f

    /** The part of the painting on the screen at [position]. */
    fun view(position: Float): PaintingView = from(position.coerceIn(0f, 1f) * room)

    /**
     * The part of the painting on the screen by [settings]: on the launcher's page [pageOffset], from 0 for the
     * first one to 1 for the last; null when the picture doesn't move with the pages.
     */
    fun view(settings: StarryNightSettings, pageOffset: Float?): PaintingView {
        if (pageOffset == null) return from(left(settings, PaintingFrame.STILL))
        val first = left(settings, PaintingFrame.FIRST_PAGE)
        val last = left(settings, PaintingFrame.LAST_PAGE)
        return from(first + pageOffset.coerceIn(0f, 1f) * (last - first))
    }

    private fun from(left: Float) =
        PaintingView(x = left, y = (CENTRE_Y - height / 2).coerceIn(0f, 1f - height), width = width, height = height)

    /** The screen's left edge in [frame]. */
    private fun left(settings: StarryNightSettings, frame: PaintingFrame): Float {
        settings.place(frame)?.let { return leftAt(it) }
        // Not chosen by the user: about the painting's own place, as far as the user's pictures go over the pages.
        val travel = minOf(room, width * TRAVEL)
        val first = (leftAt(StarryNightSettings.DEFAULT_PLACE) - travel / 2).coerceIn(0f, room - travel)
        return if (frame == PaintingFrame.LAST_PAGE) first + travel else first
    }

    /** With [place] under the screen's middle, or as near to it as the painting's edges allow. */
    private fun leftAt(place: Float): Float = (place * ASPECT - width / 2).coerceIn(0f, room)

    companion object {
        /** The painting's width over its height, as in its data (`painting.json`). */
        const val ASPECT = 1.246377f

        private const val CENTRE_Y = 0.602f

        /** How far the picture goes across all the pages, in widths of the screen, as `PageScroll` moves a video. */
        private const val TRAVEL = 0.5f
        private const val MIDDLE = 0.5f
    }
}
