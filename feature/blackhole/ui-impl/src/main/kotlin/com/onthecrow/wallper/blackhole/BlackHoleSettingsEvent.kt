package com.onthecrow.wallper.blackhole

import com.onthecrow.wallper.blackhole.model.PictureLayer
import com.onthecrow.wallper.blackhole.model.SettingsSlider
import com.onthecrow.wallper.blackhole.physics.BlackHoleSettings
import com.onthecrow.wallper.blackhole.physics.LensTableKey
import com.onthecrow.wallper.blackhole.physics.LensTables
import com.onthecrow.wallper.blackhole.physics.QualitySetting
import com.onthecrow.wallper.core.mvi.Event

internal sealed interface BlackHoleSettingsEvent : Event {
    // User actions on the draft
    data class OnQualityChange(val quality: QualitySetting) : BlackHoleSettingsEvent
    data class OnGyroToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnLauncherToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnOrbitToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnZoomOutToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnDopplerToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnOpacityFalloffToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnOptimizedRenderingToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnLensCustomToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnLayerToggle(val layer: PictureLayer, val enabled: Boolean) : BlackHoleSettingsEvent
    data class OnIdleFpsChange(val fps: Int) : BlackHoleSettingsEvent
    data object OnShuffleStarsClick : BlackHoleSettingsEvent
    /** Back to the defaults; stored like any other change, with Save. */
    data object OnResetClick : BlackHoleSettingsEvent
    data object OnDebugClick : BlackHoleSettingsEvent

    /** Save on the screen alone: [settings] are stored and the screen closes. */
    data class OnSaveClick(val settings: BlackHoleSettings) : BlackHoleSettingsEvent
    /** The editor saves all it has open: [settings] are stored, and the screen stays the editor's. */
    data class OnStore(val settings: BlackHoleSettings) : BlackHoleSettingsEvent
    /** Back or the bar's arrow: out, after it asked if anything was changed. */
    data object OnCloseClick : BlackHoleSettingsEvent
    data object OnLeaveConfirm : BlackHoleSettingsEvent
    data object OnLeaveDismiss : BlackHoleSettingsEvent

    // A slider's drag: the preview follows it, the lens tables (a new distance needs other ones) wait for its end.
    data class OnSliderChange(val slider: SettingsSlider, val value: Double) : BlackHoleSettingsEvent
    data class OnSliderChangeFinished(val slider: SettingsSlider) : BlackHoleSettingsEvent

    // The preview only, never stored
    data class OnFreezeTimeToggle(val enabled: Boolean) : BlackHoleSettingsEvent
    data object OnPanelToggle : BlackHoleSettingsEvent
    data object OnAdvancedToggle : BlackHoleSettingsEvent

    // Internal events
    /** The sky's new seed, picked by the ViewModel. */
    data class OnStarSeedPicked(val seed: Int) : BlackHoleSettingsEvent
    data class OnSettingsChanged(val settings: BlackHoleSettings) : BlackHoleSettingsEvent
    data class OnTablesLoaded(val key: LensTableKey, val tables: LensTables) : BlackHoleSettingsEvent
    data class OnTablesLoadFailed(val key: LensTableKey, val message: String) : BlackHoleSettingsEvent

    // From the preview's GL thread
    data class OnFrameStats(val fps: Double, val gpuMs: Double?) : BlackHoleSettingsEvent
    data class OnRenderFailure(val message: String) : BlackHoleSettingsEvent
}
