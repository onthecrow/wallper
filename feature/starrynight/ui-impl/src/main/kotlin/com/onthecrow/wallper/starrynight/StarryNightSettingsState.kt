package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings

internal data class StarryNightSettingsState(
    /**
     * What the screen shows and the user changes: a draft, the wallpaper's own only once it is saved. It follows
     * the stored settings ([saved]) for as long as nothing here was changed.
     */
    val settings: StarryNightSettings = StarryNightSettings(),
    /** The settings as stored: what the wallpaper draws with. */
    val saved: StarryNightSettings = settings,
    /** What is on the screen, and is moved. */
    val frame: PaintingFrame = PaintingFrame.STILL,
    /** The user chose [frame]; until then it is of the way the wallpaper works now. */
    val isFrameChosen: Boolean = false,
    /** The app's «Move with home screen pages»; null until it is read. */
    val movesWithPages: Boolean? = null,
    /** How the screen the preview fills fits the painting. */
    val fit: PaintingFit = PaintingFit(1080, 2400),
    /** Leaving with changes asks first. */
    val asksLeave: Boolean = false,
    /** The screen is done, saved or left: the ViewModel closes it. */
    val isClosed: Boolean = false,
    val isPanelExpanded: Boolean = true,
    /** This device can't draw the painting. */
    val isPreviewFailed: Boolean = false,
) : State {

    /** Something here differs from what is stored. */
    val hasChanges: Boolean get() = settings != saved

    /** Where the screen is on its way over the painting, 0 to 1. */
    val position: Float get() = fit.position(settings, frame)

    /** The way [frame] is of is the way the wallpaper works now; null until that is known. */
    val isInUse: Boolean? get() = movesWithPages?.let { it == frame.movesWithPages }
}

internal val PaintingFrame.movesWithPages: Boolean get() = this != PaintingFrame.STILL
