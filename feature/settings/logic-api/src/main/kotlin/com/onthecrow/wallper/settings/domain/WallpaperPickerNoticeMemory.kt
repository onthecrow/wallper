package com.onthecrow.wallper.settings.domain

import com.onthecrow.wallper.core.model.WallpaperPicker

/**
 * Whether the user was told what a system wallpaper screen asks of them: once per install for each, before it
 * first opens. Cancelled, the notice comes again.
 */
interface WallpaperPickerNoticeMemory {

    suspend fun isDue(picker: WallpaperPicker): Boolean

    /** The user went on from [picker]'s notice to the screen. */
    fun markShown(picker: WallpaperPicker)
}
