package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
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
    fun `a move changes the place of the frame on the screen only`() {
        val moved = StarryNightSettingsState().after(StarryNightSettingsEvent.OnPositionChange(0.8f))
        assertEquals(0.8f, moved.position, 1e-5f)
        assertEquals(StarryNightSettings(stillPlace = moved.settings.stillPlace), moved.settings)

        val last = moved.after(
            StarryNightSettingsEvent.OnFrameClick(PaintingFrame.LAST_PAGE),
            StarryNightSettingsEvent.OnPositionChange(0.2f),
        )
        assertEquals(0.2f, last.position, 1e-5f)
        assertEquals(moved.settings.stillPlace, last.settings.stillPlace)
        assertNull(last.settings.firstPagePlace)
    }

    @Test
    fun `a drag goes on from where the last one was and stops at the painting's edges`() {
        val state = StarryNightSettingsState().after(StarryNightSettingsEvent.OnPositionChange(0.5f))
        val dragged = state.after(StarryNightSettingsEvent.OnDrag(0.1f), StarryNightSettingsEvent.OnDrag(0.05f))
        assertEquals(0.65f, dragged.position, 1e-5f)
        assertEquals(1f, dragged.after(StarryNightSettingsEvent.OnDrag(3f)).position, 1e-5f)
        assertEquals(0f, dragged.after(StarryNightSettingsEvent.OnDrag(-3f)).position, 1e-5f)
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
    fun `the screen opens on the way the wallpaper works, until the user picks another`() {
        val state = StarryNightSettingsState()
        assertNull(state.isInUse)

        val moving = state.after(StarryNightSettingsEvent.OnMovesWithPagesChanged(true))
        assertEquals(PaintingFrame.FIRST_PAGE, moving.frame)
        assertEquals(true, moving.isInUse)

        val picked = moving.after(StarryNightSettingsEvent.OnFrameClick(PaintingFrame.STILL))
        assertEquals(false, picked.isInUse)
        assertEquals(PaintingFrame.STILL, picked.after(StarryNightSettingsEvent.OnMovesWithPagesChanged(true)).frame)
        assertEquals(true, picked.after(StarryNightSettingsEvent.OnMovesWithPagesChanged(false)).isInUse)
        assertFalse(picked.hasChanges)
    }

    @Test
    fun `the draft follows the store until something is changed in it`() {
        val stored = StarryNightSettings(stillPlace = 0.6f)
        val followed = StarryNightSettingsState().after(StarryNightSettingsEvent.OnSettingsChanged(stored))
        assertEquals(stored, followed.settings)
        assertFalse(followed.hasChanges)

        val changed = followed.after(StarryNightSettingsEvent.OnPositionChange(0f))
        val kept = changed.after(StarryNightSettingsEvent.OnSettingsChanged(StarryNightSettings()))
        assertEquals(changed.settings, kept.settings)
        assertTrue(kept.hasChanges)
    }

    @Test
    fun `reset gives every frame its own place back`() {
        val state = StarryNightSettingsState(settings = StarryNightSettings(0.6f, 0.2f, 0.8f), frame = PaintingFrame.LAST_PAGE)
        val reset = state.after(StarryNightSettingsEvent.OnResetClick)
        assertEquals(StarryNightSettings(), reset.settings)
        assertEquals(PaintingFrame.LAST_PAGE, reset.frame)
        assertTrue(reset.hasChanges)
    }

    private fun StarryNightSettingsState.after(vararg events: StarryNightSettingsEvent) = runBlocking {
        events.fold(this@after) { state, event -> reducer.reduce(state, event) }
    }
}
