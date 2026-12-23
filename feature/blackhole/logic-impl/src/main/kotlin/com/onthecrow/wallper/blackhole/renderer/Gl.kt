package com.onthecrow.wallper.blackhole.renderer

import android.opengl.GLES30
import com.onthecrow.wallper.blackhole.physics.Vec3
import com.onthecrow.wallper.core.gl.Gl
import com.onthecrow.wallper.core.gl.GlProgram

internal fun GlProgram.set(uniform: String, v: Vec3) = set(uniform, v.x.toFloat(), v.y.toFloat(), v.z.toFloat())

/** What this context can render into (§6.2). */
internal class GlCaps(extensions: String) {
    val colorBufferFloat = "GL_EXT_color_buffer_float" in extensions
    val colorBufferHalfFloat = "GL_EXT_color_buffer_half_float" in extensions
    val timerQuery = "GL_EXT_disjoint_timer_query" in extensions

    /** HDR targets in order of preference; RGBA8 means no HDR (tonemapping in the lens pass). */
    val targetFormats: List<TargetFormat> = buildList {
        if (colorBufferFloat) add(TargetFormat.R11F_G11F_B10F)
        if (colorBufferFloat || colorBufferHalfFloat) add(TargetFormat.RGBA16F)
        add(TargetFormat.RGBA8)
    }

    val hazeFormat: Int = if (colorBufferFloat) GLES30.GL_R11F_G11F_B10F else GLES30.GL_SRGB8_ALPHA8

    companion object {
        fun current() = GlCaps(GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty())
    }
}

internal enum class TargetFormat(val internalFormat: Int, val isHdr: Boolean) {
    R11F_G11F_B10F(GLES30.GL_R11F_G11F_B10F, true),
    RGBA16F(GLES30.GL_RGBA16F, true),
    RGBA8(GLES30.GL_RGBA8, false),
}

/** A colour texture with its framebuffer. GL thread only. */
internal class RenderTarget private constructor(val width: Int, val height: Int, val texture: Int, val framebuffer: Int) {

    fun bind() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
        GLES30.glViewport(0, 0, width, height)
    }

    /** [bind] for a pass that overwrites every pixel: the old contents are discarded, not loaded. */
    fun bindToOverwrite() {
        bind()
        Gl.discardColor(defaultFramebuffer = false)
    }

    fun release() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(framebuffer), 0)
        GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
    }

    companion object {
        /** Null if [format] isn't renderable here. */
        fun create(width: Int, height: Int, format: TargetFormat): RenderTarget? {
            val texture = Gl.genTexture()
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, format.internalFormat, width, height)
            Gl.clampLinear(GLES30.GL_TEXTURE_2D)
            val framebuffer = Gl.genFramebuffer()
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture, 0)
            val complete = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            if (!complete) {
                GLES30.glDeleteFramebuffers(1, intArrayOf(framebuffer), 0)
                GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
                return null
            }
            return RenderTarget(width, height, texture, framebuffer)
        }
    }
}

/** GPU frame time from `EXT_disjoint_timer_query`; results arrive a few frames late. GL thread only. */
internal class GpuTimer {
    private val queries = IntArray(RING)
    private val pending = BooleanArray(RING)
    private var index = 0
    private val scratch = IntArray(1) // polled every frame: no new arrays

    init {
        GLES30.glGenQueries(RING, queries, 0)
    }

    fun begin() {
        if (pending[index]) return
        GLES30.glBeginQuery(GL_TIME_ELAPSED_EXT, queries[index])
    }

    fun end() {
        if (pending[index]) return
        GLES30.glEndQuery(GL_TIME_ELAPSED_EXT)
        pending[index] = true
        index = (index + 1) % RING
    }

    /** The oldest finished measurement in ms, or null; measurements across a disjoint event are dropped. */
    fun poll(): Double? {
        val oldest = index // the next slot to reuse is the oldest pending one
        if (!pending[oldest]) return null
        GLES30.glGetQueryObjectuiv(queries[oldest], GLES30.GL_QUERY_RESULT_AVAILABLE, scratch, 0)
        if (scratch[0] == 0) return null
        GLES30.glGetQueryObjectuiv(queries[oldest], GLES30.GL_QUERY_RESULT, scratch, 0)
        val nanos = scratch[0].toLong() and 0xFFFFFFFFL
        pending[oldest] = false
        GLES30.glGetIntegerv(GL_GPU_DISJOINT_EXT, scratch, 0)
        if (scratch[0] != 0) return null
        return nanos / 1e6
    }

    fun release() = GLES30.glDeleteQueries(RING, queries, 0)

    private companion object {
        const val RING = 4
        const val GL_TIME_ELAPSED_EXT = 0x88BF
        const val GL_GPU_DISJOINT_EXT = 0x8FBB
    }
}
