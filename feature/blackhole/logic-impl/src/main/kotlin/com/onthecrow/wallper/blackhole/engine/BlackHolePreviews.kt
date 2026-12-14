package com.onthecrow.wallper.blackhole.engine

import android.content.Context
import com.onthecrow.wallper.blackhole.data.BlackHoleSettingsStore
import com.onthecrow.wallper.blackhole.physics.BlackHoleParams
import com.onthecrow.wallper.blackhole.physics.BlackHoleSettings
import com.onthecrow.wallper.blackhole.physics.FrameParams
import com.onthecrow.wallper.blackhole.physics.InputParams
import com.onthecrow.wallper.blackhole.renderer.BlackHolePreviewRenderer
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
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
 * Stills of the black hole for the wallpaper list, rendered with the wallpaper's own renderer, again
 * whenever the settings change the picture. Keyed by what the picture shows, so a launch with the same
 * settings reuses the file.
 *
 * The default settings' picture comes with the app ([BUNDLED_PREVIEW], made by this class on a 1080×2400
 * screen): a fresh install shows it at once, instead of making lens tables on every core, compiling the
 * shaders and rendering while its list is first scrolled. `BundledPreviewTest` fails when the look changes
 * (shaders, defaults): the picture is to be made again then (CLAUDE.md). Without it the defaults are rendered.
 */
@Singleton
internal class BlackHolePreviews @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val renderer: BlackHolePreviewRenderer,
    private val settingsStore: BlackHoleSettingsStore,
) {

    private val directory by lazy { File(context.createDeviceProtectedStorageContext().filesDir, "previews") }

    /** Changes with every install of the app: new shaders or defaults render the pictures once more. */
    private val installedAt by lazy { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }

    /** One render at a time: two screens asking for the same picture still write one file. */
    private val renderLock = Mutex()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun previews(): Flow<String> = settingsStore.settings
        // A still frame doesn't show the motion or the frame rate.
        .map(::previewParams)
        .distinctUntilChanged()
        .debounce(SETTINGS_DEBOUNCE_MS)
        .mapLatest(::preview)
        .filterNotNull()

    private suspend fun preview(params: BlackHoleParams): String? = try {
        renderLock.withLock {
            val prefix = BuiltInWallpaper.BLACK_HOLE.key
            // toString() of the params is the same in every process; hashCode() of their enums is not.
            val key = CRC32().apply { update("$installedAt $params".toByteArray()) }.value
            val bundled = File(directory, "${prefix}_$key.webp")
            val rendered = File(directory, "${prefix}_$key.png")
            val metrics = context.resources.displayMetrics
            val height = (PREVIEW_WIDTH * metrics.heightPixels.toFloat() / metrics.widthPixels.coerceAtLeast(1)).toInt()
            val file = when {
                bundled.exists() -> bundled
                rendered.exists() -> rendered
                params == DEFAULT_PARAMS && copyBundled(bundled) -> bundled
                renderer.render(params, rendered, PREVIEW_WIDTH, height) -> rendered
                else -> null
            }
            // Older pictures go only now: the list keeps showing one until the new one is ready.
            file?.also { directory.listFiles { old -> old.name.startsWith(prefix) && old != it }?.forEach(File::delete) }
                ?.path
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.e(e, "No preview for the black hole")
        null
    }

    /** The default settings' picture as it comes with the app; false if it doesn't (it is rendered then). */
    private fun copyBundled(file: File): Boolean = try {
        directory.mkdirs()
        val temp = File(file.path + ".tmp")
        context.assets.open(BUNDLED_PREVIEW).use { input -> temp.outputStream().use(input::copyTo) }
        temp.renameTo(file)
    } catch (e: IOException) {
        Timber.w(e, "No bundled picture of the black hole")
        false
    }

    internal companion object {
        private const val PREVIEW_WIDTH = 540
        private const val SETTINGS_DEBOUNCE_MS = 300L

        /** The picture of [DEFAULT_PARAMS], rendered by [preview] on a 1080×2400 screen, as WebP at quality 90. */
        const val BUNDLED_PREVIEW = "blackhole-preview/default.webp"

        /** What a still shows of [settings]: motion and frame rate aren't in it. */
        fun previewParams(settings: BlackHoleSettings): BlackHoleParams =
            settings.applyTo(BlackHoleParams()).copy(input = InputParams(), frames = FrameParams())

        /** The default settings' picture: the one that comes with the app. */
        val DEFAULT_PARAMS = previewParams(BlackHoleSettings())
    }
}
