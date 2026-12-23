package com.onthecrow.wallper.starrynight.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.view.Choreographer
import android.view.Display
import android.view.Surface
import android.view.SurfaceHolder
import android.view.View
import androidx.core.content.ContextCompat
import com.onthecrow.wallper.core.engine.EngineHost
import com.onthecrow.wallper.core.engine.FadeIn
import com.onthecrow.wallper.core.engine.SlideStart
import com.onthecrow.wallper.core.engine.ThermalStatusWatch
import com.onthecrow.wallper.core.engine.VsyncPacing
import com.onthecrow.wallper.core.engine.WallpaperEngine
import com.onthecrow.wallper.core.engine.WallpaperSettings
import com.onthecrow.wallper.core.gl.GlClient
import com.onthecrow.wallper.core.gl.GlLink
import com.onthecrow.wallper.core.gl.OwnGl
import com.onthecrow.wallper.core.gl.ShaderException
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.data.StarryNightSettingsStore
import com.onthecrow.wallper.starrynight.renderer.StarryNightRenderer
import com.onthecrow.wallper.starrynight.scene.Heat
import com.onthecrow.wallper.starrynight.scene.PaintingPace
import com.onthecrow.wallper.starrynight.scene.StarryNightScene
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.Executor

/**
 * «The Starry Night» as the wallpaper: a [StarryNightRenderer] on an ES 3.0 GL thread, fed by a
 * [StarryNightScene]. Frames are paced by `Choreographer` on a callback thread, as [PaintingPace] says: none while
 * hidden, a still picture in Battery Saver and on a hot phone if the user wants it («Save battery»).
 *
 * Hidden, it does no work: no frames, no accelerometer, no GL heartbeat. Only listeners that cost nothing until
 * they fire stay registered.
 *
 * As a series' [slide] it starts hidden, on the GL host it is given: it loads the painting and draws it off screen
 * once. From then on it is ready to [show], and it appears whole, without the fade from black.
 *
 * Everything except the [WallpaperEngine] overrides runs on the callback thread.
 */
