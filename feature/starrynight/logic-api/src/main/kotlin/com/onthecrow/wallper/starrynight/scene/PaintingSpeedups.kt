package com.onthecrow.wallper.starrynight.scene

import kotlinx.serialization.Serializable

/**
 * Ways to draw the painting with less work, each to be switched on and off and compared by eye: only a debuggable
 * build's settings show them, another one keeps the defaults. Never rename a field: its name is the stored key.
 */
@Serializable
data class PaintingSpeedups(
    /** A copy of the painting that a place shows next to nothing of isn't read there. */
    val skipsUnseen: Boolean = true,
    /**
     * While the picture moves over the screen, with the launcher's pages or under the fingers, it is painted as often
     * as at rest, a little more of it than the screen shows; the frames between only move what is painted.
     */
    val slidesPainted: Boolean = true,
    /** Painted at [SMALLER_SCALE] of the screen's resolution. The light on it and the glow keep the screen's own. */
    val paintsSmaller: Boolean = false,
    /** Where the sky's flow takes the paint is worked out once and looked up from then on. */
    val usesFlowTable: Boolean = true,
) {
    companion object {
        const val SMALLER_SCALE = 0.75

        /** For a picture that is drawn once: they would only make it a little less exact. */
        val NONE = PaintingSpeedups(skipsUnseen = false, slidesPainted = false, paintsSmaller = false, usesFlowTable = false)
    }
}
