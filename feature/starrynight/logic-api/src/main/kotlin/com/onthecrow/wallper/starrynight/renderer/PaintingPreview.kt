package com.onthecrow.wallper.starrynight.renderer

/**
 * The painting drawn by the wallpaper's own renderer, for a live preview hosted elsewhere (a `GLSurfaceView`). It
 * loads the painting by itself and is black until then. Every call but [release] on the GL thread, with an ES 3.0
 * context current.
 */
interface PaintingPreview {

    /** A new context: what was on the GPU with the one before is made again. */
    fun onSurfaceCreated()

    fun onSurfaceChanged(width: Int, height: Int)

    /** Draws the painting [movedNanos] into its motion, the screen at [position] (`PaintingFit`) of the way over it. */
    fun draw(movedNanos: Long, position: Float)

    /** Any thread. Stops what is still being loaded; what is on the GPU goes with its context. */
    fun release()
}

/** A preview for each GL context owner. */
fun interface PaintingPreviewFactory {

    /** @param onFailure this device can't draw it, or the painting can't be loaded. Any thread. */
    fun create(onFailure: (Throwable) -> Unit): PaintingPreview
}
