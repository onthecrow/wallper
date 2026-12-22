package com.onthecrow.wallper.starrynight.scene

import com.onthecrow.wallper.core.engine.VsyncPacing

internal enum class Heat { NONE, WARM, HOT }

/** How many frames a second the painting gets. */
internal object PaintingPace {
    /** What the strokes' slow way needs: more shows no difference. */
    const val MOVING = 24

    /** While the launcher's pages move: the picture goes with the icons over it. */
    const val SWIPED = 60
    private const val WARM = 15
    private const val SWIPED_TO_SAVE = 30

    /**
     * In Battery Saver and on a hot phone the picture stands still: Battery Saver still lets it go with the
     * launcher's pages ([isSwiped]).
     */
    fun fps(isSwiped: Boolean, savesPower: Boolean, heat: Heat): Int = when {
        heat == Heat.HOT -> VsyncPacing.STILL
        savesPower -> if (isSwiped) SWIPED_TO_SAVE else VsyncPacing.STILL
        isSwiped -> SWIPED
        heat == Heat.WARM -> WARM
        else -> MOVING
    }
}
