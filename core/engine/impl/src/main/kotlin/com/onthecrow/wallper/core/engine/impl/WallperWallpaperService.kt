package com.onthecrow.wallper.core.engine.impl

import android.app.WallpaperColors
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewConfiguration
import androidx.annotation.RequiresApi
import androidx.core.graphics.drawable.toBitmap
import com.onthecrow.wallper.core.engine.ActiveWallpaperSource
import com.onthecrow.wallper.core.engine.EngineHost
import com.onthecrow.wallper.core.engine.WallpaperEngine
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.engine.impl.engine.WallpaperEngineFactory
import com.onthecrow.wallper.core.engine.impl.pages.LauncherPages
import com.onthecrow.wallper.core.engine.impl.pages.PageOffset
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
        val NO_PAGES = PageOffset(offset = 0.5f, step = 0f)

        /** How fast a lifted finger turns a page, in dp a second, as in Android's launcher. */
        const val FLICK_SPEED_DP = 500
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

        /** The last page offset and step the system gave; null until it gives any. */
        private var systemOffset: PageOffset? = null

        /** Where the pages are, also with a launcher that doesn't say: the finger tells then. */
        private val launcherPages = LauncherPages(
            slop = ViewConfiguration.get(this@WallperWallpaperService).scaledTouchSlop.toFloat(),
            flickSpeed = FLICK_SPEED_DP * resources.displayMetrics.density,
            startsAtRight = Resources.getSystem().configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL,
        )

        /** Whose word on the pages the log had last. */
        private var isLauncherSilent: Boolean? = null
        private var isPageFrameAsked = false
        private val pageFrame = Choreographer.FrameCallback { frameTimeNanos ->
            isPageFrameAsked = false
            dispatchOffsets(frameTimeNanos / 1_000_000)
        }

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
                    // The system's preview has no pages under it to swipe.
                    setTouchEventsEnabled(scrolls && !isPreview)
                    launcherPages.onCancel(SystemClock.uptimeMillis())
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
                dispatchOffsets()
                wallpaperEngine?.resume()
            } else {
                launcherPages.onCancel(SystemClock.uptimeMillis())
                dropPageFrame()
                wallpaperEngine?.pause()
            }
        }

        override fun onDestroy() {
            super.onDestroy()
            Timber.i("%s is destroyed", name())
            destroyed = true
            mainHandler.removeCallbacksAndMessages(null)
            dropPageFrame()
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
            systemOffset = PageOffset(xOffset, xOffsetStep)
            launcherPages.onOffset(xOffset, xOffsetStep, SystemClock.uptimeMillis())
            dispatchOffsets()
        }

        /** Only while the wallpaper goes with the pages: a silent launcher's are where the finger takes them. */
        override fun onTouchEvent(event: MotionEvent) {
            super.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> launcherPages.onDown(event.x, event.y, event.eventTime)
                MotionEvent.ACTION_MOVE ->
                    launcherPages.onMove(event.x, event.y, event.eventTime, resources.displayMetrics.widthPixels)
                MotionEvent.ACTION_UP -> launcherPages.onUp(event.x, event.eventTime)
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> launcherPages.onCancel(event.eventTime)
            }
            askForPageFrame()
        }

        /** One place of the pages for each frame, however many touches come in it. */
        private fun askForPageFrame() {
            if (isPageFrameAsked || !isVisible || !launcherPages.isMoving(SystemClock.uptimeMillis())) return
            isPageFrameAsked = true
            Choreographer.getInstance().postFrameCallback(pageFrame)
        }

        private fun dropPageFrame() {
            isPageFrameAsked = false
            Choreographer.getInstance().removeFrameCallback(pageFrame)
        }

        /** Which of the two the log is about: they are there side by side while the user sets the wallpaper. */
        private fun name() = if (isPreview) "The system's preview" else "The wallpaper"

        /** Where the pages are, or that there are none with the setting off: every engine stays where it is then. */
        private fun dispatchOffsets(timeMs: Long = SystemClock.uptimeMillis()) {
            val pages = when {
                !scrollsWithPages -> NO_PAGES
                isPreview -> systemOffset ?: return
                else -> launcherPages.at(timeMs)
            }
            wallpaperEngine?.onOffsetsChanged(pages.offset, pages.step)
            if (scrollsWithPages && !isPreview) {
                logWhoTellsPages()
                if (launcherPages.isSettling(timeMs)) askForPageFrame()
            }
        }

        /** For a feedback's log: whether this phone's launcher says where its pages are. */
        private fun logWhoTellsPages() {
            if (systemOffset == null || launcherPages.isSilent == isLauncherSilent) return
            isLauncherSilent = launcherPages.isSilent
            if (launcherPages.isSilent) {
                Timber.i("The launcher doesn't say where its pages are (the system gave %s): following the finger", systemOffset)
            } else {
                Timber.i("The launcher says where its pages are: %s", systemOffset)
            }
        }

        // API 30+: the system zooms the wallpaper out while unlocking, opening the shade or an app.
        override fun onZoomChanged(zoom: Float) {
            super.onZoomChanged(zoom)
            launcherPages.onZoom(zoom, SystemClock.uptimeMillis())
            askForPageFrame()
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
