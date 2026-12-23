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
     * With the user's «Save battery» ([savesBattery]) the picture stands still in Battery Saver, where it still
     * goes with the launcher's pages ([isSwiped]), and on a hot phone. Without it it always moves: in Battery
     * Saver as ever, on a hot phone at the lowest rate.
     */
    fun fps(isSwiped: Boolean, savesBattery: Boolean, inBatterySaver: Boolean, heat: Heat): Int = when {
        heat == Heat.HOT -> if (savesBattery) VsyncPacing.STILL else if (isSwiped) SWIPED_TO_SAVE else WARM
        savesBattery && inBatterySaver -> if (isSwiped) SWIPED_TO_SAVE else VsyncPacing.STILL
        isSwiped -> SWIPED
        heat == Heat.WARM -> WARM
        else -> MOVING
    }
}
