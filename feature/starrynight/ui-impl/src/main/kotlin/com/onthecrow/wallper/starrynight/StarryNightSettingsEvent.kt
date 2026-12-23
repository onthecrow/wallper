package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings

internal sealed interface StarryNightSettingsEvent : Event {
    // User actions on the draft
    /** The fingers let go of the painting: [crop] is where it comes to rest. */
    data class OnCropChange(val crop: PaintingCrop) : StarryNightSettingsEvent
    /** The tint's button: opens its colour and its switch over the save row, and closes them. */
    data object OnTintClick : StarryNightSettingsEvent
    /** The switch: only it switches the tint. */
    data object OnTintToggle : StarryNightSettingsEvent
    data class OnTintColorChange(val color: HsvColor) : StarryNightSettingsEvent
    /** Back to the default part of the painting, for every frame, without a tint; stored like any other change, with Save. */
    data object OnResetClick : StarryNightSettingsEvent

    /** Save on the screen alone: [settings] are stored and the screen closes. */
    data class OnSaveClick(val settings: StarryNightSettings) : StarryNightSettingsEvent
    /** The editor saves all it has open: [settings] are stored, and the screen stays the editor's. */
    data class OnStore(val settings: StarryNightSettings) : StarryNightSettingsEvent
    /** Back or the bar's arrow: out, after it asked if anything was changed. */
    data object OnCloseClick : StarryNightSettingsEvent
    data object OnLeaveConfirm : StarryNightSettingsEvent
    data object OnLeaveDismiss : StarryNightSettingsEvent

    // A debuggable build's: the bar's gear, and what it shows
    data object OnDebugClick : StarryNightSettingsEvent
    data class OnFrameClick(val frame: PaintingFrame) : StarryNightSettingsEvent
    data class OnPositionChange(val position: Float) : StarryNightSettingsEvent
    /** [steps] of the smallest there is, to the right when positive. */
    data class OnPositionStep(val steps: Int) : StarryNightSettingsEvent
    data class OnSpeedupsChange(val speedups: PaintingSpeedups) : StarryNightSettingsEvent

    /** The painting snapped level or to the frame's middle under the fingers: a tick. */
    data object OnCropSnapped : StarryNightSettingsEvent

    // Internal events
    data class OnSettingsChanged(val settings: StarryNightSettings) : StarryNightSettingsEvent
    data class OnMovesWithPagesChanged(val movesWithPages: Boolean) : StarryNightSettingsEvent
    data class OnFitChanged(val fit: PaintingFit) : StarryNightSettingsEvent
}
