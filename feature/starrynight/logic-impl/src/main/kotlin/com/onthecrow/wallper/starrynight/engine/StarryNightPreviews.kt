package com.onthecrow.wallper.starrynight.engine

import android.content.Context
import com.onthecrow.wallper.core.gl.OffscreenGl
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.renderer.StarryNightRenderer
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.zip.CRC32
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The wallpaper's picture for the list: a file, as the list and the series' pictures read it, drawn again whenever
 * the settings put another part of the painting on the screen ([PreviewPlace]). Named by that part, so a launch
 * with the same settings reuses the file.
 *
 * The default settings' picture comes with the app ([BUNDLED_PREVIEW], drawn by [render] on a 1080×2400 screen), so
 * that a fresh install loads no painting and compiles no shaders for it. `BundledPreviewTest` fails when the look
 * changes: the picture is to be made again then (CLAUDE.md), which [render] does while there is none in the app.
 */
@Singleton
internal class StarryNightPreviews @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val loader: PaintingLoader,
    private val places: PreviewPlaces,
) {
    private val directory by lazy { File(context.createDeviceProtectedStorageContext().filesDir, "previews") }

    /** Changes with every install of the app, which may bring another picture. */
    private val installedAt by lazy { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }
    private val offscreen by lazy { OffscreenGl("StarryNightPreview") }

    /** Two screens asking for the picture still write one file. */
    private val lock = Mutex()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun previews(): Flow<String> = places.observe()
        .debounce(SETTINGS_DEBOUNCE_MS)
        .mapLatest(::preview)
        .filterNotNull()

    private suspend fun preview(place: PreviewPlace): String? = try {
        lock.withLock {
            val prefix = BuiltInWallpaper.STARRY_NIGHT.key
            val key = CRC32().apply { update("$installedAt $place".toByteArray()) }.value
            val bundled = File(directory, "${prefix}_$key.webp")
            val rendered = File(directory, "${prefix}_$key.png")
            val file = when {
                bundled.exists() -> bundled
                rendered.exists() -> rendered
                place.isDefault && copyBundled(bundled) -> bundled
                render(place, rendered) -> rendered
                else -> null
            }
            // An older picture goes only now: the list keeps showing it until the new one is ready.
            file?.also { directory.listFiles { old -> old.name.startsWith(prefix) && old != it }?.forEach(File::delete) }
                ?.path
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "No picture of the Starry Night for the list")
        null
    } catch (e: OutOfMemoryError) {
        // On a phone that lets an app have little: the list keeps the picture it has.
        Timber.e(e, "No memory for the Starry Night's picture")
        null
    }

    /** The picture as it comes with the app; false if it doesn't. */
    private fun copyBundled(file: File): Boolean = try {
        directory.mkdirs()
        val temp = File(file.path + ".tmp")
        context.assets.open(BUNDLED_PREVIEW).use { input -> temp.outputStream().use(input::copyTo) }
        temp.renameTo(file)
    } catch (e: IOException) {
        Timber.w(e, "No bundled picture of the Starry Night")
        false
    }

    /** The painting as it is before it moves, in the screen's proportions. */
    private suspend fun render(place: PreviewPlace, file: File): Boolean {
        val metrics = context.resources.displayMetrics
        val height = DRAWN_WIDTH * metrics.heightPixels / metrics.widthPixels.coerceAtLeast(1)
        val startedNanos = System.nanoTime()
        return offscreen.drawTo(file, DRAWN_WIDTH, height, savedWidth = PREVIEW_WIDTH) {
            var failure: Throwable? = null
            val renderer = StarryNightRenderer(context.assets, onFailure = { failure = it })
            // First, so that only the shaders it needs are compiled.
            renderer.submit(place.put(StarryNightFrame.at(movedNanos = 0), PaintingSpeedups.NONE))
            renderer.onSurfaceChanged(DRAWN_WIDTH, height)
            for (read in loader.parts()) {
                renderer.give(read())
                renderer.onDrawFrame()
                failure?.let { throw it }
            }
            // The last piece's frame is the picture.
            renderer.hasPicture.also { renderer.dispose() }
        }.also { drawn ->
            val tookMs = (System.nanoTime() - startedNanos) / 1_000_000
            Timber.i("The Starry Night's picture for the list: %s in %d ms", if (drawn) "drawn" else "nothing to show", tookMs)
        }
    }

    internal companion object {
        private const val PREVIEW_WIDTH = 540

        /** The strokes need it: drawn smaller, they are grain. The picture is scaled down from it. */
        private const val DRAWN_WIDTH = 1080
        private const val SETTINGS_DEBOUNCE_MS = 300L

        /** What [render] made of the default settings on a 1080×2400 screen, as WebP. */
        const val BUNDLED_PREVIEW = "starry-night-preview/default.webp"
    }
}
