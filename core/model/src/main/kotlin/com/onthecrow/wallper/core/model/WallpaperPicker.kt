package com.onthecrow.wallper.core.model

/**
 * A system screen that sets Wallper as the wallpaper. A phone may have both, one or neither; the user is told
 * once what each asks of them, before it first opens.
 */
enum class WallpaperPicker {
    /** Wallper's own preview, with the system's button to set it. */
    PREVIEW,

    /** The list of live wallpapers: the user picks Wallper there, then sets it from its preview. */
    LIVE_WALLPAPERS,
}
