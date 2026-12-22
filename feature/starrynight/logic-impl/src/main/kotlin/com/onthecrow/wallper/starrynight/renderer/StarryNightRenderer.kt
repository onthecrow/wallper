package com.onthecrow.wallper.starrynight.renderer

import android.content.res.AssetManager
import android.opengl.GLES30
import com.onthecrow.wallper.core.gl.GLWallpaperRenderer
import com.onthecrow.wallper.core.gl.Gl
import com.onthecrow.wallper.core.gl.GlProgram
import com.onthecrow.wallper.core.gl.ShaderLibrary
import com.onthecrow.wallper.starrynight.data.PaintingInfo
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.data.PaintingPart
import com.onthecrow.wallper.starrynight.data.PaintingTexture
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingView
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.sqrt

/**
 * Draws the painting stroke by stroke. First its paint and how high it stands, into a target of its own: the sky
 * and then the ground, each the blurred painting under its strokes in the order they were painted, every stroke a
 * ribbon with its piece of the painting on it. Then the light on that relief, with the glow of the stars, the moon
 * and the windows, into whatever framebuffer is bound: the window, or a series' target while it blends two slides.
 *
 * Its owner makes the frames elsewhere and hands over the newest one ([submit]). It gives the painting too, piece
 * by piece ([give]): each goes to the GPU at the next draw and is let go of then.
 *
 * @param onPaintingLost the painting on the GPU died with the context and is to be given again. GL thread.
 * @param onFailure once: this device can't draw it. GL thread.
 */
