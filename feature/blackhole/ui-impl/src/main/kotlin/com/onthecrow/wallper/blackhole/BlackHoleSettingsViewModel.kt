package com.onthecrow.wallper.blackhole

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.blackhole.physics.LensTableKey
import com.onthecrow.wallper.blackhole.source.BlackHoleSettingsSource
import com.onthecrow.wallper.blackhole.source.DebuggableBuild
import com.onthecrow.wallper.blackhole.source.LensTablesSource
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import kotlin.random.Random

/**
 * Stores the settings when they are saved and keeps the live preview fed: it loads the lens tables whenever the
 * draft asks for other ones (a new distance or quality).
 *
 * Effects read their events, never [state]: the reducer folds the same events on its own collector.
 */
@HiltViewModel
internal class BlackHoleSettingsViewModel @Inject constructor(
    reducer: BlackHoleSettingsReducer,
    private val settingsSource: BlackHoleSettingsSource,
    private val tablesSource: LensTablesSource,
    private val navigator: Navigator,
    debuggableBuild: DebuggableBuild,
) : BaseViewModel<BlackHoleSettingsEvent, BlackHoleSettingsState, BlackHoleSettingsReducer>(
    BlackHoleSettingsState(settings = settingsSource.settings.value, isDebugAvailable = debuggableBuild.isDebuggable()),
    reducer,
) {

    private val isDebugAvailable = debuggableBuild.isDebuggable()

    /** Touched only on the main thread. */
    private var requestedKey: LensTableKey? = null
    private var tablesJob: Job? = null

    init {
        eventFlow.onEach { event ->
            when (event) {
                is BlackHoleSettingsEvent.OnSaveClick -> settingsSource.update { event.settings }
                is BlackHoleSettingsEvent.OnStore -> settingsSource.update { event.settings }
                BlackHoleSettingsEvent.OnShuffleStarsClick ->
                    onEvent(BlackHoleSettingsEvent.OnStarSeedPicked(Random.nextInt(1, Int.MAX_VALUE)))
                BlackHoleSettingsEvent.OnDebugClick ->
                    if (isDebugAvailable) navigator.navigate(BlackHoleDebugDestination)
                else -> Unit
            }
        }.launchIn(viewModelScope)

        settingsSource.settings
            .onEach { settings -> onEvent(BlackHoleSettingsEvent.OnSettingsChanged(settings)) }
            .launchIn(viewModelScope)

        // The tables follow the draft, but not a slider on its way: only where it stops.
        state.filter { !it.isSliderDragged }.map { it.wantedTablesKey }.distinctUntilChanged()
            .onEach(::loadTables)
            .launchIn(viewModelScope)

        // The reducer decides when the screen is done: saved, or left.
        state.map { it.isClosed }.distinctUntilChanged().filter { it }.take(1)
            .onEach { navigator.navigateBack() }
            .launchIn(viewModelScope)
    }

    /** Only the newest key is worth the CPU: a load for an older one is cancelled. */
    private fun loadTables(key: LensTableKey) {
        if (key == requestedKey) return
        requestedKey = key
        tablesJob?.cancel()
        tablesJob = viewModelScope.launch {
            try {
                onEvent(BlackHoleSettingsEvent.OnTablesLoaded(key, tablesSource.get(key)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Lens tables %s failed", key)
                requestedKey = null
                onEvent(BlackHoleSettingsEvent.OnTablesLoadFailed(key, e.message ?: e.toString()))
            }
        }
    }

    private companion object {
        const val TAG = "BlackHole"
    }
}
