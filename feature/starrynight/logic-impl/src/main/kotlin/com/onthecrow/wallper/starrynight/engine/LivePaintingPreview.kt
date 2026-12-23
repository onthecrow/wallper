package com.onthecrow.wallper.starrynight.engine

import android.content.Context
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.renderer.PaintingPreview
import com.onthecrow.wallper.starrynight.renderer.PaintingPreviewFactory
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.PaintingView
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject

/** The painting under the settings screen's controls. */
private class LivePaintingPreview(
    context: Context,
    loader: PaintingLoader,
    onChanged: () -> Unit,
    onFailure: (Throwable) -> Unit,
) : PaintingPreview {

    private val painting = LoadedPainting(context, loader, onChanged, onFailure)
    private var hadContext = false

    override fun onSurfaceCreated() {
        if (hadContext) painting.renderer.onContextLost()
        hadContext = true
        painting.renderer.onSurfaceCreated()
    }

    override fun onSurfaceChanged(width: Int, height: Int) = painting.renderer.onSurfaceChanged(width, height)

    override fun draw(movedNanos: Long, view: PaintingView, speedups: PaintingSpeedups, tint: Tint?, beyond: Int) {
        // Under the fingers it is drawn at the display's rate, its strokes moving no more often than without them.
        val moment = if (speedups.slidesPainted) movedNanos - movedNanos % STROKES_MOVE_NANOS else movedNanos
        painting.renderer.submit(
            StarryNightFrame.at(moment)
                .copy(settings = StarryNightSettings(speedups = speedups, tintArgb = tint?.argb), view = view, beyond = beyond),
        )
        painting.renderer.onDrawFrame()
    }

    override fun release() = painting.release()

    private companion object {
        /** 30 times a second, as the screen draws a painting that nobody moves. */
        const val STROKES_MOVE_NANOS = 33_333_333L
    }
}

internal class LivePaintingPreviewFactory @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val loader: PaintingLoader,
) : PaintingPreviewFactory {

    override fun create(onChanged: () -> Unit, onFailure: (Throwable) -> Unit): PaintingPreview =
        LivePaintingPreview(context, loader, onChanged) { error ->
            Timber.e(error, "The Starry Night's settings can't show the painting")
            onFailure(error)
        }
}
