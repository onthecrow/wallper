package com.onthecrow.wallper.starrynight.engine

import android.content.Context
import com.onthecrow.wallper.core.engine.BuiltInScene
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import timber.log.Timber

/**
 * «The Starry Night» for a series' preview: the wallpaper's own renderer at the moment it is given, on the part of
 * the painting that is on the wallpaper ([places]) and through its tint. No tilt, no pages and no frame pacing of
 * its own: the preview moves it.
 */
internal class StarryNightPreviewScene(
    context: Context,
    loader: PaintingLoader,
    places: Flow<PreviewPlace>,
    private val settings: StateFlow<StarryNightSettings>,
    onChanged: () -> Unit,
) : BuiltInScene {

    private val painting = LoadedPainting(context, loader, onChanged) { error ->
        Timber.e(error, "The Starry Night's preview can't be drawn")
    }
    private val scope = CoroutineScope(Dispatchers.Default)

    /** The settings are read long before the painting is there to be drawn. */
    @Volatile
    private var place = PreviewPlace.of(StarryNightSettings(), movesWithPages = false)

    init {
        places.onEach { place = it }.launchIn(scope)
    }

    override val renderer get() = painting.renderer

    override fun showAt(timeNanos: Long) = renderer.submit(place.put(StarryNightFrame.at(timeNanos), tint = settings.value.tint))

    override fun release() {
        scope.cancel()
        painting.release()
    }
}