internal class StarryNightWallpaperEngine(
    private val context: Context,
    surfaceHolder: () -> SurfaceHolder,
    private val host: EngineHost,
    private val settingsStore: StarryNightSettingsStore,
    private val wallpaperSettings: Flow<WallpaperSettings>,
    private val loader: PaintingLoader,
    private val slide: SlideStart? = null,
) : WallpaperEngine() {

    private val holder = surfaceHolder()

    private val callbackThread = HandlerThread("StarryNightFrames").apply { start() }
    private val handler = Handler(callbackThread.looper)

    /** Where the thermal listener is added and removed (see [ThermalStatusWatch]). */
    private val mainHandler = Handler(Looper.getMainLooper())

    // What escapes (no memory for the painting) ends in the placeholder, not in a crash of the process that
    // draws the wallpaper.
    private val scope = CoroutineScope(
        SupervisorJob() + handler.asCoroutineDispatcher("StarryNightFrames") +
            CoroutineExceptionHandler { _, error -> host.showPlaceholder("The Starry Night failed", error) },
    )

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private val display: Display? = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    // Callback thread state.
    private val scene = StarryNightScene()

    /** A slide takes over from another picture: it comes whole, not out of black. */
    private val fade = if (slide == null) FadeIn() else null
    private var loading: Job? = null

    /** The painting is on the GPU: frames before that are black, and the fade waits for it. */
    private var hasPainting = false
    private var visible = slide == null

    /** A slide made off screen, until its first picture: hidden, yet it draws for it. */
    private var warming = slide != null
    private var inBatterySaver = powerManager?.isPowerSaveMode == true

    /** The user's «Save battery»: without it neither Battery Saver nor heat stops the picture. */
    private var savesBattery = false
    private var heat = Heat.NONE
    private var lastDrawnNanos = Long.MIN_VALUE

    /** The strokes last moved then: while the pages move they keep to their own pace, and the frames between move only the picture. */
    private var strokesMovedNanos = Long.MIN_VALUE

    /** The pages count as moving until then. */
    private var swipedUntilNanos = Long.MIN_VALUE

    private var frameScheduled = false

    /** The pending frame callback ends a sleep between frames: [wake] may cut it short. */
    private var frameDelayed = false

    /** A still picture shows everything there is to show. */
    private var stillDrawn = false
    private var sensorRegistered = false

    /** Only to skip repeated `Surface.setFrameRate` calls (API 30+). */
    private var appliedFrameRate = -1

    @Volatile
    private var released = false

    /** A slide's window went on to the next slide: its frame rate is that one's to ask for. */
    @Volatile
    private var windowHandedOver = false
    private val choreographer: Choreographer by lazy { Choreographer.getInstance() } // the callback looper's
    private val frameCallback = Choreographer.FrameCallback(::onVsync)

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) =
            scene.light.onUp(event.values[0], event.values[1], event.values[2], displayRotationDeg())

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            inBatterySaver = powerManager?.isPowerSaveMode == true
            logBatterySaver()
            redraw()
        }
    }

    // The watch holds the listener: nothing here may, not even a lambda (see ThermalStatusWatch).
    private val thermalWatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
        ThermalStatusWatch(powerManager, ::onThermalStatus)
    } else {
        null
    }

    private val gl: GlLink<StarryNightRenderer> = (slide?.gl ?: OwnGl(holder)).open(handler, Renderers())

    init {
        Timber.tag(TAG).d("created%s%s", if (slide != null) " as a slide" else "", if (inBatterySaver) ", Battery Saver is on" else "")
        gl.start()
        handler.post {
            ContextCompat.registerReceiver(
                context, powerReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                null, handler, ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                powerManager?.currentThermalStatus?.let(::onThermalStatus)
            }
            scene.settings = settingsStore.settings.value
            settingsStore.settings
                .onEach { settings ->
                    if (settings == scene.settings) return@onEach
                    // It compiles a shader of its own, and may fill a table.
                    if (settings.speedups != scene.settings.speedups) gl.expectSlowFrame()
                    scene.settings = settings
                    redraw()
                }
                .launchIn(scope)
            wallpaperSettings
                .map { it.pausesToSaveBattery }
                .distinctUntilChanged()
                .onEach { saves ->
                    if (saves == savesBattery) return@onEach
                    savesBattery = saves
                    if (inBatterySaver) logBatterySaver()
                    redraw()
                }
                .launchIn(scope)
            loadPainting()
            if (!warming) onVisible(true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalWatch != null) {
            val executor = Executor { command -> handler.post { if (!released) command.run() } }
            mainHandler.post { thermalWatch.add(executor) }
        }
    }

    override fun pause() {
        handler.post { onVisible(false) }
    }

    override fun resume() {
        handler.post { onVisible(true) }
    }

    override fun show() {
        handler.post { gl.show() }
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        gl.onSurfaceChanged(width, height)
        handler.post(::redraw)
    }

    // The system frees the window right after this returns: wait for the EGL surface to go.
    override fun onSurfaceDestroyed() {
        gl.onSurfaceDestroyed(SURFACE_DESTROY_WAIT_MS)
        if (slide != null) {
            // Now, not when this engine is released: by then the next slide may have asked for its own rate.
            windowHandedOver = true
            setFrameRate(NO_FRAME_RATE)
        }
    }

    override fun onOffsetsChanged(xOffset: Float, xOffsetStep: Float) {
        handler.post {
            // The launcher counts from the left also where its first page is the rightmost one.
            scene.pagesGoLeft = isWrittenFromTheRight()
            // No step: there are no pages, or the user doesn't want the picture to go with them.
            val page = (if (scene.pagesGoLeft) 1 - xOffset else xOffset).takeIf { xOffsetStep != 0f }
            if (page == scene.pageOffset) return@post
            scene.pageOffset = page
            swipedUntilNanos = System.nanoTime() + SWIPE_NANOS
            // Held on a hot phone, the picture keeps still whatever the launcher does.
            if (!savesBattery || heat != Heat.HOT) redraw()
        }
    }

    override fun release() {
        Timber.tag(TAG).d("released")
        released = true
        handler.post {
            scope.cancel()
            choreographer.removeFrameCallback(frameCallback)
            listen(false)
            runCatching { context.unregisterReceiver(powerReceiver) }
            // Slides that share a GL thread hand no window over: the next one may never say what rate it wants.
            if (slide != null) applyFrameRate(NO_FRAME_RATE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalWatch != null) {
            mainHandler.post { thermalWatch.remove() }
        }
        // Runs after the teardown above on the callback thread, and waits for both.
        gl.release(STOP_TIMEOUT_MS)
        callbackThread.quitSafely()
    }

    // ---------- callback thread ----------

    private fun onVisible(isVisible: Boolean) {
        visible = isVisible
        if (isVisible) {
            gl.setVisible(true)
            stillDrawn = false
            lastDrawnNanos = Long.MIN_VALUE
            strokesMovedNanos = Long.MIN_VALUE
            draw(System.nanoTime()) // a fresh frame right away, never a stale one
            pace(targetFps(System.nanoTime()))
            scheduleFrame()
        } else {
            choreographer.removeFrameCallback(frameCallback)
            frameScheduled = false
            gl.setVisible(false)
            pace(VsyncPacing.STILL)
        }
    }

    private fun onThermalStatus(status: Int) {
        val before = heat
        heat = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> Heat.NONE
            status >= PowerManager.THERMAL_STATUS_SEVERE -> Heat.HOT
            status >= PowerManager.THERMAL_STATUS_MODERATE -> Heat.WARM
            else -> Heat.NONE
        }
        if (heat != before) Timber.tag(TAG).i("The phone's heat is %s (%d)", heat, status)
        redraw()
    }

    /**
     * Reads the painting and hands it to the renderer: at the start, and again when the GPU has lost it or another
     * GL thread took over. Hidden too: the wallpaper was picked in the app, and is to be there once that is closed.
     */
    private fun loadPainting() {
        val reason = if (loading == null) "" else ", again: the GPU has lost it"
        hasPainting = false
        val before = loading
        loading = scope.launch {
            // Nothing of it may come between this one's pieces.
            before?.cancelAndJoin()
            loader.load { part ->
                // The frame that takes the last one compiles its shaders too.
                gl.expectSlowFrame()
                val taken = gl.renderer.give(part)
                // Not with a frame: hidden, none is drawn. A slide draws for it, also while it warms up, and what it
                // does between the frames another slide would find in the context.
                if (slide == null) gl.post { it.takeGiven() } else gl.requestRender()
                taken.await()
            }
            Timber.tag(TAG).i("The painting is there%s%s", if (visible) "" else ", hidden", reason)
            hasPainting = true
            stillDrawn = false
            // Hidden, no frame is coming: a slide that warms up draws the one that has its picture.
            if (visible) wake() else if (warming) draw(System.nanoTime())
        }
    }

    private fun logBatterySaver() = Timber.tag(TAG).i(
        "Battery Saver is %s",
        if (!inBatterySaver) "off" else if (savesBattery) "on: the picture stands still" else "on: the picture moves all the same",
    )

    private fun redraw() {
        stillDrawn = false
        wake()
    }

    /** A frame callback after [delayMs], or the next vsync; nothing if one is already coming. */
    private fun scheduleFrame(delayMs: Long = 0) {
        if (!visible || frameScheduled || released) return
        frameScheduled = true
        frameDelayed = delayMs > 0
        if (frameDelayed) {
            choreographer.postFrameCallbackDelayed(frameCallback, delayMs)
        } else {
            choreographer.postFrameCallback(frameCallback)
        }
    }

    /** Something on screen changed: draw at the next vsync rather than when the sleep between frames ends. */
    private fun wake() {
        if (frameScheduled && frameDelayed) {
            choreographer.removeFrameCallback(frameCallback)
            frameScheduled = false
        }
        scheduleFrame()
    }

    private fun onVsync(frameNanos: Long) {
        frameScheduled = false
        if (!visible) return
        val fps = targetFps(frameNanos)
        pace(fps)
        if (fps == VsyncPacing.STILL) {
            // Nothing more until something changes.
            if (!stillDrawn) draw(frameNanos)
            stillDrawn = true
            return
        }
        if (VsyncPacing.isDue(frameNanos, lastDrawnNanos, fps, vsyncNanos())) {
            draw(frameNanos)
            // When the motion stops, one more still frame shows where it came to rest.
            stillDrawn = false
        }
        scheduleFrame(VsyncPacing.sleepMs(frameNanos, lastDrawnNanos, fps, vsyncNanos()))
    }

    private fun draw(frameNanos: Long) {
        val pace = PaintingPace.fps(isSwiped = false, savesBattery, inBatterySaver, heat)
        val waits = pace != VsyncPacing.STILL && scene.settings.speedups.slidesPainted &&
            !VsyncPacing.isDue(frameNanos, strokesMovedNanos, pace, vsyncNanos())
        if (!waits) strokesMovedNanos = frameNanos
        val frame = scene.frame(frameNanos, moves = pace != VsyncPacing.STILL, waits = waits)
        // A still frame can't fade in: it would be black until something changes.
        val level = when {
            fade == null || !hasPainting -> 1f
            else -> fade.level(frameNanos, still = targetFps(frameNanos) == VsyncPacing.STILL).toFloat()
        }
        gl.renderer.submit(frame.copy(level = level))
        gl.requestRender()
        lastDrawnNanos = frameNanos
    }

    private fun targetFps(nanos: Long): Int =
        PaintingPace.fps(isSwiped = nanos < swipedUntilNanos, savesBattery, inBatterySaver, heat)

    /** What follows from the rate: whether frames are expected, the light, the display's own rate. */
    private fun pace(fps: Int) {
        gl.setFramesExpected(VsyncPacing.expectsFrames(visible, fps))
        listen(visible && fps != VsyncPacing.STILL && !(savesBattery && inBatterySaver))
        if (visible) applyFrameRate(fps)
    }

    /** To the accelerometer, which the light follows. */
    private fun listen(listens: Boolean) {
        if (listens == sensorRegistered) return
        sensorRegistered = if (listens) {
            accelerometer != null && sensorManager?.registerListener(sensorListener, accelerometer, SENSOR_PERIOD_US, handler) == true
        } else {
            sensorManager?.unregisterListener(sensorListener)
            false
        }
    }

    private fun applyFrameRate(fps: Int) {
        if (fps == appliedFrameRate || windowHandedOver) return
        appliedFrameRate = fps
        setFrameRate(fps)
    }

    /** Any thread. */
    private fun setFrameRate(fps: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching { holder.surface.setFrameRate(fps.toFloat(), Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) }
    }

    /** The phone's language, as the launcher has it: the app's own resources may have settled for another. */
    private fun isWrittenFromTheRight(): Boolean =
        Resources.getSystem().configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    private fun vsyncNanos(): Long = (1e9 / (display?.refreshRate?.takeIf { it > 0f } ?: 60f)).toLong()

    private fun displayRotationDeg(): Int = when (display?.rotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    /** What the GL side asks of this engine: a renderer of its own for each GL thread. */
    private inner class Renderers : GlClient<StarryNightRenderer> {
        override val glesVersion = 3

        override fun newRenderer(): StarryNightRenderer {
            lateinit var renderer: StarryNightRenderer
            renderer = StarryNightRenderer(
                context.assets,
                onPaintingLost = { handler.post { if (gl.isCurrent(renderer)) loadPainting() } },
                onFailure = { error ->
                    // These would only come again; anything else may be a context the driver took away.
                    if (error is ShaderException || error is OutOfMemoryError) gl.fail(renderer, error) else gl.restart(renderer, error)
                },
            )
            return renderer
        }

        // A new renderer starts without the painting; nothing keeps a copy of it.
        override fun afterRestart() = loadPainting()

        override fun onFirstPicture() {
            warming = false
            slide?.onReady?.invoke()
        }

        override fun onGiveUp(reason: String, error: Throwable?) = host.showPlaceholder(reason, error)
    }

    private companion object {
        const val TAG = "StarryNight"

        /** Ten times a second: the light follows the phone slowly. */
        const val SENSOR_PERIOD_US = 100_000

        /** The launcher says where its pages are at every frame of a swipe: a pause this long ends it. */
        const val SWIPE_NANOS = 250_000_000L
        const val STOP_TIMEOUT_MS = 1_500L
        const val SURFACE_DESTROY_WAIT_MS = 1_000L

        /** `Surface.setFrameRate`'s «no preference». */
        const val NO_FRAME_RATE = 0
    }
}
