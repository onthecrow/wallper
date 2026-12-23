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
import com.onthecrow.wallper.starrynight.scene.PaintedPart
import com.onthecrow.wallper.starrynight.scene.PaintedScreen
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.PaintingView
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.corners
import com.onthecrow.wallper.starrynight.scene.placeOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.sqrt

/**
 * Draws the painting. First its paint and how high it stands, into a target of its own: the painting itself, its own
 * strokes carried along (`scan.frag`). Then the light on that relief, with the glow of the stars, the moon and the
 * windows, into whatever framebuffer is bound: the window, or a series' target while it blends two slides.
 *
 * A frame of the same moment as the one before, only of another place, needs no painting: the light goes on what is
 * painted, moved, for as long as that has all the screen shows ([PaintedScreen]). [PaintingSpeedups] switch that and
 * the other ways to do less.
 *
 * Its owner makes the frames elsewhere and hands over the newest one ([submit]). It gives the painting too, piece
 * by piece ([give]): each goes to the GPU at the next draw, or before it ([takeGiven]), and is let go of then.
 *
 * @param onPaintingLost the painting on the GPU died with the context and is to be given again. GL thread.
 * @param onFailure once: it draws no more. The device can't, or the context is broken. GL thread.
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

    /** The one that takes its place once it is whole: until then the old one goes on. */
    private var nextCanvas: PaintingOnGpu? = null
    private var target: Target? = null

    /** What the last frame showed: where the picture goes to follows from it. */
    private var lastView: PaintingView? = null
    private var width = 0
    private var height = 0
    private var failed = false
    private val boundFramebuffer = IntArray(1)

    /** The last frame drew the painting: until it is loaded, and without its shaders, a frame is black, or what is round it. */
    override var hasPicture = false
        private set

    /** Any thread. Request a render afterwards. */
    fun submit(frame: StarryNightFrame) = latest.set(frame)

    /**
     * Any thread. Request a render afterwards, or have [takeGiven] called, and give the next piece once this one is
     * taken: what comes earlier takes its place. The first piece starts the painting anew. The result is cancelled when
     * this renderer fails.
     */
    fun give(part: PaintingPart): Deferred<Unit> = Given(part).also(given::set).taken

    /** GL thread, with a context of its own (nothing is put back): what a frame would do first, for one that isn't due. */
    fun takeGiven() = attempt {
        given.getAndSet(null)?.let { next ->
            try {
                take(next)
            } finally {
                // Nothing once it is taken. If that failed, whoever loads the painting needn't read on.
                next.taken.cancel()
            }
        }
        programs()
    }

    override fun onSurfaceCreated() = Unit

    override fun onSurfaceChanged(width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    /**
     * True, a new frame, also while there is no painting to show: the GL thread takes a context for broken that brings
     * no new frame for a while, and the painting may take longer than that to load.
     */
    override fun onDrawFrame(): Boolean {
        hasPicture = false
        // Read first, as setting up binds others.
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, boundFramebuffer, 0)
        val output = boundFramebuffer[0]
        takeGiven()
        attempt {
            val frame = latest.get()
            if (frame != null && width > 0 && height > 0) hasPicture = draw(programs(), frame, output)
        }
        if (!hasPicture) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, output)
            val colour = latest.get()?.beyond ?: 0
            GLES30.glClearColor((colour shr 16 and 0xFF) / 255f, (colour shr 8 and 0xFF) / 255f, (colour and 0xFF) / 255f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        return !failed
    }

    private inline fun attempt(work: () -> Unit) {
        if (!failed) {
            try {
                return work()
            } catch (e: RuntimeException) {
                fail(e)
            } catch (e: OutOfMemoryError) {
                // The piece it was about is gone: drawn on, the picture would stay black for good.
                fail(e)
            }
        }
        given.getAndSet(null)?.taken?.cancel()
    }

    private fun fail(error: Throwable) {
        failed = true
        onFailure(error)
    }

    private fun programs() =
        programs ?: Programs(shaders, latest.get()?.settings?.speedups ?: PaintingSpeedups()).also { programs = it }

    private fun take(next: Given) {
        when (val part = next.part) {
            is PaintingPart.Start -> {
                nextCanvas?.release()
                nextCanvas = null // the new one may throw
                nextCanvas = PaintingOnGpu(part)
            }
            // Without the first one it is of a painting that went with its context: that one comes again.
            is PaintingPart.Pixels -> nextCanvas?.add(part)
            is PaintingPart.Cells -> nextCanvas?.add(part)
            is PaintingPart.Drift -> nextCanvas?.add(part)
        }
        if (nextCanvas?.isWhole == true) {
            canvas?.release()
            canvas = nextCanvas
            nextCanvas = null
            target?.painted = null
        }
        next.taken.complete(Unit)
    }

    private fun draw(programs: Programs, frame: StarryNightFrame, output: Int): Boolean {
        val canvas = canvas ?: return false
        val speedups = frame.settings.speedups
        val target = target?.takeIf { it.isFor(width, height, speedups) } ?: run {
            target?.release()
            target = null
            Target.of(width, height, speedups).also { target = it }
        }
        val view = frame.view ?: PaintingFit(width, height).view(frame.settings, frame.pageOffset, frame.pagesGoLeft)
        val part = target.painted?.takeIf { it.isOf(frame) && target.screen.isIn(it.part, view) }?.part
            ?: (if (speedups.slidesPainted) target.screen.ahead(view, lastView) else target.screen.exactly(view)).also { part ->
                target.painted = null // it may throw halfway
                paint(programs, canvas, target, part, frame)
                target.painted = Painted(part, speedups, frame.seconds)
            }
        lastView = view

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, output)
        GLES30.glViewport(0, 0, width, height)
        Gl.discardColor(defaultFramebuffer = output == 0)
        light(programs.light, canvas, target, part, view, frame)
        Gl.drawFullscreen()
        return true
    }

    private fun paint(programs: Programs, canvas: PaintingOnGpu, target: Target, part: PaintedPart, frame: StarryNightFrame) {
        GLES30.glDisable(GLES30.GL_BLEND)
        val speedups = frame.settings.speedups
        val hasWays = speedups.usesFlowTable && makeWays(programs, canvas, frame)
        target.bind(part)
        val program = programs.scan(speedups.skipsUnseen, hasWays)
        program.start(canvas.info, part.view, frame)
        program.texture("uSky", 0, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.SKY])
        program.texture("uLayers", 1, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.LAYERS])
        program.texture("uMasks", 2, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.MASKS])
        program.texture("uKinds", 3, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.KINDS])
        program.texture("uField", 4, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.FIELD])
        program.texture("uCells", 5, GLES30.GL_TEXTURE_2D, canvas.cells)
        program.texture("uDrift", 6, GLES30.GL_TEXTURE_2D, canvas[PaintingOnGpu.Drift.WAY])
        program.texture("uFrom", 7, GLES30.GL_TEXTURE_2D, canvas[PaintingOnGpu.Drift.FROM])
        program.texture("uSide", 8, GLES30.GL_TEXTURE_2D, canvas[PaintingOnGpu.Drift.SIDE])
        if (hasWays) program.texture("uWays", 9, GLES30.GL_TEXTURE_3D, canvas.ways)
        Gl.drawFullscreen()
    }

    /** Once: false where the GPU can't have the table. */
    private fun makeWays(programs: Programs, canvas: PaintingOnGpu, frame: StarryNightFrame) = canvas.makeWays(WAYS) { layer ->
        val program = programs.ways
        program.startWhole(canvas.info, frame)
        program.texture("uDrift", 0, GLES30.GL_TEXTURE_2D, canvas[PaintingOnGpu.Drift.WAY])
        program.set("uWay", layer * 2f / (WAYS - 1) - 1)
        Gl.drawFullscreen()
    }

    /** [view] on the screen, from the [part] of the painting that is painted. */
    private fun light(
        program: GlProgram, canvas: PaintingOnGpu, target: Target, part: PaintedPart, view: PaintingView, frame: StarryNightFrame,
    ) {
        program.start(canvas.info, view, frame)
        program.texture("uPicture", 0, GLES30.GL_TEXTURE_2D, target.colour)
        program.texture("uHeight", 1, GLES30.GL_TEXTURE_2D, target.relief)
        program.texture("uMasks", 2, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.MASKS])
        program.texture("uGlow", 3, GLES30.GL_TEXTURE_2D, canvas[PaintingTexture.GLOW])
        program.texture("uCells", 4, GLES30.GL_TEXTURE_2D, canvas.cells)
        program.set("uPixel", 1f / target.width, 1f / target.height)
        // The picture's rows go up, the screen's down.
        val partWidth = part.width.toFloat() / target.width
        val partHeight = part.height.toFloat() / target.height
        val (corner, right, below) = view.corners().map { (x, y) -> part.view.placeOf(x, y) }
        program.set("uPaintedAt", corner.first * partWidth, (1 - corner.second) * partHeight)
        program.set(
            "uPaintedBy",
            (right.first - corner.first) * partWidth, (corner.second - right.second) * partHeight,
            (below.first - corner.first) * partWidth, (corner.second - below.second) * partHeight,
        )
        program.set("uPainted", partWidth, partHeight)
        program.set("uLight", frame.lightX, frame.lightY)
        // The slope is taken over the same way on the painting, whatever the screen's resolution.
        program.set("uSharp", maxOf(1f, target.screen.height / view.height / SHARPEST_ROWS))
        program.set("uMoon", canvas.info.moon.x, canvas.info.moon.y, canvas.info.moon.radius)
        program.set("uLevel", frame.level)
        val tint = frame.settings.tint
        program.set("uTint", tint?.redFactor ?: 1f, tint?.greenFactor ?: 1f, tint?.blueFactor ?: 1f)
        program.set("uBeyond", (frame.beyond shr 16 and 0xFF) / 255f, (frame.beyond shr 8 and 0xFF) / 255f, (frame.beyond and 0xFF) / 255f)
    }

    private fun GlProgram.start(info: PaintingInfo, view: PaintingView, frame: StarryNightFrame) {
        use()
        set("uAspect", info.aspect)
        val (cornerX, cornerY) = view.corner
        val (acrossX, acrossY) = view.across
        val (downX, downY) = view.down
        set("uCorner", cornerX, cornerY)
        set("uScreen", acrossX, acrossY, downX, downY)
        set("uTime", frame.seconds)
        set("uCypress", info.cypress.x, info.cypress.halfWidth, info.cypress.top, info.cypress.base)
    }

    /** All of the painting, its first row at the texture's start, as in all the others. */
    private fun GlProgram.startWhole(info: PaintingInfo, frame: StarryNightFrame) {
        start(info, PaintingView(info.aspect / 2, 0.5f, info.aspect, 1f), frame)
        set("uCorner", 0f, 1f)
        set("uScreen", info.aspect, 0f, 0f, -1f)
    }

    override fun onContextLost() {
        // Its objects are gone with it.
        val hadPainting = canvas != null || nextCanvas != null
        hasPicture = false
        programs = null
        canvas = null
        nextCanvas = null
        target = null
        if (hadPainting) onPaintingLost()
    }

    override fun dispose() {
        hasPicture = false
        programs?.release()
        programs = null
        canvas?.release()
        canvas = null
        nextCanvas?.release()
        nextCanvas = null
        target?.release()
        target = null
    }

    private class Given(val part: PaintingPart) {
        val taken = CompletableDeferred<Unit>()
    }

    /** What [speedups] need is compiled at once: that is while the painting is still being read. */
    private class Programs(private val shaders: ShaderLibrary, speedups: PaintingSpeedups) {
        private val full = shaders.source("full.vert")
        private val made = mutableListOf<GlProgram>()

        // By what is switched on: a screen only ever needs one of them, and its table's own.
        private val scans = mutableMapOf<Map<String, Int>, GlProgram>()
        val ways by lazy(LazyThreadSafetyMode.NONE) { made(full, shaders.source("ways.frag"), "ways") }
        val light = made(full, shaders.source("light.frag"), "light")

        init {
            scan(speedups.skipsUnseen, speedups.usesFlowTable)
            if (speedups.usesFlowTable) ways
        }

        fun scan(skipsUnseen: Boolean, usesWays: Boolean): GlProgram {
            val defines = buildMap {
                if (skipsUnseen) put("SKIP_UNSEEN", 1)
                if (usesWays) put("FLOW_TABLE", WAYS)
            }
            return scans.getOrPut(defines) { made(full, shaders.source("scan.frag", defines), "scan") }
        }

        private fun made(vertex: String, fragment: String, name: String) = GlProgram(vertex, fragment, name).also(made::add)

        fun release() = made.forEach(GlProgram::release)
    }

    /** What is in the target: [part] of the painting, at the moment [seconds]. */
    private class Painted(val part: PaintedPart, private val speedups: PaintingSpeedups, private val seconds: Float) {

        /** [frame] may be another place of the same picture. */
        fun isOf(frame: StarryNightFrame) =
            speedups.slidesPainted && frame.settings.speedups == speedups && frame.seconds == seconds
    }

    /** Where it is painted: the paint's colour, and how high it stands. */
    private class Target private constructor(
        private val screenWidth: Int, private val screenHeight: Int, private val speedups: PaintingSpeedups,
    ) {
        /** The screen's pixels in it, and room for more of the painting than the screen shows. */
        val screen: PaintedScreen
        val width: Int
        val height: Int

        init {
            // No more pixels than MOST_PIXELS: the painting itself has no more detail for them.
            val scale = minOf(1.0, sqrt(MOST_PIXELS / (screenWidth.toDouble() * screenHeight))) *
                if (speedups.paintsSmaller) PaintingSpeedups.SMALLER_SCALE else 1.0
            val shownWidth = maxOf(1, (screenWidth * scale).toInt())
            val shownHeight = maxOf(1, (screenHeight * scale).toInt())
            val spare = if (speedups.slidesPainted) (minOf(shownWidth, shownHeight) * SPARE).toInt() else 0
            screen = PaintedScreen(shownWidth, shownHeight, spare)
            width = shownWidth + spare
            height = shownHeight + spare
        }

        val colour = texture(GLES30.GL_RGBA8, 1, width, height)
        val relief = texture(GLES30.GL_R8, 1, width, height)
        private val framebuffer = Gl.genFramebuffer()

        /** Null until something is painted, and while it is. */
        var painted: Painted? = null

        init {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
            attach(GLES30.GL_COLOR_ATTACHMENT0, colour)
            attach(GLES30.GL_COLOR_ATTACHMENT1, relief)
            GLES30.glDrawBuffers(BOTH.size, BOTH, 0)
            val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            check(status == GLES30.GL_FRAMEBUFFER_COMPLETE) { "No target for the painting: $status" }
        }

        private fun attach(point: Int, texture: Int) =
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, point, GLES30.GL_TEXTURE_2D, texture, 0)

        fun isFor(width: Int, height: Int, speedups: PaintingSpeedups) = screenWidth == width && screenHeight == height &&
            speedups.paintsSmaller == this.speedups.paintsSmaller && speedups.slidesPainted == this.speedups.slidesPainted

        /** For a [part] that is painted on every one of its pixels: what is there is let go of, not read back first. */
        fun bind(part: PaintedPart) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
            GLES30.glViewport(0, 0, part.width, part.height)
            GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, BOTH.size, BOTH, 0)
        }

        fun release() {
            GLES30.glDeleteFramebuffers(1, intArrayOf(framebuffer), 0)
            Gl.deleteTexture(colour)
            Gl.deleteTexture(relief)
        }

        companion object {
            private val BOTH = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_COLOR_ATTACHMENT1)

            fun of(width: Int, height: Int, speedups: PaintingSpeedups) = Target(width, height, speedups)
        }
    }

    internal companion object {
        /** 1080 x 2400. */
        private const val MOST_PIXELS = 2_592_000.0
        private const val SHARPEST_ROWS = 1800f

        /** How much more of the painting than the screen shows there is room for, of its shorter side. */
        private const val SPARE = 0.12

        /**
         * Layers of the flow's table, 14 MB of them: with 13 a stroke's place is off by more than the eye forgives now
         * and then, with 25 it is hardly nearer.
         */
        private const val WAYS = 17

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
