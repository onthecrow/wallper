package com.onthecrow.wallper.core.gl

import android.opengl.GLES30

/** What the OpenGL ES 3.0 renderers of the built-in wallpapers share. GL thread only. */
object Gl {
    fun genTexture(): Int = IntArray(1).also { GLES30.glGenTextures(1, it, 0) }[0]

    fun genFramebuffer(): Int = IntArray(1).also { GLES30.glGenFramebuffers(1, it, 0) }[0]

    fun deleteTexture(texture: Int) {
        if (texture != 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
    }

    fun clampLinear(target: Int) {
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    /**
     * The bound framebuffer's colour is about to be overwritten whole. Without this a tile-based GPU loads
     * the old contents into tile memory first (a fullscreen triangle doesn't tell the driver otherwise).
     */
    fun discardColor(defaultFramebuffer: Boolean) =
        GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, if (defaultFramebuffer) WINDOW_COLOR else ATTACHED_COLOR, 0)

    private val WINDOW_COLOR = intArrayOf(GLES30.GL_COLOR)
    private val ATTACHED_COLOR = intArrayOf(GLES30.GL_COLOR_ATTACHMENT0)

    /** Draws the fullscreen triangle of `fullscreen.vert`. */
    fun drawFullscreen() = GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)

    fun mipLevels(size: Int): Int = 32 - Integer.numberOfLeadingZeros(size.coerceAtLeast(1))
}