internal class StarryNightRenderer(
    assets: AssetManager,
    private val onPaintingLost: () -> Unit = {},
    private val onFailure: (Throwable) -> Unit = {},
) : GLWallpaperRenderer() {

    private val shaders = ShaderLibrary(assets, PaintingLoader.DIRECTORY)
    private val latest = AtomicReference<StarryNightFrame?>(null)
    private val given = AtomicReference<Given?>(null)

    private var programs: Programs? = null
    private var canvas: PaintingOnGpu? = null
    private var target: Target? = null
    private var width = 0
    private var height = 0
    private var failed = false
    private val boundFramebuffer = IntArray(1)

    /** The last frame drew the painting: until it is loaded, and without its shaders, a frame is black. */
    override var hasPicture = false
        private set

    /** Any thread. Request a render afterwards. */
    fun submit(frame: StarryNightFrame) = latest.set(frame)

    /**
     * Any thread. Request a render afterwards, and give the next piece once this one is taken: what comes earlier
     * takes its place. The first piece starts the painting anew.
     */
    fun give(part: PaintingPart): Deferred<Unit> = Given(part).also(given::set).taken

    override fun onSurfaceCreated() = Unit

    override fun onSurfaceChanged(width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    override fun onDrawFrame(): Boolean {
        hasPicture = false
        // Read first, as setting up binds others.
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, boundFramebuffer, 0)
        val output = boundFramebuffer[0]
        if (!failed) {
            try {
                given.getAndSet(null)?.let(::take)
                val frame = latest.get()
                if (frame != null && width > 0 && height > 0) hasPicture = draw(frame, output)
            } catch (e: RuntimeException) {
                fail(e)
            } catch (e: OutOfMemoryError) {
                // The piece it was about is gone: drawn on, the picture would stay black for good.
                fail(e)
            }
        }
        if (!hasPicture) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, output)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        return hasPicture
    }

    private fun fail(error: Throwable) {
        failed = true
        onFailure(error)
    }

    private fun take(next: Given) {
        when (val part = next.part) {
            is PaintingPart.Lines -> {
                canvas?.release()
                canvas = null // the new one may throw
                canvas = PaintingOnGpu(part)
            }
            // Without the first one it is of a painting that went with its context: that one comes again.
            is PaintingPart.Pixels -> canvas?.add(part)
        }
        next.taken.complete(Unit)
    }

    private fun draw(frame: StarryNightFrame, output: Int): Boolean {
        val programs = programs ?: Programs(shaders).also { programs = it }
        val canvas = canvas?.takeIf { it.isWhole } ?: return false
        val target = target?.takeIf { it.isFor(width, height) } ?: run {
            target?.release()
            target = null
            Target.of(width, height).also { target = it }
        }
        val view = PaintingFit(width, height).view(frame.settings, frame.pageOffset)
        canvas.keepWhatIsIn(view)

        target.bind()
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        for (isGround in booleanArrayOf(false, true)) {
            if (isGround) GLES30.glEnable(GLES30.GL_BLEND) else GLES30.glDisable(GLES30.GL_BLEND)
            val paint = canvas[if (isGround) PaintingTexture.GROUND else PaintingTexture.SKY]
            programs.base.start(canvas.info, view, frame)
            programs.base.texture("uPaint", 0, GLES30.GL_TEXTURE_2D, paint)
            programs.base.texture("uMasks", 1, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.MASKS])
            programs.base.setInt("uIsGround", if (isGround) 1 else 0)
            Gl.drawFullscreen()

            GLES30.glEnable(GLES30.GL_BLEND)
            programs.stroke.start(canvas.info, view, frame)
            programs.stroke.texture("uPaint", 0, GLES30.GL_TEXTURE_2D, paint)
            programs.stroke.texture("uLines", 1, GLES30.GL_TEXTURE_2D, canvas.lines)
            programs.stroke.texture("uBristles", 2, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.BRISTLES])
            canvas.drawStrokes(isGround)
        }
        GLES30.glDisable(GLES30.GL_BLEND)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, output)
        GLES30.glViewport(0, 0, width, height)
        Gl.discardColor(defaultFramebuffer = output == 0)
        light(programs.light, canvas, target, view, frame)
        Gl.drawFullscreen()
        return true
    }

    private fun light(program: GlProgram, canvas: PaintingOnGpu, target: Target, view: PaintingView, frame: StarryNightFrame) {
        program.start(canvas.info, view, frame)
        program.texture("uPicture", 0, GLES30.GL_TEXTURE_2D, target.colour)
        program.texture("uHeight", 1, GLES30.GL_TEXTURE_2D, target.relief)
        program.texture("uMasks", 2, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.MASKS])
        program.texture("uGlow", 3, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.GLOW])
        program.set("uPixel", 1f / target.width, 1f / target.height)
        program.set("uLight", frame.lightX, frame.lightY)
        // The slope is taken over the same way on the painting, whatever the screen's resolution.
        program.set("uSharp", maxOf(1f, target.height / view.height / SHARPEST_ROWS))
        program.set("uMoon", canvas.info.moon.x, canvas.info.moon.y, canvas.info.moon.radius)
        program.set("uLevel", frame.level)
    }

    private fun GlProgram.start(info: PaintingInfo, view: PaintingView, frame: StarryNightFrame) {
        use()
        set("uAspect", info.aspect)
        set("uView", view.x, view.y, view.width, view.height)
        set("uTime", frame.seconds)
        set("uCypress", info.cypress.x, info.cypress.halfWidth, info.cypress.top, info.cypress.base)
    }

    override fun onContextLost() {
        // Its objects are gone with it.
        val hadPainting = canvas != null
        hasPicture = false
        programs = null
        canvas = null
        target = null
        if (hadPainting) onPaintingLost()
    }

    override fun dispose() {
        hasPicture = false
        programs?.release()
        programs = null
        canvas?.release()
        canvas = null
        target?.release()
        target = null
    }

    private class Given(val part: PaintingPart) {
        val taken = CompletableDeferred<Unit>()
    }

    private class Programs(shaders: ShaderLibrary) {
        private val full = shaders.source("full.vert")
        val base = GlProgram(full, shaders.source("base.frag"), "base")
        val stroke = GlProgram(shaders.source("stroke.vert"), shaders.source("stroke.frag"), "stroke")
        val light = GlProgram(full, shaders.source("light.frag"), "light")

        fun release() = listOf(base, stroke, light).forEach(GlProgram::release)
    }

    /** Where the strokes are painted: their colour, and how high the paint stands. */
    private class Target private constructor(private val screenWidth: Int, private val screenHeight: Int) {
        /** No more pixels than [MOST_PIXELS]: the painting itself has no more detail for them. */
        private val scale = minOf(1.0, sqrt(MOST_PIXELS / (screenWidth.toDouble() * screenHeight)))
        val width = maxOf(1, (screenWidth * scale).toInt())
        val height = maxOf(1, (screenHeight * scale).toInt())
        val colour = texture(GLES30.GL_RGBA8, 1, width, height)
        val relief = texture(GLES30.GL_R8, 1, width, height)
        private val framebuffer = Gl.genFramebuffer()

        init {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
            attach(GLES30.GL_COLOR_ATTACHMENT0, colour)
            attach(GLES30.GL_COLOR_ATTACHMENT1, relief)
            GLES30.glDrawBuffers(BOTH.size, BOTH, 0)
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            check(status == GLES30.GL_FRAMEBUFFER_COMPLETE) { "No target for the strokes: $status" }
        }

        private fun attach(point: Int, texture: Int) =
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, point, GLES30.GL_TEXTURE_2D, texture, 0)

        fun isFor(width: Int, height: Int) = screenWidth == width && screenHeight == height

        /** For a frame that paints every pixel: what is there is let go of, not read back first. */
        fun bind() {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
            GLES30.glViewport(0, 0, width, height)
            GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, BOTH.size, BOTH, 0)
        }

        fun release() {
            GLES30.glDeleteFramebuffers(1, intArrayOf(framebuffer), 0)
            Gl.deleteTexture(colour)
            Gl.deleteTexture(relief)
        }

        companion object {
            private val BOTH = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_COLOR_ATTACHMENT1)

            fun of(width: Int, height: Int) = Target(width, height)
        }
    }

    internal companion object {
        /** 1080 x 2400. */
        private const val MOST_PIXELS = 2_592_000.0
        private const val SHARPEST_ROWS = 1800f

        /** A texture with room for [levels], smoothed between its pixels and levels, its edge going on past it. */
        fun texture(format: Int, levels: Int, width: Int, height: Int): Int {
            val texture = Gl.genTexture()
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, levels, format, width, height)
            Gl.clampLinear(GLES30.GL_TEXTURE_2D)
            if (levels > 1) {
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            }
            return texture
        }
    }
}
