package com.onthecrow.wallper.settings

import com.onthecrow.wallper.core.mvi.Reducer
import javax.inject.Inject

internal class SettingsReducer @Inject constructor() : Reducer<SettingsState, SettingsEvent> {
    override suspend fun reduce(state: SettingsState, event: SettingsEvent): SettingsState =
        when (event) {
            is SettingsEvent.OnWallpaperChecked -> state.copy(isWallpaperSet = event.isSet, hasWallpaperPicker = event.hasPicker)
            // A changed setting comes back from the store as the new settings.
            is SettingsEvent.OnSettingsChanged -> state.copy(settings = event.settings)
            is SettingsEvent.OnStorageCounted -> state.copy(storageBytes = event.bytes)
            SettingsEvent.OnPlaybackClick -> state.copy(dialog = SettingsDialog.PLAYBACK)
            SettingsEvent.OnThemeClick -> state.copy(dialog = SettingsDialog.THEME)
            SettingsEvent.OnSeriesSwitchClick -> state.copy(dialog = SettingsDialog.SERIES_SWITCH)
            is SettingsEvent.OnPlaybackSelect,
            is SettingsEvent.OnThemeSelect,
            is SettingsEvent.OnSeriesSwitchSelect -> state.copy(dialog = null)
            SettingsEvent.OnDialogDismiss -> state.copy(dialog = null, pickerNotice = null)
            is SettingsEvent.OnPickerNoticeDue -> state.copy(pickerNotice = event.picker)
            is SettingsEvent.OnPickerNoticeContinue -> state.copy(pickerNotice = null)
            SettingsEvent.OnSendReportClick -> state.copy(isReportInProgress = true)
            is SettingsEvent.ShareReport,
            SettingsEvent.OnReportFailed -> state.copy(isReportInProgress = false)
            else -> state
        }
}
