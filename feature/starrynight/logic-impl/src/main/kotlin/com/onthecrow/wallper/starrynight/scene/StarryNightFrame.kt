package com.onthecrow.wallper.starrynight.scene

/** Everything one frame needs. Immutable: the engine makes it on its thread, the GL thread draws it. */
internal data class StarryNightFrame(
    /** How long the painting has been moving, in seconds, over again after [LOOP_SECONDS]. */
    val seconds: Float,
    /** What of the painting the user has on the screen, and where the launcher's pages take it. */
    val settings: StarryNightSettings = StarryNightSettings(),
    /** The launcher's page, 0 for the first to 1 for the last; null when the picture doesn't move with them. */
    val pageOffset: Float? = null,
    val lightX: Float = TiltLight.RESTING_X,
    val lightY: Float = TiltLight.RESTING_Y,
    /** How much of the picture there is: 0 black, 1 all of it. */
    val level: Float = 1f,
) {
    companion object {
        /** Every stroke's way fits it a whole number of times (`stroke.vert`), so nothing jumps at its end. */
        const val LOOP_SECONDS = 5040

        /** The painting [movedNanos] into its motion: phases come from whole nanoseconds, never a growing float. */
        fun at(movedNanos: Long) = StarryNightFrame(seconds = (movedNanos % LOOP_NANOS / 1e9).toFloat())

        private const val LOOP_NANOS = LOOP_SECONDS * 1_000_000_000L
    }
}
