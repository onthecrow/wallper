package com.onthecrow.wallper.core.engine.impl

import android.app.WallpaperColors
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import androidx.core.graphics.drawable.toBitmap
import com.onthecrow.wallper.core.engine.ActiveWallpaperSource
import com.onthecrow.wallper.core.engine.EngineHost
import com.onthecrow.wallper.core.engine.WallpaperEngine
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.engine.impl.engine.WallpaperEngineFactory
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.model.Tint
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject


@AndroidEntryPoint
class WallperWallpaperService : WallpaperService() {

    @Inject
    internal lateinit var activeWallpaperSource: ActiveWallpaperSource

    @Inject
    internal lateinit var wallpaperEngineFactory: WallpaperEngineFactory

    @Inject
    internal lateinit var builtIns: BuiltInWallpapers

    @Inject
    internal lateinit var wallpaperSettings: WallpaperSettingsSource

    override fun onCreateEngine(): Engine {
        Timber.i("The system asks for the wallpaper")
        return GLEngine()
    }

    override fun onDestroy() {
        super.onDestroy()
        Timber.i("The wallpaper service is destroyed")
    }

    override fun onLowMemory() {
        super.onLowMemory()
        Timber.w("The phone runs out of memory")
    }

    private companion object {
        const val PLACEHOLDER_RETRY_MS = 5 * 60_000L

        /** The width colors are computed at: WallpaperColors scales down anyway. */
        const val COLORS_SIZE = 112

        /** Where a launcher without pages puts the wallpaper: in the middle. */
        const val NO_PAGES_OFFSET = 0.5f
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun colorsOf(bitmap: Bitmap): WallpaperColors = WallpaperColors.fromBitmap(bitmap).also { bitmap.recycle() }

    /**
     * The thumbnail decoded at about [COLORS_SIZE] wide, never at full size, seen through the wallpaper's
     * [tint]: the colours are those of what is on screen.
     */
    private fun decodeSmall(path: String, tint: Tint?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= COLORS_SIZE) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            // Drawn on only for a tint.
            inMutable = tint != null
        }
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
        // Android's MULTIPLY is a plain product of the colours, which with an opaque one is the tint.
        if (tint != null) Canvas(bitmap).drawColor(tint.multiplierArgb, PorterDuff.Mode.MULTIPLY)
        return bitmap
    }

    /** A video's thumbnail; a picture has none and is its own. */
    private val WallpaperSpec.Media.picturePath: String
        get() = if (type == MediaType.IMAGE) sourcePath else thumbnailPath

    inner class GLEngine : Engine(), EngineHost {

        private val engineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        private val mainHandler = Handler(Looper.getMainLooper())
        private var destroyed = false

        /** The wallpaper the current engine was created for. */
        private var currentWallpaper: WallpaperSpec? = null

        /**
         * The wallpaper whose recovery budget ran out: shown as the placeholder until the user picks a
         * wallpaper (this one again too), or it is visible again after [PLACEHOLDER_RETRY_MS].
         */
        private var failedWallpaper: WallpaperSpec? = null
        private var failedAtMs = 0L

        /** The user picked a wallpaper: the database emission that follows may retry the failed one. */
        private var retryRequested = false

        /** The database has answered once: until then there is no engine, rather than a flash of the placeholder. */
        private var loaded = false
        private var wallpaperEngine: WallpaperEngine? = null
        private var computeColorsJob: Job? = null
        private var computedColors: WallpaperColors? = null
        private var surfaceHolder: SurfaceHolder? = null

        private val activeWallpaper = activeWallpaperSource.activeWallpaperFlow
            .catch { error ->
                Timber.e(error, "No active wallpaper from the database")
                emit(null)
            }
            .onEach { wallpaper ->
                if (!loaded) {
                    loaded = true
                    createEngine(wallpaper)
                    return@onEach
                }
                // The database re-emits on any table change. A new engine is for a different wallpaper,
                // or for the failed one when the user picked it again.
                val retry = retryRequested && failedWallpaper != null && wallpaper == failedWallpaper
                retryRequested = false
                if (wallpaper == currentWallpaper && !retry) return@onEach
                if (retry) Timber.i("%s: picked again after it failed", name())
                if (retry) failedWallpaper = null
                createEngine(wallpaper)
            }
            .stateIn(engineScope, SharingStarted.Eagerly, null)

        /** The launcher's last page offset and step; null until it sends any. */
        private var launcherOffsets: Pair<Float, Float>? = null

        /** The user's «Move with home screen pages»; off, every wallpaper is told there are no pages. */
        private var scrollsWithPages = true

        /** How a series changes its slides; a series' engine is made anew when it changes. */
        private var seriesSwitch = SeriesSwitch.CUT

        init {
            activeWallpaperSource.activations
                .onEach { retryRequested = true }
                .launchIn(engineScope)
            wallpaperSettings.settings
                .map { it.scrollsWithPages }
                .distinctUntilChanged()
                .onEach { scrolls ->
                    scrollsWithPages = scrolls
                    dispatchOffsets()
                }
                .launchIn(engineScope)
            wallpaperSettings.settings
                .map { it.seriesSwitch }
                .distinctUntilChanged()
                .onEach { switch ->
                    if (switch == seriesSwitch) return@onEach
                    seriesSwitch = switch
                    // Also the series made before the settings were read, with the cut.
                    if (currentWallpaper is WallpaperSpec.Series) {
                        failedWallpaper = null
                        createEngine()
                    }
                }
                .launchIn(engineScope)
        }

        override fun onComputeColors(): WallpaperColors? {
            return computedColors
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            Timber.d("%s %s", name(), if (visible) "is visible" else "is hidden")
            // Whatever broke it (heat, a driver hiccup) may have passed by now.
            if (visible && failedWallpaper != null && SystemClock.elapsedRealtime() - failedAtMs > PLACEHOLDER_RETRY_MS) {
                Timber.i("Retrying $failedWallpaper")
                failedWallpaper = null
                createEngine()
                return
            }
            if (visible) {
                wallpaperEngine?.resume()
            } else {
                wallpaperEngine?.pause()
            }
        }

        override fun onDestroy() {
            super.onDestroy()
            Timber.i("%s is destroyed", name())
            destroyed = true
            mainHandler.removeCallbacksAndMessages(null)
            wallpaperEngine?.release()
            wallpaperEngine = null
            engineScope.cancel()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder?) {
            super.onSurfaceDestroyed(holder)
            Timber.d("%s has no surface any more", name())
            wallpaperEngine?.pause()
            wallpaperEngine?.onSurfaceDestroyed()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            Timber.i("%s is %d x %d", name(), width, height)
            wallpaperEngine?.onSurfaceChanged(width, height)
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int,
        ) {
            super.onOffsetsChanged(xOffset, yOffset, xOffsetStep, yOffsetStep, xPixelOffset, yPixelOffset)
            launcherOffsets = xOffset to xOffsetStep
            dispatchOffsets()
        }

        /** Which of the two the log is about: they are there side by side while the user sets the wallpaper. */
        private fun name() = if (isPreview) "The system's preview" else "The wallpaper"

        /** The launcher's offset, or none with the setting off: every engine stays where it is then. */
        private fun dispatchOffsets() {
            val (xOffset, xOffsetStep) = launcherOffsets ?: return
            if (scrollsWithPages) {
                wallpaperEngine?.onOffsetsChanged(xOffset, xOffsetStep)
            } else {
                wallpaperEngine?.onOffsetsChanged(NO_PAGES_OFFSET, 0f)
            }
        }

        // API 30+: the system zooms the wallpaper out while unlocking, opening the shade or an app.
        override fun onZoomChanged(zoom: Float) {
            super.onZoomChanged(zoom)
            wallpaperEngine?.onZoomChanged(zoom)
        }

        // EngineHost: called from the engines' threads.

        override fun showPlaceholder(reason: String, error: Throwable?) {
            mainHandler.post {
                if (destroyed) return@post
                // An error: the reporting tree turns it into a crash report with the GPU and the reason.
                Timber.e(error, "Placeholder instead of %s: %s", currentWallpaper, reason)
                failedWallpaper = currentWallpaper
                failedAtMs = SystemClock.elapsedRealtime()
                createEngine()
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder?) {
            super.onSurfaceCreated(holder)
            Timber.d("%s has a surface", name())
            surfaceHolder = holder
            createEngine()
        }

        private fun createEngine(
            wallpaper: WallpaperSpec? = activeWallpaper.value,
            surfaceHolder: SurfaceHolder? = this.surfaceHolder
        ) {
            if (surfaceHolder == null || !loaded) return
            wallpaperEngine?.release()
            if (wallpaper != currentWallpaper) {
                currentWallpaper = wallpaper
                failedWallpaper = null
            }
            val shownWallpaper = wallpaper?.takeIf { it != failedWallpaper }
            Timber.i("%s shows %s", name(), shownWallpaper ?: "the placeholder")
            wallpaperEngine = wallpaperEngineFactory
                // The picker's preview lives beside the wallpaper itself, which has decoders of its own: it cuts.
                .create(baseContext, { surfaceHolder }, shownWallpaper, isPreview, this, if (isPreview) SeriesSwitch.CUT else seriesSwitch)
                .also { if (!isVisible) it.pause() }
            // From the page the launcher is on, not from the middle until the next swipe.
            dispatchOffsets()
            computeColors(shownWallpaper)
        }

        /** From the wallpaper on screen: the placeholder's when it failed. Small bitmaps are enough for colors. */
        private fun computeColors(wallpaper: WallpaperSpec?) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return

            computeColorsJob?.cancel()
            // A series takes its colours from its first slide, for good: each change re-themes the phone (12+).
            val colorSource = if (wallpaper is WallpaperSpec.Series) wallpaper.slides.firstOrNull() else wallpaper
            computeColorsJob = engineScope.launch(Dispatchers.IO) {
                val builtIn = (colorSource as? WallpaperSpec.BuiltIn)?.let { builtIns[it.wallpaper] }
                if (builtIn != null) {
                    builtIn.colorChanges().collect {
                        computedColors = builtIn.colors()
                        notifyColorsChanged()
                    }
                    return@launch
                }
                computedColors = when (colorSource) {
                    // Without a provider for it.
                    is WallpaperSpec.BuiltIn -> null
                    is WallpaperSpec.Media -> decodeSmall(colorSource.picturePath, colorSource.tint)?.let(::colorsOf)
                    // The thumbnail is the frame before the export tinted it.
                    is WallpaperSpec.ProcessedVideo ->
                        decodeSmall(colorSource.thumbnailPath, colorSource.tint)?.let(::colorsOf)
                    // Not a slide: the factory leaves them out.
                    is WallpaperSpec.Series,
                    null -> {
                        val frame = surfaceHolder?.surfaceFrame
                        val height = if (frame == null || frame.width() <= 0) COLORS_SIZE else COLORS_SIZE * frame.height() / frame.width()
                        applicationContext.resources.getDrawable(R.drawable.bg_engine_empty, null)
                            .toBitmap(COLORS_SIZE, height.coerceAtLeast(1))
                            .let(::colorsOf)
                    }
                }
                notifyColorsChanged()
            }
        }
    }
}
