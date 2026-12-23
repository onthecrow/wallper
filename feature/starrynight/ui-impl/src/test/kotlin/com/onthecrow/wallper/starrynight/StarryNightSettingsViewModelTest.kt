package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.core.engine.WallpaperSettings
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.haptics.Haptics
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import com.onthecrow.wallper.starrynight.source.StarryNightSettingsSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

@OptIn(ExperimentalCoroutinesApi::class)
class StarryNightSettingsViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val stored = StarryNightSettings(firstPage = PaintingCrop(0.6f))
    private val source = FakeSettingsSource(stored)
    private val wallpaper = FakeWallpaperSettings()
    private val navigator = FakeNavigator()
    private var ticks = 0
    private var isDebuggable = false
    private val haptics = object : Haptics {
        override fun tick() {
            ticks++
        }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel() =
        StarryNightSettingsViewModel(StarryNightSettingsReducer(), source, wallpaper, navigator, haptics, debugBuild = { isDebuggable })

    @Test
    fun `changes are a draft until Save stores them and closes the screen`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        assertEquals(stored, viewModel.state.value.settings)

        viewModel.onEvent(StarryNightSettingsEvent.OnPositionChange(0.1f))
        assertTrue(viewModel.state.value.hasChanges)
        assertEquals(stored, source.settings.value)

        val draft = viewModel.state.value.settings
        viewModel.onEvent(StarryNightSettingsEvent.OnSaveClick(draft))
        assertEquals(draft, source.settings.value)
        assertFalse(viewModel.state.value.hasChanges)
        assertEquals(1, navigator.backs)
    }

    @Test
    fun `the editor's save stores the draft and leaves the screen to the editor`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.onEvent(StarryNightSettingsEvent.OnPositionChange(0.1f))
        val draft = viewModel.state.value.settings

        viewModel.onEvent(StarryNightSettingsEvent.OnStore(draft))

        assertEquals(draft, source.settings.value)
        assertFalse(viewModel.state.value.hasChanges)
        assertEquals(0, navigator.backs)
    }

    @Test
    fun `leaving with changes asks first, without any it leaves`() = runTest(dispatcher) {
        createViewModel().onEvent(StarryNightSettingsEvent.OnCloseClick)
        assertEquals(1, navigator.backs)

        val viewModel = createViewModel()
        viewModel.onEvent(StarryNightSettingsEvent.OnPositionChange(0.1f))
        viewModel.onEvent(StarryNightSettingsEvent.OnCloseClick)
        assertTrue(viewModel.state.value.asksLeave)
        assertEquals(1, navigator.backs)

        viewModel.onEvent(StarryNightSettingsEvent.OnLeaveDismiss)
        assertFalse(viewModel.state.value.asksLeave)

        viewModel.onEvent(StarryNightSettingsEvent.OnCloseClick)
        viewModel.onEvent(StarryNightSettingsEvent.OnLeaveConfirm)
        assertEquals(2, navigator.backs)
        assertEquals(stored, source.settings.value)
    }

    @Test
    fun `whether the wallpaper moves with the pages is the app's setting`() = runTest(dispatcher) {
        assertEquals(false, createViewModel().state.value.movesWithPages)

        wallpaper.settings.value = WallpaperSettings(scrollsWithPages = true)
        val state = createViewModel().state.value
        assertEquals(true, state.movesWithPages)
        assertEquals(PaintingFrame.FIRST_PAGE, state.frame)
    }

    @Test
    fun `a snap ticks`() = runTest(dispatcher) {
        createViewModel().onEvent(StarryNightSettingsEvent.OnCropSnapped)
        assertEquals(1, ticks)
    }

    @Test
    fun `only a debuggable build has the gear`() = runTest(dispatcher) {
        assertFalse(createViewModel().state.value.isDebugBuild)
        isDebuggable = true
        assertTrue(createViewModel().state.value.isDebugBuild)
    }

    private class FakeSettingsSource(initial: StarryNightSettings) : StarryNightSettingsSource {
        override val settings = MutableStateFlow(initial)
        override fun update(settings: StarryNightSettings) {
            this.settings.value = settings
        }
    }

    private class FakeWallpaperSettings : WallpaperSettingsSource {
        override val settings = MutableStateFlow(WallpaperSettings())
    }

    private class FakeNavigator : Navigator {
        var backs = 0
            private set

        override fun navigate(destination: Destination) = Unit
        override fun navigateBack() {
            backs++
        }
    }
}
