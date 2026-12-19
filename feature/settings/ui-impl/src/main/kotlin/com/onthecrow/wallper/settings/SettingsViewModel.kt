package com.onthecrow.wallper.settings

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.engine.LiveWallpaperController
import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.settings.domain.CreateReportUseCase
import com.onthecrow.wallper.settings.domain.DebugBuild
import com.onthecrow.wallper.settings.domain.WallpaperPickerNoticeMemory
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpaperStorageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Asks the system whether Wallper is the wallpaper as the screen opens, whenever it returns (from the
 * system picker, say) and whenever the system reports a new wallpaper while the screen is open. Every
 * other setting is written to [AppSettingsSource] and comes back from it.
 */
@HiltViewModel
internal class SettingsViewModel @Inject constructor(
    reducer: SettingsReducer,
    private val liveWallpaperController: LiveWallpaperController,
    private val appSettings: AppSettingsSource,
    observeWallpaperStorageUseCase: ObserveWallpaperStorageUseCase,
    private val createReportUseCase: CreateReportUseCase,
    private val pickerNoticeMemory: WallpaperPickerNoticeMemory,
    private val navigator: Navigator,
    private val dispatchersProvider: DispatchersProvider,
    debugBuild: DebugBuild,
) : BaseViewModel<SettingsEvent, SettingsState, SettingsReducer>(
    SettingsState(isDebugBuild = debugBuild.isDebuggable()),
    reducer,
) {

    private val checkRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** One report at a time; touched only on the main thread. */
    private var reportJob: Job? = null

    /** One look for the wallpaper screens at a time, against a double tap; main thread only. */
    private var pickerJob: Job? = null

    init {
        eventFlow.onEach { event ->
            when (event) {
                SettingsEvent.OnResume -> checkRequests.tryEmit(Unit)
                SettingsEvent.OnSetWallpaperClick -> openWallpaperPicker()
                is SettingsEvent.OnPickerNoticeContinue -> {
                    pickerNoticeMemory.markShown(event.picker)
                    open(event.picker)
                }
                SettingsEvent.OnBackClick -> navigator.navigateBack()
                SettingsEvent.OnStorageClick -> navigator.navigate(StorageDestination)
                SettingsEvent.OnFeedbackClick -> navigator.navigate(FeedbackDestination)
                SettingsEvent.OnSendReportClick -> sendReport()
                is SettingsEvent.OnPlaybackSelect -> update { it.copy(videoPlayback = event.playback) }
                is SettingsEvent.OnSaveBatteryChange -> update { it.copy(pauseVideoToSaveBattery = event.enabled) }
                is SettingsEvent.OnScrollWithPagesChange -> update { it.copy(scrollVideoWithPages = event.enabled) }
                is SettingsEvent.OnActivateNewWallpapersChange -> update { it.copy(activateNewWallpapers = event.enabled) }
                is SettingsEvent.OnThemeSelect -> update { it.copy(theme = event.theme) }
                is SettingsEvent.OnDynamicColorChange -> update { it.copy(dynamicColor = event.enabled) }
                is SettingsEvent.OnShareUsageAndCrashDataChange -> update { it.copy(shareUsageAndCrashData = event.enabled) }
                is SettingsEvent.OnSeriesSwitchSelect -> update { it.copy(seriesSwitch = event.switch) }
                else -> Unit
            }
        }.launchIn(viewModelScope)

        appSettings.settings
            .onEach { settings -> onEvent(SettingsEvent.OnSettingsChanged(settings)) }
            .launchIn(viewModelScope)

        observeWallpaperStorageUseCase()
            .map { wallpapers -> wallpapers.sumOf { it.bytes } }
            .distinctUntilChanged()
            .flowOn(dispatchersProvider.io)
            .onEach { bytes -> onEvent(SettingsEvent.OnStorageCounted(bytes)) }
            .catch { Timber.e(it, "Can't count the wallpapers' storage") }
            .launchIn(viewModelScope)

        // One check at a time, so an older answer never lands after a newer one. The first one doesn't
        // wait for the screen's resume, which may come only after its enter transition. Whether Set has a
        // screen to open comes with it, so the row shows its button or the phone's settings at once.
        merge(checkRequests, liveWallpaperController.wallpaperChanges())
            .onStart { emit(Unit) }
            .conflate()
            .map {
                SettingsEvent.OnWallpaperChecked(
                    isSet = liveWallpaperController.isWallpaperSet(),
                    hasPicker = liveWallpaperController.wallpaperPickers().isNotEmpty(),
                )
            }
            .flowOn(dispatchersProvider.io)
            .onEach(::onEvent)
            .launchIn(viewModelScope)
    }

    private fun update(transform: (AppSettings) -> AppSettings) = appSettings.update(transform)

    /** The first system screen this phone has to set Wallper with, after its notice the first time. */
    private fun openWallpaperPicker() {
        if (pickerJob?.isActive == true) return
        pickerJob = viewModelScope.launch {
            val picker = withContext(dispatchersProvider.io) { liveWallpaperController.wallpaperPickers().firstOrNull() }
            when {
                picker == null -> {
                    Timber.e("No screen on this phone to set a live wallpaper")
                    onEvent(SettingsEvent.OnNoWallpaperPicker)
                }
                pickerNoticeMemory.isDue(picker) -> onEvent(SettingsEvent.OnPickerNoticeDue(picker))
                else -> open(picker)
            }
        }
    }

    private fun open(picker: WallpaperPicker) =
        onEvent(SettingsEvent.OpenWallpaperPicker(picker) { liveWallpaperController.createPickerIntent(picker) })

    private fun sendReport() {
        if (reportJob?.isActive == true) return
        reportJob = viewModelScope.launch {
            try {
                onEvent(SettingsEvent.ShareReport(createReportUseCase()))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.e(error, "Can't create a report")
                onEvent(SettingsEvent.OnReportFailed)
            }
        }
    }
}
