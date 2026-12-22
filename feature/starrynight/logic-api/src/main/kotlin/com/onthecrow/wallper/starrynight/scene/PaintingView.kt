package com.onthecrow.wallper.starrynight.scene

/** A part of the painting, in heights of the painting: x goes from 0 to its aspect, y from 0 to 1, down. */
data class PaintingView(val x: Float, val y: Float, val width: Float, val height: Float) {

    fun contains(other: PaintingView): Boolean =
        other.x >= x && other.y >= y && other.x + other.width <= x + width && other.y + other.height <= y + height

    /** This part and [by] more on every side. */
    fun grown(by: Float) = PaintingView(x - by, y - by, width + 2 * by, height + 2 * by)
}
