package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.designsystem.component.tint.TintChoice
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StarryNightSettingsReducerTest {

    private val reducer = StarryNightSettingsReducer()

    @Test
    fun `what the fingers leave is the part of the frame on the screen only`() {
        val crop = PaintingCrop(0.6f, 0.5f, 2f, 15f)
        val moved = StarryNightSettingsState().after(StarryNightSettingsEvent.OnCropChange(crop))
        assertEquals(StarryNightSettings(firstPage = crop), moved.settings)
        assertTrue(moved.crop.isNear(crop))
        assertTrue(moved.canReset)

        val last = moved.after(
            StarryNightSettingsEvent.OnFrameClick(PaintingFrame.LAST_PAGE),
            StarryNightSettingsEvent.OnCropChange(PaintingCrop(0.4f)),
        )
        assertEquals(moved.settings.copy(lastPage = PaintingCrop(0.4f)), last.settings)
    }

    @Test
    fun `a touch that moves nothing chooses nothing`() {
        val state = StarryNightSettingsState().after(StarryNightSettingsEvent.OnFrameClick(PaintingFrame.LAST_PAGE))
        val touched = state.after(StarryNightSettingsEvent.OnCropChange(state.crop.copy(x = state.crop.x + 1e-5f)))
        assertEquals(state, touched)
        assertFalse(touched.hasChanges)
    }

    @Test
    fun `a move across keeps the zoom, the turn and the other frames`() {
        val state = StarryNightSettingsState().after(
            StarryNightSettingsEvent.OnCropChange(PaintingCrop(0.6f, 0.5f, 2f, 15f)),
            StarryNightSettingsEvent.OnPositionChange(0.8f),
        )
        assertEquals(0.8f, state.position, 1e-4f)
        assertTrue(state.crop.copy(x = 0.6f).isNear(PaintingCrop(0.6f, 0.5f, 2f, 15f)))
        assertNull(state.settings.lastPage)
        assertNull(state.settings.still)
    }

    @Test
    fun `a step is a tenth of a percent, from a whole one to the next`() {
        val state = StarryNightSettingsState().after(StarryNightSettingsEvent.OnPositionChange(0.37942f))
        assertEquals(0.38f, state.after(StarryNightSettingsEvent.OnPositionStep(1)).position, 1e-5f)
        assertEquals(0.378f, state.after(StarryNightSettingsEvent.OnPositionStep(-1)).position, 1e-5f)

        var stepped = state
        repeat(100) { stepped = stepped.after(StarryNightSettingsEvent.OnPositionStep(1)) }
        assertEquals(0.479f, stepped.position, 1e-5f)
    }

    @Test
    fun `a screen as wide as the painting has nowhere to move it`() {
        val state = StarryNightSettingsState().after(StarryNightSettingsEvent.OnFitChanged(PaintingFit(2400, 1080)))
        val moved = state.after(StarryNightSettingsEvent.OnPositionChange(1f), StarryNightSettingsEvent.OnPositionStep(1))
        assertEquals(state, moved)
        assertFalse(moved.hasChanges)
    }

    @Test
    fun `the frame is the first page's, whichever way the wallpaper works`() {
        val state = StarryNightSettingsState()
        assertEquals(PaintingFrame.FIRST_PAGE, state.frame)
        assertNull(state.isInUse)

        for (moves in listOf(true, false)) {
            val known = state.after(StarryNightSettingsEvent.OnMovesWithPagesChanged(moves))
            assertEquals(PaintingFrame.FIRST_PAGE, known.frame)
            // Without a place of its own, a picture that stays has the first page's.
            assertEquals(true, known.isInUse)
            val apart = known.copy(settings = known.settings.copy(still = PaintingCrop(x = 0.7f)))
            assertEquals(moves, apart.isInUse)
            val still = known.after(StarryNightSettingsEvent.OnFrameClick(PaintingFrame.STILL))
            assertEquals(!moves, still.isInUse)
            assertFalse(still.hasChanges)
        }
    }

    @Test
    fun `the gear's panel is closed at first and closing it leaves the first page in the frame`() {
        val state = StarryNightSettingsState(isDebugBuild = true)
        assertFalse(state.showsDebug)

        val last = state.after(StarryNightSettingsEvent.OnDebugClick, StarryNightSettingsEvent.OnFrameClick(PaintingFrame.LAST_PAGE))
        assertTrue(last.showsDebug)
        assertEquals(PaintingFrame.LAST_PAGE, last.frame)

        val closed = last.after(StarryNightSettingsEvent.OnDebugClick)
        assertFalse(closed.showsDebug)
        assertEquals(PaintingFrame.FIRST_PAGE, closed.frame)
    }

    @Test
    fun `the draft follows the store until something is changed in it`() {
        val stored = StarryNightSettings(firstPage = PaintingCrop(0.6f))
        val followed = StarryNightSettingsState().after(StarryNightSettingsEvent.OnSettingsChanged(stored))
        assertEquals(stored, followed.settings)
        assertFalse(followed.hasChanges)

        val changed = followed.after(StarryNightSettingsEvent.OnPositionChange(0f))
        val kept = changed.after(StarryNightSettingsEvent.OnSettingsChanged(StarryNightSettings()))
        assertEquals(changed.settings, kept.settings)
        assertTrue(kept.hasChanges)
    }

    @Test
    fun `reset gives every frame its own part back`() {
        val settings = StarryNightSettings(PaintingCrop(0.6f), PaintingCrop(0.2f), PaintingCrop(0.8f))
        val state = StarryNightSettingsState(settings = settings, frame = PaintingFrame.LAST_PAGE)
        assertTrue(state.canReset)
        val reset = state.after(StarryNightSettingsEvent.OnResetClick)
        assertEquals(StarryNightSettings(), reset.settings)
        assertEquals(PaintingFrame.LAST_PAGE, reset.frame)
        assertTrue(reset.hasChanges)
        assertFalse(reset.canReset)
    }

    @Test
    fun `how the painting is drawn is changed on its own, and reset leaves it too`() {
        val smaller = PaintingSpeedups(paintsSmaller = true)
        val state = StarryNightSettingsState(settings = StarryNightSettings(firstPage = PaintingCrop(0.6f)))
            .after(StarryNightSettingsEvent.OnSpeedupsChange(smaller))
        assertEquals(StarryNightSettings(firstPage = PaintingCrop(0.6f), speedups = smaller), state.settings)

        val reset = state.after(StarryNightSettingsEvent.OnResetClick)
        assertEquals(StarryNightSettings(speedups = smaller), reset.settings)
        assertFalse(reset.canReset)
    }

    @Test
    fun `only the switch switches the tint, and it brings the picked colour back`() {
        val green = HsvColor(hue = 120f, saturation = 1f, value = 1f, alpha = 0.4f)
        val picked = StarryNightSettingsState().after(StarryNightSettingsEvent.OnTintClick, StarryNightSettingsEvent.OnTintColorChange(green))
        assertTrue(picked.showsTint)
        assertEquals(TintChoice(isOn = false, color = green), picked.tint)
        assertFalse(picked.hasChanges)

        val on = picked.after(StarryNightSettingsEvent.OnTintToggle)
        assertEquals(StarryNightSettings(tintArgb = green.toArgb()), on.settings)
        assertTrue(on.canReset)

        val off = on.after(StarryNightSettingsEvent.OnTintToggle)
        assertNull(off.settings.tint)
        assertFalse(off.hasChanges)
        assertEquals(on, off.after(StarryNightSettingsEvent.OnTintToggle))
    }

    @Test
    fun `a stored tint opens switched on, and reset takes it away`() {
        val stored = StarryNightSettings(tintArgb = 0x66102030)
        val opened = StarryNightSettingsState(settings = stored)
        assertEquals(stored.tint, opened.tint.tint)
        assertFalse(opened.hasChanges)
        assertEquals(stored.tint, StarryNightSettingsState().after(StarryNightSettingsEvent.OnSettingsChanged(stored)).tint.tint)

        val reset = opened.after(StarryNightSettingsEvent.OnResetClick)
        assertEquals(StarryNightSettings(), reset.settings)
        assertEquals(TintChoice(), reset.tint)
        assertFalse(reset.canReset)
    }

    @Test
    fun `leaving closes the tint's picker first`() {
        val open = StarryNightSettingsState().after(StarryNightSettingsEvent.OnTintClick, StarryNightSettingsEvent.OnTintToggle)
        val closed = open.after(StarryNightSettingsEvent.OnCloseClick)
        assertFalse(closed.showsTint)
        assertFalse(closed.asksLeave)
        assertTrue(closed.after(StarryNightSettingsEvent.OnCloseClick).asksLeave)
    }

    @Test
    fun `one panel is open at a time`() {
        val debug = StarryNightSettingsState(isDebugBuild = true)
            .after(StarryNightSettingsEvent.OnTintClick, StarryNightSettingsEvent.OnDebugClick, StarryNightSettingsEvent.OnFrameClick(PaintingFrame.LAST_PAGE))
        assertTrue(debug.showsDebug)
        assertFalse(debug.showsTint)

        val tint = debug.after(StarryNightSettingsEvent.OnTintClick)
        assertFalse(tint.showsDebug)
        assertTrue(tint.showsTint)
        assertEquals(PaintingFrame.FIRST_PAGE, tint.frame)
    }

    private fun StarryNightSettingsState.after(vararg events: StarryNightSettingsEvent) = runBlocking {
        events.fold(this@after) { state, event -> reducer.reduce(state, event) }
    }
}
