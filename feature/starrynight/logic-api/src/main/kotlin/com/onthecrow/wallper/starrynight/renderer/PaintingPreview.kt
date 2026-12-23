package com.onthecrow.wallper.starrynight.renderer

import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.PaintingView

/**
 * The painting drawn by the wallpaper's own renderer, for a live preview hosted elsewhere (a `GLSurfaceView`). It
 * loads the painting by itself and is black until then. Every call but [release] on the GL thread, with an ES 3.0
 * context current.
 */
interface PaintingPreview {

    /** A new context: what was on the GPU with the one before is made again. */
    fun onSurfaceCreated()

    fun onSurfaceChanged(width: Int, height: Int)

    /**
     * Draws the painting [movedNanos] into its motion: [view] of it on the whole surface, through [tint], which may
     * reach past the painting's edges. There it is [beyond], a colour as Android packs it, without the tint.
     */
    fun draw(movedNanos: Long, view: PaintingView, speedups: PaintingSpeedups, tint: Tint?, beyond: Int)

    /** Any thread. Stops what is still being loaded; what is on the GPU goes with its context. */
    fun release()
}

/** A preview for each GL context owner. */
fun interface PaintingPreviewFactory {

    /**
     * @param onChanged it waits to be drawn: while the painting is loaded a piece of it is taken with each frame. Any thread.
     * @param onFailure this device can't draw it, or the painting can't be loaded. Any thread.
     */
    fun create(onChanged: () -> Unit, onFailure: (Throwable) -> Unit): PaintingPreview
}
