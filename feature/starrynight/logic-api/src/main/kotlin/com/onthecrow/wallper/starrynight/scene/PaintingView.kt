package com.onthecrow.wallper.starrynight.scene

import com.onthecrow.wallper.core.model.CropGeometry

/**
 * A part of the painting, in heights of the painting: x goes from 0 to its aspect, y from 0 to 1, down. [width] and
 * [height] are the screen's; the painting is turned clockwise under it by [rotation] degrees, so on the painting the
 * screen lies turned the other way.
 */
data class PaintingView(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotation: Float = 0f,
) {
    /** The way over the painting along the screen's top edge, from its left to its right. */
    val across: Pair<Float, Float> get() = CropGeometry.turn(width, 0f, -rotation)

    /** The way over the painting along the screen's side, from its top down. */
    val down: Pair<Float, Float> get() = CropGeometry.turn(0f, height, -rotation)

    /** The place under the screen's top left corner. */
    val corner: Pair<Float, Float>
        get() {
            val (x, y) = CropGeometry.turn(-width / 2, -height / 2, -rotation)
            return Pair(centerX + x, centerY + y)
        }
}
