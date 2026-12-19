package com.onthecrow.wallper.wallpapers.domain

/**
 * Whether switching a series' tint on still says what it does (it takes the place of each wallpaper's own):
 * until the user says not to show it again.
 */
interface SeriesTintNoticeMemory {

    suspend fun isDue(): Boolean

    /** «Don't show again». */
    fun dismiss()
}
