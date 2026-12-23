package com.onthecrow.wallper.starrynight.view

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.starrynight.renderer.PaintingPreview
import com.onthecrow.wallper.starrynight.renderer.PaintingPreviewFactory
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.PaintingView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * The painting as the wallpaper draws it, its strokes moving, [view] of it: read every frame, so that nothing is
 * composed again for it. It is drawn at once when it moves and about as often as on the wallpaper when it doesn't:
 * it costs too much to be drawn at the display's rate for nothing.
 *
 * @param view null while there is nothing to draw yet.
 * @param beyond what is round the painting, where [view] reaches past its edges.
 * @param onFailure this device can't show it.
 */
@Composable
internal fun LivePainting(
    view: () -> PaintingView?,
    speedups: PaintingSpeedups,
    tint: Tint?,
    beyond: Color,
    onFailure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Android Studio previews have no GL and no renderer: the controls around still show.
    if (LocalInspectionMode.current) {
        Box(modifier = modifier)
        return
    }
    val previews = LocalPaintingPreviews.current
    val currentScene by rememberUpdatedState { view()?.let { Scene(it, speedups, tint, beyond.toArgb()) } }
    val currentOnFailure by rememberUpdatedState(onFailure)
    var made by remember { mutableStateOf<PaintingSurfaceView?>(null) }
    made?.let { surface ->
        LifecycleResumeEffect(surface) {
            surface.onResume()
            onPauseOrDispose { surface.onPause() }
        }
        LaunchedEffect(surface) {
            var drawnNanos = 0L
            while (true) {
                withFrameNanos { now ->
                    val next = currentScene()
                    if (next != null && (next != surface.scene || now - drawnNanos >= FRAME_NANOS)) {
                        surface.scene = next
                        surface.requestRender()
                        drawnNanos = now
                    }
                }
            }
        }
    }
    AndroidView(
        factory = { context ->
            PaintingSurfaceView(context, previews, onFailure = { currentOnFailure() }).also { made = it }
        },
        onRelease = { released ->
            if (made === released) made = null
            released.preview.release()
        },
        modifier = modifier,
    )
}

/** Where the preview's renderer comes from: logic-impl, provided by the screen's navigation entry and the page. */
internal val LocalPaintingPreviews = staticCompositionLocalOf<PaintingPreviewFactory> {
    error("No PaintingPreviewFactory: provide LocalPaintingPreviews around the screen")
}

private data class Scene(val view: PaintingView, val speedups: PaintingSpeedups, val tint: Tint?, val beyond: Int)

/** Made only here, never from a layout file: it needs no constructor for one. */
@SuppressLint("ViewConstructor")
private class PaintingSurfaceView(context: Context, previews: PaintingPreviewFactory, onFailure: () -> Unit) : GLSurfaceView(context) {

    /** The next frame's. */
    @Volatile
    var scene: Scene? = null

    val preview: PaintingPreview

    init {
        setEGLContextClientVersion(GLES_VERSION)
        // Or the painting is read and uploaded anew each time the app comes back.
        preserveEGLContextOnPause = true
        setRenderer(PaintingRenderer())
        renderMode = RENDERMODE_WHEN_DIRTY
        // It asks for frames from other threads as it is loaded: only now is there something to ask.
        preview = previews.create(onChanged = ::requestRender, onFailure = { onFailure() })
    }

    private inner class PaintingRenderer : Renderer {
        private val startedNanos = System.nanoTime()

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) = preview.onSurfaceCreated()

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = preview.onSurfaceChanged(width, height)

        override fun onDrawFrame(gl: GL10?) {
            val scene = scene ?: return
            preview.draw(System.nanoTime() - startedNanos, scene.view, scene.speedups, scene.tint, scene.beyond)
        }
    }
}

private const val GLES_VERSION = 3

/** 30 frames a second, with room for a vsync that comes a little early. */
private const val FRAME_NANOS = 30_000_000L
