package com.onthecrow.wallper.starrynight.engine

import android.content.Context
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.renderer.StarryNightRenderer
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/**
 * The wallpaper's own [renderer] for a preview, which gets the painting in the background, again after a lost
 * context. Until then its frames have no picture.
 *
 * @param onChanged the renderer waits to draw: it takes a piece of the painting with each frame. Any thread.
 * @param onFailure the painting can't be loaded or drawn. Any thread.
 */
internal class LoadedPainting(
    context: Context,
    private val loader: PaintingLoader,
    private val onChanged: () -> Unit,
    onFailure: (Throwable) -> Unit,
) {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error -> onFailure(error) },
    )

    val renderer = StarryNightRenderer(context.assets, onPaintingLost = ::load, onFailure = onFailure)

    private var loading: Job? = null

    init {
        load()
    }

    /** Any thread. The renderer is its GL thread's to dispose of. */
    fun release() = scope.cancel()

    /** At the start, then on the GL thread only. */
    private fun load() {
        val before = loading
        loading = scope.launch {
            // Nothing of it may come between this one's pieces.
            before?.cancelAndJoin()
            loader.load { part ->
                val taken = renderer.give(part)
                onChanged()
                taken.await()
            }
        }
    }
}
