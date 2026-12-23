package com.onthecrow.wallper.starrynight

import com.onthecrow.wallper.core.designsystem.component.tint.TintChoice
import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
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
    /**
     * What is in the phone's frame, and is moved, zoomed and turned. The first page's, which the others follow from:
     * only what [showsDebug] shows goes to another.
     */
    val frame: PaintingFrame = PaintingFrame.FIRST_PAGE,
    /** The app's «Move with home screen pages»; null until it is read. */
    val movesWithPages: Boolean? = null,
    /** How the phone's screen, and so the frame, fits the painting. */
    val fit: PaintingFit = PaintingFit(1080, 2400),
    /** The draft's tint as its picker holds it, with the colour also while it is off; the reducer keeps [settings] in step. */
    val tint: TintChoice = TintChoice.of(settings.tint),
    /** The tint's picker is there. */
    val showsTint: Boolean = false,
    /** Leaving with changes asks first. */
    val asksLeave: Boolean = false,
    /** The screen is done, saved or left: the ViewModel closes it. */
    val isClosed: Boolean = false,
    /** The bar has a gear for what only the developer needs. */
    val isDebugBuild: Boolean = false,
    /** What the gear opens is there: the other frames, the place as a number, the ways to draw with less work. */
    val showsDebug: Boolean = false,
) : State {

    /** Something here differs from what is stored. */
    val hasChanges: Boolean get() = settings != saved

    /** What the frame shows. */
    val crop: PaintingCrop get() = fit.crop(settings, frame)

    /** Where the screen is on its way over the painting's width, 0 to 1. */
    val position: Float get() = fit.position(crop)

    /** There is more of the painting's width than the screen shows. */
    val canMove: Boolean get() = fit.canMove(crop)

    /** The user has chosen a part of the painting for one of the frames, or a tint. */
    val canReset: Boolean get() = settings != StarryNightSettings(speedups = settings.speedups)

    /** The way [frame] is of is the way the wallpaper works now; null until that is known. */
    val isInUse: Boolean?
        get() = movesWithPages?.let {
            it == frame.movesWithPages || (frame == PaintingFrame.FIRST_PAGE && settings.still == null)
        }
}

internal val PaintingFrame.movesWithPages: Boolean get() = this != PaintingFrame.STILL
