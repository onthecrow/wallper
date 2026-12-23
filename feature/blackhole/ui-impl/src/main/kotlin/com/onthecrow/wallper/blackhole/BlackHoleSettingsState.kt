package com.onthecrow.wallper.blackhole

import com.onthecrow.wallper.blackhole.gl.PreviewConfig
import com.onthecrow.wallper.blackhole.physics.BlackHoleParams
import com.onthecrow.wallper.blackhole.physics.BlackHoleSettings
import com.onthecrow.wallper.blackhole.physics.LensTableKey
import com.onthecrow.wallper.blackhole.physics.LensTables
import com.onthecrow.wallper.blackhole.physics.QualityLevel
import com.onthecrow.wallper.blackhole.physics.lensTableKey
import com.onthecrow.wallper.core.mvi.State

internal data class BlackHoleSettingsState(
    /**
     * What the screen shows and the user changes: a draft, the wallpaper's own only once it is saved. It follows
     * the stored settings ([saved]) for as long as nothing here was changed.
     */
    val settings: BlackHoleSettings = BlackHoleSettings(),
    /** The settings as stored: what the wallpaper draws with. */
    val saved: BlackHoleSettings = settings,
    /** A slider is being dragged: the lens tables wait for where it stops. */
    val isSliderDragged: Boolean = false,
    /** Leaving with changes asks first. */
    val asksLeave: Boolean = false,
    /** The screen is done, saved or left: the ViewModel closes it. */
    val isClosed: Boolean = false,
    /** [settings] on top of the defaults and the tables they need; the reducer keeps them in step. */
    val params: BlackHoleParams = settings.applyTo(BlackHoleParams()),
    val wantedTablesKey: LensTableKey = lensTableKey(params, settings.quality.startLevel),
    /** Debuggable builds only: the bar has a gear for the settings, the frame stats and the debug renderer. */
    val isDebugAvailable: Boolean = false,
    /** Stops the preview's animation; never stored, the wallpaper doesn't see it. */
    val isTimeFrozen: Boolean = false,
    /** The newest tables that fit [wantedTablesKey]; older ones stay in the preview while new ones load. */
    val tables: LensTables? = null,
    val tablesKey: LensTableKey? = null,
    val tablesError: String? = null,
    /** Measured on the preview's GL thread, null until the first report. */
    val fps: Double? = null,
    val gpuMs: Double? = null,
    /** The shaders don't build on this device. */
    val renderFailure: String? = null,
    /** What the gear opens is there. */
    val isPanelExpanded: Boolean = false,
    val isAdvancedExpanded: Boolean = false,
) : State {

    val quality: QualityLevel get() = settings.quality.startLevel

    /** Something here differs from what is stored. */
    val hasChanges: Boolean get() = settings != saved

    val isTablesLoading: Boolean get() = tablesKey != wantedTablesKey && tablesError == null
}

/** The tables the preview draws [this] with: those of the level its quality starts at. */
internal fun BlackHoleSettings.previewTablesKey(): LensTableKey =
    lensTableKey(applyTo(BlackHoleParams()), quality.startLevel)

internal fun BlackHoleSettingsState.toPreviewConfig() = PreviewConfig(
    params = params,
    quality = quality,
    tables = tables,
    isTimeFrozen = isTimeFrozen,
)
