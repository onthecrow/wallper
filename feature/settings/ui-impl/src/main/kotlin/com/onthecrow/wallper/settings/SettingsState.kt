package com.onthecrow.wallper.settings

import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.settings.domain.AppSettings

internal data class SettingsState(
    /** Whether Wallper is the home screen's wallpaper; null until the first check. */
    val isWallpaperSet: Boolean? = null,
    /**
     * Whether the phone has a system screen that Set can open (`LiveWallpaperController.wallpaperPickers`), known
     * with [isWallpaperSet]. Without one there is no Set: the row says to set Wallper in the phone's settings.
     */
    val hasWallpaperPicker: Boolean = true,
    val settings: AppSettings = AppSettings(),
    /** What the user's wallpapers take, null until counted. */
    val storageBytes: Long? = null,
    /** The choice open in a dialog, null when none is. */
    val dialog: SettingsDialog? = null,
    /** The system screen about to open, whose notice the user reads first; null when none is shown. */
    val pickerNotice: WallpaperPicker? = null,
    /** A report is being written: its row waits for it. */
    val isReportInProgress: Boolean = false,
    /** A debuggable build: it shows what is only tried out. */
    val isDebugBuild: Boolean = false,
) : State

internal enum class SettingsDialog { PLAYBACK, THEME, SERIES_SWITCH }
