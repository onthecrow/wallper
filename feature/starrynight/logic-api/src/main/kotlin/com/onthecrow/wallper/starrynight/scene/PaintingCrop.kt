package com.onthecrow.wallper.starrynight.scene

import com.onthecrow.wallper.core.model.CropGeometry
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * What of the painting the screen shows, whatever its size: the place under its middle, how near it is and how it is
 * turned. [PaintingFit] makes the part of the painting of it, for a screen of any proportions. Never rename a field:
 * its name is the stored key.
 */
@Serializable
data class PaintingCrop(
    /** From 0 at the painting's left edge to 1 at its right one. The default: the cypress, the big swirl, the village. */
    val x: Float = 0.423f,
    /** From 0 at the painting's top edge to 1 at its bottom one. */
    val y: Float = 0.602f,
    /** 1 shows as much of the painting as the screen can. */
    val zoom: Float = 1f,
    /** The painting turned clockwise, in degrees. */
    val rotation: Float = 0f,
) {
    /** The same to the eye: what a gesture that moved nothing leaves, rounded on the way. */
    fun isNear(other: PaintingCrop): Boolean = abs(x - other.x) < SAME_PLACE && abs(y - other.y) < SAME_PLACE &&
        abs(zoom / other.zoom - 1) < SAME_ZOOM && abs(CropGeometry.normalized(rotation - other.rotation)) < SAME_ANGLE

    companion object {
        /** The painting that comes with the app has no more detail to show nearer than this. */
        const val MAX_ZOOM = 4f

        private const val SAME_PLACE = 2e-4f
        private const val SAME_ZOOM = 1e-3f
        private const val SAME_ANGLE = 0.01f
    }
}
