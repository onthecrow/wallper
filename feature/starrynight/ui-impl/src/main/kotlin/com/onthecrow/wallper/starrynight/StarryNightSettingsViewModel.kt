package com.onthecrow.wallper.starrynight

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.haptics.Haptics
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.settings.domain.DebugBuild
import com.onthecrow.wallper.starrynight.source.StarryNightSettingsSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import javax.inject.Inject

/**
 * Stores the settings when they are saved. [wallpaperSettings] say whether the wallpaper moves with the launcher's
 * pages now, for what a debuggable build shows of the frames.
 *
 * Effects read their events, never [state]: the reducer folds the same events on its own collector.
 */
@HiltViewModel
internal class StarryNightSettingsViewModel @Inject constructor(
    reducer: StarryNightSettingsReducer,
    private val settingsSource: StarryNightSettingsSource,
    wallpaperSettings: WallpaperSettingsSource,
    private val navigator: Navigator,
    private val haptics: Haptics,
    debugBuild: DebugBuild,
) : BaseViewModel<StarryNightSettingsEvent, StarryNightSettingsState, StarryNightSettingsReducer>(
    StarryNightSettingsState(settings = settingsSource.settings.value, isDebugBuild = debugBuild.isDebuggable()),
    reducer,
) {

    init {
        eventFlow.onEach { event ->
            when (event) {
                is StarryNightSettingsEvent.OnSaveClick -> settingsSource.update(event.settings)
                is StarryNightSettingsEvent.OnStore -> settingsSource.update(event.settings)
                StarryNightSettingsEvent.OnCropSnapped -> haptics.tick()
                else -> Unit
            }
        }.launchIn(viewModelScope)

        settingsSource.settings
            .onEach { settings -> onEvent(StarryNightSettingsEvent.OnSettingsChanged(settings)) }
            .launchIn(viewModelScope)

        wallpaperSettings.settings.map { it.scrollsWithPages }.distinctUntilChanged()
            .onEach { moves -> onEvent(StarryNightSettingsEvent.OnMovesWithPagesChanged(moves)) }
            .launchIn(viewModelScope)

        // The reducer decides when the screen is done: saved, or left.
        state.map { it.isClosed }.distinctUntilChanged().filter { it }.take(1)
            .onEach { navigator.navigateBack() }
            .launchIn(viewModelScope)
    }
}
