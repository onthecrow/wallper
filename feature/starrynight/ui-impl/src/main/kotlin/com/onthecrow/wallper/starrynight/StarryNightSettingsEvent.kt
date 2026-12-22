package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings

internal sealed interface StarryNightSettingsEvent : Event {
    // User actions on the draft
    /** A drag took the screen [by] further on its way over the painting, to its right when positive. */
    data class OnDrag(val by: Float) : StarryNightSettingsEvent
    data class OnPositionChange(val position: Float) : StarryNightSettingsEvent
    /** [steps] of the smallest there is, to the right when positive. */
    data class OnPositionStep(val steps: Int) : StarryNightSettingsEvent
    /** Back to the defaults; stored like any other change, with Save. */
    data object OnResetClick : StarryNightSettingsEvent

    /** Save on the screen alone: [settings] are stored and the screen closes. */
    data class OnSaveClick(val settings: StarryNightSettings) : StarryNightSettingsEvent
    /** The editor saves all it has open: [settings] are stored, and the screen stays the editor's. */
    data class OnStore(val settings: StarryNightSettings) : StarryNightSettingsEvent
    /** Back or the bar's arrow: out, after it asked if anything was changed. */
    data object OnCloseClick : StarryNightSettingsEvent
    data object OnLeaveConfirm : StarryNightSettingsEvent
    data object OnLeaveDismiss : StarryNightSettingsEvent

    // The screen only, never stored
    data class OnFrameClick(val frame: PaintingFrame) : StarryNightSettingsEvent
    data object OnPanelToggle : StarryNightSettingsEvent

    // Internal events
    data class OnSettingsChanged(val settings: StarryNightSettings) : StarryNightSettingsEvent
    data class OnMovesWithPagesChanged(val movesWithPages: Boolean) : StarryNightSettingsEvent
    /** The preview's size, and so the screen's. */
    data class OnFitChanged(val fit: PaintingFit) : StarryNightSettingsEvent
    data object OnPreviewFailed : StarryNightSettingsEvent
}
