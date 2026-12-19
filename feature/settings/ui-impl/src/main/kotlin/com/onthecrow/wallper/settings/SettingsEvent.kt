package com.onthecrow.wallper.settings

import android.content.Intent
import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.model.VideoPlayback
import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.ThemeMode

internal sealed interface SettingsEvent : Event {
    // User actions
    data object OnSetWallpaperClick : SettingsEvent
    /** Continue in [picker]'s notice: the screen opens, and the notice won't come again. */
    data class OnPickerNoticeContinue(val picker: WallpaperPicker) : SettingsEvent
    data object OnBackClick : SettingsEvent
    data object OnPlaybackClick : SettingsEvent
    data class OnPlaybackSelect(val playback: VideoPlayback) : SettingsEvent
    data class OnSaveBatteryChange(val enabled: Boolean) : SettingsEvent
    data class OnScrollWithPagesChange(val enabled: Boolean) : SettingsEvent
    data class OnActivateNewWallpapersChange(val enabled: Boolean) : SettingsEvent
    data object OnStorageClick : SettingsEvent
    data object OnThemeClick : SettingsEvent
    data class OnThemeSelect(val theme: ThemeMode) : SettingsEvent
    data class OnDynamicColorChange(val enabled: Boolean) : SettingsEvent
    data class OnShareUsageAndCrashDataChange(val enabled: Boolean) : SettingsEvent
    data object OnSeriesSwitchClick : SettingsEvent
    data class OnSeriesSwitchSelect(val switch: SeriesSwitch) : SettingsEvent
    data object OnDialogDismiss : SettingsEvent
    data object OnSendReportClick : SettingsEvent
    data object OnFeedbackClick : SettingsEvent

    // The screen is shown again, e.g. back from the system wallpaper picker
    data object OnResume : SettingsEvent

    // Internal events
    data class OnWallpaperChecked(val isSet: Boolean, val hasPicker: Boolean) : SettingsEvent
    data class OnSettingsChanged(val settings: AppSettings) : SettingsEvent
    data class OnStorageCounted(val bytes: Long) : SettingsEvent
    /** [picker] opens for the first time: its notice first. */
    data class OnPickerNoticeDue(val picker: WallpaperPicker) : SettingsEvent

    // One-off effects, handled by the screen
    /** Opens [picker]; [intent] is made only there, by the screen (a JVM test has no `Intent`). */
    class OpenWallpaperPicker(val picker: WallpaperPicker, val intent: () -> Intent) : SettingsEvent
    /** This phone has no screen to set a live wallpaper with. */
    data object OnNoWallpaperPicker : SettingsEvent
    /** The report at [path] is ready to share. */
    data class ShareReport(val path: String) : SettingsEvent
    data object OnReportFailed : SettingsEvent
}
