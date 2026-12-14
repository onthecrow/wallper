package com.onthecrow.wallper.core.engine

import android.content.Intent
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.WallpaperPicker
import kotlinx.coroutines.flow.Flow

/** What the UI may ask of the live wallpaper without knowing the service class. */
interface LiveWallpaperController {
    /**
     * The system screens this phone has to set Wallper as the wallpaper, best first: its preview, then the
     * list of live wallpapers. Not every phone has each (a Motorola had no preview, in 3.0), and some have
     * neither. Not `ACTION_SET_WALLPAPER`: it offers whatever sets a wallpaper (a gallery too), and none of
     * them need list live wallpapers. A binder call: not on the main thread.
     */
    fun wallpaperPickers(): List<WallpaperPicker>

    /** Opens [picker], one of [wallpaperPickers]. */
    fun createPickerIntent(picker: WallpaperPicker): Intent

    /** Whether this device can draw [wallpaper]; the list hides it otherwise. */
    fun isSupported(wallpaper: BuiltInWallpaper): Boolean

    /** Whether Wallper is the home screen's wallpaper now. A binder call: not on the main thread. */
    fun isWallpaperSet(): Boolean

    /**
     * Emits when the device's wallpaper may have changed, ours or any other: ask [isWallpaperSet] again.
     * Nothing comes below API 27; check again when the screen returns instead.
     */
    fun wallpaperChanges(): Flow<Unit>
}
