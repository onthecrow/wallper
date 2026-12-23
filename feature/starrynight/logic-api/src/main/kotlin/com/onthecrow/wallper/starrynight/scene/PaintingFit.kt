package com.onthecrow.wallper.starrynight.scene

import com.onthecrow.wallper.core.model.CropGeometry
import com.onthecrow.wallper.core.model.Placement
import kotlin.math.pow

/**
 * How a screen [proportions] times as wide as it is high fits the painting: unzoomed it shows as much of it as it
 * can, an upright phone all of its height, and has the rest of its width to move over. Whatever the settings say,
 * the painting covers the whole screen.
 */
data class PaintingFit(val proportions: Float) {

    constructor(screenWidth: Int, screenHeight: Int) : this(screenWidth.toFloat() / screenHeight)

    /** The painting under a screen 1 high: a scale of 1 shows all of its height. */
    private val geometry = CropGeometry(ASPECT, 1f, proportions, 1f, maxZoom = PaintingCrop.MAX_ZOOM)

    /** [crop], or the nearest to it with which the painting covers the screen. */
    fun inside(crop: PaintingCrop): PaintingCrop = geometry.covering(
        geometry.centeredAt(crop.x * ASPECT, crop.y, geometry.baseScale * crop.zoom, crop.rotation),
    ).toCrop()

    /** What the screen shows in [frame]: what is chosen for it, or what follows from the first page's. */
    fun crop(settings: StarryNightSettings, frame: PaintingFrame): PaintingCrop {
        val first = inside(settings.firstPage)
        return when (frame) {
            PaintingFrame.FIRST_PAGE -> first
            PaintingFrame.LAST_PAGE -> settings.lastPage?.let(::inside) ?: aside(first, 1)
            PaintingFrame.STILL -> settings.still?.let(::inside) ?: first
        }
    }

    /** Where on its way over the painting's width the screen is with [crop]: 0 at its left edge, 1 at its right one. */
    fun position(crop: PaintingCrop): Float {
        val shown = inside(crop)
        val room = room(shown).first
        return if (room > LEAST_ROOM) ((shown.x - 0.5f) * ASPECT / room + 1) / 2 else MIDDLE
    }

    /** False when the screen shows the painting from its left edge to its right one: there is nowhere to move it. */
    fun canMove(crop: PaintingCrop): Boolean = room(inside(crop)).first > LEAST_ROOM

    /** [crop] at another [position]. */
    fun at(crop: PaintingCrop, position: Float): PaintingCrop {
        val shown = inside(crop)
        return shown.copy(x = 0.5f + (position.coerceIn(0f, 1f) * 2 - 1) * room(shown).first / ASPECT)
    }

    /** The part of the painting on the screen with [crop]. */
    fun view(crop: PaintingCrop): PaintingView {
        val shown = inside(crop)
        val height = 1 / (geometry.baseScale * shown.zoom)
        return PaintingView(shown.x * ASPECT, shown.y, height * proportions, height, shown.rotation)
    }

    /**
     * The part of the painting on the screen by [settings]: on the launcher's page [pageOffset], from 0 for the
     * first one to 1 for the last; null when the picture doesn't move with the pages. With [pagesGoLeft] the next page is
     * to the left of the one before it, and so is what follows from the first one's for the last.
     */
    fun view(settings: StarryNightSettings, pageOffset: Float?, pagesGoLeft: Boolean = false): PaintingView {
        if (pageOffset == null) return view(crop(settings, PaintingFrame.STILL))
        val first = crop(settings, PaintingFrame.FIRST_PAGE)
        val last = settings.lastPage?.let(::inside) ?: aside(first, if (pagesGoLeft) -1 else 1)
        return view(between(first, last, pageOffset.coerceIn(0f, 1f)))
    }

    /** [way] from [first] to [last]: it goes, comes nearer and turns, the short way round, all at once. */
    private fun between(first: PaintingCrop, last: PaintingCrop, way: Float) = PaintingCrop(
        x = first.x + (last.x - first.x) * way,
        y = first.y + (last.y - first.y) * way,
        zoom = first.zoom * (last.zoom / first.zoom).pow(way),
        rotation = first.rotation + CropGeometry.normalized(last.rotation - first.rotation) * way,
    )

    /**
     * [crop] moved along the screen's width, to the right (1) or to the left (-1), as far as the pages take the user's
     * own pictures, less where the painting ends.
     */
    private fun aside(crop: PaintingCrop, side: Int): PaintingCrop {
        val (roomX, roomY) = room(crop)
        val width = proportions / (geometry.baseScale * crop.zoom)
        val (wayX, wayY) = CropGeometry.turn(width * TRAVEL * side, 0f, -crop.rotation)
        return crop.copy(
            x = ((crop.x - 0.5f) * ASPECT + wayX).coerceIn(-roomX, roomX) / ASPECT + 0.5f,
            y = (crop.y - 0.5f + wayY).coerceIn(-roomY, roomY) + 0.5f,
        )
    }

    /** How far from the painting's middle the screen's can go with [crop], across and up or down. */
    private fun room(crop: PaintingCrop) = geometry.room(geometry.baseScale * crop.zoom, crop.rotation)

    private fun Placement.toCrop(): PaintingCrop {
        val (x, y) = geometry.centerOf(this)
        return PaintingCrop(x / ASPECT, y, scale / geometry.baseScale, CropGeometry.normalized(rotation))
    }

    companion object {
        /** The painting's width over its height, as in its data (`painting.json`). */
        const val ASPECT = 1.246377f

        /** How far the picture goes across all the pages, in widths of the screen, as `PageScroll` moves a video. */
        private const val TRAVEL = 0.5f
        private const val MIDDLE = 0.5f
        private const val LEAST_ROOM = 1e-4f
    }
}
