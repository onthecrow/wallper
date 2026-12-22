package com.onthecrow.wallper.starrynight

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
                state.copy(settings = if (state.hasChanges) state.settings else event.settings, saved = event.settings)
            is StarryNightSettingsEvent.OnMovesWithPagesChanged -> state.copy(
                movesWithPages = event.movesWithPages,
                frame = when {
                    state.isFrameChosen || state.frame.movesWithPages == event.movesWithPages -> state.frame
                    event.movesWithPages -> PaintingFrame.FIRST_PAGE
                    else -> PaintingFrame.STILL
                },
            )
            is StarryNightSettingsEvent.OnFitChanged -> state.copy(fit = event.fit)
            is StarryNightSettingsEvent.OnFrameClick -> state.copy(frame = event.frame, isFrameChosen = true)
            is StarryNightSettingsEvent.OnDrag -> state.moveTo(state.position + event.by)
            is StarryNightSettingsEvent.OnPositionChange -> state.moveTo(event.position)
            // From one whole step to the next, so that the number on the screen is the exact one.
            is StarryNightSettingsEvent.OnPositionStep ->
                state.moveTo(((state.position * STEPS).roundToInt() + event.steps) / STEPS)
            StarryNightSettingsEvent.OnResetClick -> state.copy(settings = StarryNightSettings())
            is StarryNightSettingsEvent.OnSaveClick -> state.copy(saved = event.settings, isClosed = true)
            is StarryNightSettingsEvent.OnStore -> state.copy(saved = event.settings)
            StarryNightSettingsEvent.OnCloseClick ->
                if (state.hasChanges) state.copy(asksLeave = true) else state.copy(isClosed = true)
            StarryNightSettingsEvent.OnLeaveConfirm -> state.copy(asksLeave = false, isClosed = true)
            StarryNightSettingsEvent.OnLeaveDismiss -> state.copy(asksLeave = false)
            StarryNightSettingsEvent.OnPanelToggle -> state.copy(isPanelExpanded = !state.isPanelExpanded)
            StarryNightSettingsEvent.OnPreviewFailed -> state.copy(isPreviewFailed = true)
        }

    /** A screen that shows the painting from edge to edge has nowhere to move it. */
    private fun StarryNightSettingsState.moveTo(position: Float): StarryNightSettingsState =
        if (fit.canMove) copy(settings = settings.with(frame, fit.placeAt(position))) else this

    private companion object {
        /** On the way over the painting: a tenth of a percent each, about two pixels of a phone's screen. */
        const val STEPS = 1000f
    }
}
