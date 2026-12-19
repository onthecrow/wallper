package com.onthecrow.wallper.wallpapers.domain

import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.Tint

/**
 * Saves a group of [memberIds], in their order (shown in a random one with [shuffle]), each shown for
 * [slideDuration] and coming in through [transition], all through the series' [tint] if it has one: a new one at the end of the
 * list with no [id], which becomes the active wallpaper if the user wants new ones to; otherwise group [id]
 * in place of what it had. Returns the group's id.
 */
interface SaveWallpaperGroupUseCase {
    suspend operator fun invoke(
        id: Int?,
        memberIds: List<Int>,
        slideDuration: SlideDuration,
        transition: SlideTransition = SlideTransition.NONE,
        shuffle: Boolean = false,
        tint: Tint? = null,
    ): Int
}
