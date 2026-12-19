package com.onthecrow.wallper.settings

import android.content.Intent
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.engine.LiveWallpaperController
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.model.VideoPlayback
import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.settings.domain.CreateReportUseCase
import com.onthecrow.wallper.settings.domain.ThemeMode
import com.onthecrow.wallper.settings.domain.WallpaperPickerNoticeMemory
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpaperStorageUseCase
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.domain.model.WallpaperStorage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val controller = FakeLiveWallpaperController()
    private val pickerNotices = FakePickerNoticeMemory()
    private val navigator = FakeNavigator()
    private val appSettings = MutableStateFlow(AppSettings())
    private val storage = MutableStateFlow<List<WallpaperStorage>>(emptyList())
    private var reportResult = Result.success("cache/reports/wallper-report.txt")
    private var reports = 0
    private var isDebuggable = false

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel() = SettingsViewModel(
        reducer = SettingsReducer(),
        liveWallpaperController = controller,
        appSettings = object : AppSettingsSource {
            override val settings = appSettings
            override fun update(transform: (AppSettings) -> AppSettings) = appSettings.update(transform)
        },
        observeWallpaperStorageUseCase = object : ObserveWallpaperStorageUseCase {
            override fun invoke(): Flow<List<WallpaperStorage>> = storage
        },
        createReportUseCase = object : CreateReportUseCase {
            override suspend fun invoke(): String = reportResult.getOrThrow().also { reports++ }
        },
        pickerNoticeMemory = pickerNotices,
        navigator = navigator,
        dispatchersProvider = TestDispatchers(dispatcher),
        debugBuild = { isDebuggable },
    )

    @Test
    fun `settings come from the store and changes go back to it`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(SettingsEvent.OnSaveBatteryChange(true))
        viewModel.onEvent(SettingsEvent.OnScrollWithPagesChange(true))
        viewModel.onEvent(SettingsEvent.OnActivateNewWallpapersChange(false))
        viewModel.onEvent(SettingsEvent.OnDynamicColorChange(false))
        viewModel.onEvent(SettingsEvent.OnShareUsageAndCrashDataChange(false))
        viewModel.onEvent(SettingsEvent.OnPlaybackSelect(VideoPlayback.ONCE))
        viewModel.onEvent(SettingsEvent.OnThemeSelect(ThemeMode.DARK))
        viewModel.onEvent(SettingsEvent.OnSeriesSwitchSelect(SeriesSwitch.WARM_ENGINES))

        val expected = AppSettings(
            videoPlayback = VideoPlayback.ONCE,
            pauseVideoToSaveBattery = true,
            scrollVideoWithPages = true,
            activateNewWallpapers = false,
            theme = ThemeMode.DARK,
            dynamicColor = false,
            shareUsageAndCrashData = false,
            seriesSwitch = SeriesSwitch.WARM_ENGINES,
        )
        assertEquals(expected, appSettings.value)
        assertEquals(expected, viewModel.state.value.settings)
    }

    @Test
    fun `only a debuggable build shows what is tried out`() = runTest(dispatcher) {
        assertFalse(createViewModel().state.value.isDebugBuild)

        isDebuggable = true
        assertTrue(createViewModel().state.value.isDebugBuild)
    }

    @Test
    fun `storage shows what every wallpaper takes together`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        assertEquals(0, viewModel.state.value.storageBytes)

        storage.value = listOf(storageOf(id = 1, bytes = 100), storageOf(id = 2, bytes = 50))
        assertEquals(150, viewModel.state.value.storageBytes)

        viewModel.onEvent(SettingsEvent.OnStorageClick)
        assertEquals(listOf<Destination>(StorageDestination), navigator.destinations)

        viewModel.onEvent(SettingsEvent.OnFeedbackClick)
        assertEquals(listOf(StorageDestination, FeedbackDestination), navigator.destinations)
    }

    @Test
    fun `a report is shared once it is written`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(SettingsEvent.OnSendReportClick)

        assertTrue(SettingsEvent.ShareReport("cache/reports/wallper-report.txt") in events)
        assertEquals(false, viewModel.state.value.isReportInProgress)
        assertEquals(1, reports)
    }

    @Test
    fun `a report that can't be written is reported to the screen`() = runTest(dispatcher) {
        reportResult = Result.failure(IOException("disk full"))
        val viewModel = createViewModel()
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(SettingsEvent.OnSendReportClick)

        assertTrue(SettingsEvent.OnReportFailed in events)
        assertEquals(false, viewModel.state.value.isReportInProgress)
    }

    @Test
    fun `the wallpaper is checked as soon as the screen opens`() = runTest(dispatcher) {
        controller.isSet = true
        val viewModel = createViewModel()

        assertEquals(true, viewModel.state.value.isWallpaperSet)
        assertEquals(1, controller.checks)
    }

    @Test
    fun `the wallpaper is checked again whenever the screen returns`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        assertEquals(false, viewModel.state.value.isWallpaperSet)

        // Set in the system picker, then back to the screen.
        controller.isSet = true
        viewModel.onEvent(SettingsEvent.OnResume)
        assertEquals(true, viewModel.state.value.isWallpaperSet)
        assertEquals(2, controller.checks)
    }

    @Test
    fun `a new wallpaper while the screen is open is checked again`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        controller.isSet = true
        controller.changes.emit(Unit)
        assertEquals(true, viewModel.state.value.isWallpaperSet)

        controller.isSet = false
        controller.changes.emit(Unit)
        assertEquals(false, viewModel.state.value.isWallpaperSet)
    }

    @Test
    fun `the first time Set opens a screen, its notice comes first`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(SettingsEvent.OnSetWallpaperClick)

        assertEquals(WallpaperPicker.PREVIEW, viewModel.state.value.pickerNotice)
        assertTrue(events.none { it is SettingsEvent.OpenWallpaperPicker })
    }

    @Test
    fun `continue opens the screen, and its notice doesn't come again`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(SettingsEvent.OnSetWallpaperClick)
        viewModel.onEvent(SettingsEvent.OnPickerNoticeContinue(WallpaperPicker.PREVIEW))
        viewModel.onEvent(SettingsEvent.OnSetWallpaperClick)

        assertEquals(setOf(WallpaperPicker.PREVIEW), pickerNotices.shown)
        assertEquals(null, viewModel.state.value.pickerNotice)
        assertEquals(
            listOf(WallpaperPicker.PREVIEW, WallpaperPicker.PREVIEW),
            events.filterIsInstance<SettingsEvent.OpenWallpaperPicker>().map { it.picker },
        )
    }

    @Test
    fun `a cancelled notice comes again`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(SettingsEvent.OnSetWallpaperClick)
        viewModel.onEvent(SettingsEvent.OnDialogDismiss)
        assertEquals(null, viewModel.state.value.pickerNotice)

        viewModel.onEvent(SettingsEvent.OnSetWallpaperClick)
        assertEquals(WallpaperPicker.PREVIEW, viewModel.state.value.pickerNotice)
        assertTrue(pickerNotices.shown.isEmpty())
    }

    @Test
    fun `a phone without the preview gets the list of live wallpapers, with a notice of its own`() = runTest(dispatcher) {
        controller.pickers = listOf(WallpaperPicker.LIVE_WALLPAPERS)
        pickerNotices.shown += WallpaperPicker.PREVIEW
        val viewModel = createViewModel()

        viewModel.onEvent(SettingsEvent.OnSetWallpaperClick)

        assertEquals(WallpaperPicker.LIVE_WALLPAPERS, viewModel.state.value.pickerNotice)
    }

    @Test
    fun `a phone with no screen to set a live wallpaper has no Set`() = runTest(dispatcher) {
        controller.pickers = emptyList()

        val viewModel = createViewModel()

        assertEquals(false, viewModel.state.value.isWallpaperSet)
        assertFalse(viewModel.state.value.hasWallpaperPicker)
    }

    @Test
    fun `a phone with no screen to set a live wallpaper says so`() = runTest(dispatcher) {
        controller.pickers = emptyList()
        val viewModel = createViewModel()
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(SettingsEvent.OnSetWallpaperClick)

        assertTrue(SettingsEvent.OnNoWallpaperPicker in events)
        assertEquals(null, viewModel.state.value.pickerNotice)
    }

    @Test
    fun `back leaves the screen`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(SettingsEvent.OnBackClick)

        assertEquals(1, navigator.backs)
    }

    private class FakeLiveWallpaperController : LiveWallpaperController {
        var isSet = false
        var checks = 0
        val changes = MutableSharedFlow<Unit>()
        var pickers = listOf(WallpaperPicker.PREVIEW, WallpaperPicker.LIVE_WALLPAPERS)
        override fun wallpaperPickers() = pickers
        override fun createPickerIntent(picker: WallpaperPicker): Intent = error("only the screen makes an Intent")
        override fun isSupported(wallpaper: BuiltInWallpaper) = true
        override fun isWallpaperSet(): Boolean {
            checks++
            return isSet
        }
        override fun wallpaperChanges(): Flow<Unit> = changes
    }

    private class FakePickerNoticeMemory : WallpaperPickerNoticeMemory {
        val shown = mutableSetOf<WallpaperPicker>()
        override suspend fun isDue(picker: WallpaperPicker) = picker !in shown
        override fun markShown(picker: WallpaperPicker) { shown += picker }
    }

    private class FakeNavigator : Navigator {
        var backs = 0
        val destinations = mutableListOf<Destination>()
        override fun navigate(destination: Destination) { destinations += destination }
        override fun navigateBack() { backs++ }
    }

    private fun storageOf(id: Int, bytes: Long) = WallpaperStorage(
        wallpaper = Wallpaper.ProcessedVideo(id = id, path = "processed-$id", thumbnailPath = "thumbnail-$id", isActive = false),
        bytes = bytes,
    )

    private class TestDispatchers(dispatcher: CoroutineDispatcher) : DispatchersProvider {
        override val main = dispatcher
        override val io = dispatcher
        override val default = dispatcher
    }
}
