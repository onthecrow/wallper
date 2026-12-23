package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.core.designsystem.component.tint.TintChoice
import com.onthecrow.wallper.core.mvi.Reducer
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * User changes show up at once, in a draft; they are the wallpaper's once Save stores them, and the store echoes
 * them back through [StarryNightSettingsEvent.OnSettingsChanged].
 */
internal class StarryNightSettingsReducer @Inject constructor() :
    Reducer<StarryNightSettingsState, StarryNightSettingsEvent> {

    override suspend fun reduce(state: StarryNightSettingsState, event: StarryNightSettingsEvent): StarryNightSettingsState =
        when (event) {
            // Until something is changed here the draft is what is stored, whoever stores it.
            is StarryNightSettingsEvent.OnSettingsChanged ->
                (if (state.hasChanges) state else state.withStored(event.settings)).copy(saved = event.settings)
            is StarryNightSettingsEvent.OnMovesWithPagesChanged -> state.copy(movesWithPages = event.movesWithPages)
            is StarryNightSettingsEvent.OnFitChanged -> state.copy(fit = event.fit)
            is StarryNightSettingsEvent.OnFrameClick -> state.copy(frame = event.frame)
            is StarryNightSettingsEvent.OnSpeedupsChange -> state.copy(settings = state.settings.copy(speedups = event.speedups))
            // A touch that moved nothing chooses nothing: a frame that follows from the first page's goes on following.
            is StarryNightSettingsEvent.OnCropChange ->
                if (event.crop.isNear(state.crop)) state else state.copy(settings = state.settings.with(state.frame, event.crop))
            is StarryNightSettingsEvent.OnPositionChange -> state.moveTo(event.position)
            // From one whole step to the next, so that the number on the screen is the exact one.
            is StarryNightSettingsEvent.OnPositionStep ->
                state.moveTo(((state.position * STEPS).roundToInt() + event.steps) / STEPS)
            StarryNightSettingsEvent.OnTintToggle -> state.withTint(state.tint.copy(isOn = !state.tint.isOn))
            is StarryNightSettingsEvent.OnTintColorChange -> state.withTint(state.tint.copy(color = event.color))
            StarryNightSettingsEvent.OnResetClick ->
                state.copy(settings = StarryNightSettings(speedups = state.settings.speedups), tint = TintChoice())
            // One panel at a time. Without the debug one nothing says that another frame is on the screen.
            StarryNightSettingsEvent.OnTintClick ->
                state.copy(showsTint = !state.showsTint, showsDebug = false, frame = PaintingFrame.FIRST_PAGE)
            StarryNightSettingsEvent.OnDebugClick ->
                state.copy(showsDebug = !state.showsDebug, showsTint = false, frame = PaintingFrame.FIRST_PAGE)
            is StarryNightSettingsEvent.OnSaveClick -> state.copy(saved = event.settings, isClosed = true)
            is StarryNightSettingsEvent.OnStore -> state.copy(saved = event.settings)
            // The tint's picker closes first, as in the editor of a photo or a video.
            StarryNightSettingsEvent.OnCloseClick -> when {
                state.showsTint -> state.copy(showsTint = false)
                state.hasChanges -> state.copy(asksLeave = true)
                else -> state.copy(isClosed = true)
            }
            StarryNightSettingsEvent.OnLeaveConfirm -> state.copy(asksLeave = false, isClosed = true)
            StarryNightSettingsEvent.OnLeaveDismiss -> state.copy(asksLeave = false)
            StarryNightSettingsEvent.OnCropSnapped -> state
        }

    /** A screen that shows the painting from edge to edge has nowhere to move it. */
    private fun StarryNightSettingsState.moveTo(position: Float): StarryNightSettingsState =
        if (canMove) copy(settings = settings.with(frame, fit.at(crop, position))) else this

    private fun StarryNightSettingsState.withTint(tint: TintChoice): StarryNightSettingsState =
        copy(tint = tint, settings = settings.copy(tintArgb = tint.tint?.argb))

    /** The picker keeps its colour while the tint is off, unless what is stored has another. */
    private fun StarryNightSettingsState.withStored(stored: StarryNightSettings): StarryNightSettingsState =
        copy(settings = stored, tint = if (stored.tintArgb == settings.tintArgb) tint else TintChoice.of(stored.tint))

    private companion object {
        /** On the way over the painting: a tenth of a percent each, about two pixels of a phone's screen. */
        const val STEPS = 1000f
    }
}
