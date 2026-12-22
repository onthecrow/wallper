package com.onthecrow.wallper.starrynight.engine

import android.content.Context
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.renderer.PaintingPreview
import com.onthecrow.wallper.starrynight.renderer.PaintingPreviewFactory
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject

/** The painting under the settings screen's controls. It is drawn all the time, so nothing has to ask for a frame. */
private class LivePaintingPreview(
    context: Context,
    loader: PaintingLoader,
    onFailure: (Throwable) -> Unit,
) : PaintingPreview {

    private val painting = LoadedPainting(context, loader, onChanged = {}, onFailure)
    private var hadContext = false
    private var fit: PaintingFit? = null

    override fun onSurfaceCreated() {
        if (hadContext) painting.renderer.onContextLost()
        hadContext = true
        painting.renderer.onSurfaceCreated()
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        fit = PaintingFit(width, height)
        painting.renderer.onSurfaceChanged(width, height)
    }

    override fun draw(movedNanos: Long, position: Float) {
        val fit = fit ?: return
        painting.renderer.submit(
            StarryNightFrame.at(movedNanos).copy(settings = StarryNightSettings(stillPlace = fit.placeAt(position))),
        )
        painting.renderer.onDrawFrame()
    }

    override fun release() = painting.release()
}

internal class LivePaintingPreviewFactory @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val loader: PaintingLoader,
) : PaintingPreviewFactory {

    override fun create(onFailure: (Throwable) -> Unit): PaintingPreview =
        LivePaintingPreview(context, loader) { error ->
            Timber.e(error, "The Starry Night's settings can't show the painting")
            onFailure(error)
        }
}
