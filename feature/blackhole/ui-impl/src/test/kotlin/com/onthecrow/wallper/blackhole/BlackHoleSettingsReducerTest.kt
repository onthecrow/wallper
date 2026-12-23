package com.onthecrow.wallper.blackhole

import com.onthecrow.wallper.blackhole.model.PictureLayer
import com.onthecrow.wallper.blackhole.model.SettingsSlider
import com.onthecrow.wallper.blackhole.physics.BlackHoleSettings
import com.onthecrow.wallper.blackhole.physics.LensTableKey
import com.onthecrow.wallper.blackhole.physics.LensTables
import com.onthecrow.wallper.blackhole.physics.QualitySetting
import com.onthecrow.wallper.blackhole.physics.StarMath
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class BlackHoleSettingsReducerTest {

    private val reducer = BlackHoleSettingsReducer()

    @Test
    fun `switches and choices show up at once`() = runTest {
        var state = BlackHoleSettingsState()
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnQualityChange(QualitySetting.HIGH))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnGyroToggle(false))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnLauncherToggle(false))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnOrbitToggle(false))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnDopplerToggle(true))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnOpacityFalloffToggle(false))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnIdleFpsChange(24))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnOptimizedRenderingToggle(false))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnLensCustomToggle(true))

        assertEquals(
            BlackHoleSettings(
                quality = QualitySetting.HIGH,
                gyroEnabled = false,
                launcherEnabled = false,
                orbitEnabled = false,
                dopplerEnabled = true,
                diskOpacityFalloff = false,
                idleFps = 24,
                optimizedRendering = false,
                lensCustom = true,
            ),
            state.settings,
        )
        assertFalse(state.params.frames.optimizedShaders)
    }

    @Test
    fun `a dragged slider moves its setting, clamped to the range`() = runTest {
        var state = reducer.reduce(BlackHoleSettingsState(), BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.DISTANCE, 41.5))
        assertEquals(41.5, state.settings.cameraDistance)

        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.ELEVATION, 90.0))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.ORBIT_PERIOD, 10.0))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.DOPPLER_STRENGTH, 0.25))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.DISK_ROLL, -90.0))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.DISK_SPEED, 2.5))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.STAR_COUNT, 0.5))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.LENS_STRENGTH, 3.0))

        assertEquals(BlackHoleSettings.ROLL_RANGE.start, state.settings.diskRollDeg)
        assertEquals(2.5, state.settings.diskSpeed)
        assertEquals(0.5, state.settings.starCount)
        assertEquals(BlackHoleSettings.LENS_STRENGTH_RANGE.endInclusive, state.settings.lensStrength)
        assertEquals(BlackHoleSettings.ELEVATION_RANGE.endInclusive, state.settings.elevationDeg)
        assertEquals(BlackHoleSettings.ORBIT_RANGE.start, state.settings.orbitPeriodSec)
        assertEquals(0.25, state.settings.dopplerStrength)
    }

    @Test
    fun `the store replaces what is shown until something is changed here`() = runTest {
        val stored = BlackHoleSettings(starSeed = 42, cameraDistance = 50.0)
        val untouched = BlackHoleSettingsState(settings = BlackHoleSettings(cameraDistance = 25.0), isDebugAvailable = true)

        assertEquals(
            BlackHoleSettingsState(settings = stored, isDebugAvailable = true),
            reducer.reduce(untouched, BlackHoleSettingsEvent.OnSettingsChanged(stored)),
        )

        // A draft stays, and is still a change against what is stored now.
        val draft = reducer.reduce(untouched, BlackHoleSettingsEvent.OnGyroToggle(false))
        val later = reducer.reduce(draft, BlackHoleSettingsEvent.OnSettingsChanged(stored))
        assertEquals(draft.settings, later.settings)
        assertEquals(stored, later.saved)
        assertTrue(later.hasChanges)
    }

    @Test
    fun `the buttons that only the ViewModel acts on change nothing`() = runTest {
        val initial = BlackHoleSettingsState()

        listOf(
            BlackHoleSettingsEvent.OnShuffleStarsClick,
            BlackHoleSettingsEvent.OnDebugClick,
        ).forEach { event -> assertSame(initial, reducer.reduce(initial, event)) }
    }

    @Test
    fun `a drag is known until it ends`() = runTest {
        val dragged = reducer.reduce(BlackHoleSettingsState(), BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.DISTANCE, 40.0))

        assertTrue(dragged.isSliderDragged)
        assertFalse(reducer.reduce(dragged, BlackHoleSettingsEvent.OnSliderChangeFinished(SettingsSlider.DISTANCE)).isSliderDragged)
    }

    @Test
    fun `reset and a new sky change the draft only`() = runTest {
        val stored = BlackHoleSettings(cameraDistance = 30.0, starSeed = 7)
        val initial = BlackHoleSettingsState(settings = stored)

        val reset = reducer.reduce(initial, BlackHoleSettingsEvent.OnResetClick)
        assertEquals(BlackHoleSettings(), reset.settings)
        assertEquals(stored, reset.saved)

        assertEquals(9, reducer.reduce(initial, BlackHoleSettingsEvent.OnStarSeedPicked(9)).settings.starSeed)
        // The same seed again would be the same sky.
        assertEquals(8, reducer.reduce(initial, BlackHoleSettingsEvent.OnStarSeedPicked(7)).settings.starSeed)
    }

    @Test
    fun `saved, the draft is what is stored, and leaving with a draft asks first`() = runTest {
        val draft = reducer.reduce(BlackHoleSettingsState(), BlackHoleSettingsEvent.OnGyroToggle(false))
        assertTrue(draft.hasChanges)

        val saved = reducer.reduce(draft, BlackHoleSettingsEvent.OnSaveClick(draft.settings))
        assertFalse(saved.hasChanges)
        assertTrue(saved.isClosed)
        val stored = reducer.reduce(draft, BlackHoleSettingsEvent.OnStore(draft.settings))
        assertFalse(stored.hasChanges)
        assertFalse(stored.isClosed)

        assertTrue(reducer.reduce(BlackHoleSettingsState(), BlackHoleSettingsEvent.OnCloseClick).isClosed)
        val asked = reducer.reduce(draft, BlackHoleSettingsEvent.OnCloseClick)
        assertTrue(asked.asksLeave)
        assertFalse(asked.isClosed)
        assertFalse(reducer.reduce(asked, BlackHoleSettingsEvent.OnLeaveDismiss).asksLeave)
        assertTrue(reducer.reduce(asked, BlackHoleSettingsEvent.OnLeaveConfirm).isClosed)
    }

    @Test
    fun `layers, freezing and preview reports land in the state`() = runTest {
        var state = reducer.reduce(BlackHoleSettingsState(), BlackHoleSettingsEvent.OnLayerToggle(PictureLayer.HAZE, false))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnFreezeTimeToggle(true))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnFrameStats(fps = 59.0, gpuMs = 3.5))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnRenderFailure("lens.frag: error"))

        assertFalse(state.settings.hazeEnabled)
        assertFalse(state.params.haze.enabled)
        assertTrue(state.toPreviewConfig().isTimeFrozen)
        assertEquals(59.0, state.fps)
        assertEquals(3.5, state.gpuMs)
        assertEquals("lens.frag: error", state.renderFailure)
    }

    @Test
    fun `sharpness sets star size and widening together, the sliders fine-tune them`() = runTest {
        var state = reducer.reduce(BlackHoleSettingsState(), BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.STAR_SHARPNESS, 1.0))

        assertEquals(StarMath.sizePx(1.0), state.settings.starSizePx)
        assertEquals(StarMath.footprintWidening(1.0), state.settings.starWidening)
        assertEquals(1.0, SettingsSlider.STAR_SHARPNESS.value(state.settings), 1e-12)

        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.STAR_WIDENING, 0.2))
        state = reducer.reduce(state, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.FOV, 70.0))

        assertEquals(0.2, state.settings.starWidening)
        assertEquals(StarMath.sizePx(1.0), state.settings.starSizePx)
        assertEquals(70.0, state.params.camera.fovYDeg)
    }

    @Test
    fun `the gear's settings are closed at first, open and close`() = runTest {
        assertFalse(BlackHoleSettingsState().isPanelExpanded)
        val open = reducer.reduce(BlackHoleSettingsState(), BlackHoleSettingsEvent.OnPanelToggle)

        assertTrue(open.isPanelExpanded)
        assertFalse(reducer.reduce(open, BlackHoleSettingsEvent.OnPanelToggle).isPanelExpanded)
    }

    @Test
    fun `advanced settings start closed and open on demand`() = runTest {
        val initial = BlackHoleSettingsState()
        assertFalse(initial.isAdvancedExpanded)

        val open = reducer.reduce(initial, BlackHoleSettingsEvent.OnAdvancedToggle)

        assertTrue(open.isAdvancedExpanded)
        assertFalse(reducer.reduce(open, BlackHoleSettingsEvent.OnAdvancedToggle).isAdvancedExpanded)
    }

    @Test
    fun `params and the wanted tables follow the settings`() = runTest {
        val initial = BlackHoleSettingsState()

        val moved = reducer.reduce(initial, BlackHoleSettingsEvent.OnSliderChange(SettingsSlider.DISTANCE, 40.0))

        assertEquals(40.0, moved.params.camera.distance)
        assertEquals(40.0, moved.wantedTablesKey.cameraDistance)
        assertEquals(moved.settings.previewTablesKey(), moved.wantedTablesKey)
        // The store echoing what is shown changes what is shown in nothing.
        assertEquals(moved.settings, reducer.reduce(moved, BlackHoleSettingsEvent.OnSettingsChanged(moved.settings)).settings)
    }

    @Test
    fun `tables for another key than the wanted one are dropped`() = runTest {
        val initial = BlackHoleSettingsState()
        val stale = initial.wantedTablesKey.copy(cameraDistance = 50.0)
        val tables = LensTables(LensTableKey(50.0, 1, 1, 7.0), FloatArray(2), FloatArray(2))

        assertSame(initial, reducer.reduce(initial, BlackHoleSettingsEvent.OnTablesLoaded(stale, tables)))
        assertFalse(reducer.reduce(initial, BlackHoleSettingsEvent.OnTablesLoaded(initial.wantedTablesKey, tables)).isTablesLoading)
    }
}
