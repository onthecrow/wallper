package com.onthecrow.wallper.core.gl

import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.GLES30
import android.os.Process
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors

/**
 * Draws stills off screen with OpenGL ES 3.0 into PNG files: a built-in wallpaper's picture for the list.
 *
 * EGL contexts are bound to a thread: one thread, [threadName], for every still. A picture for the list is made
 * while the list is on the screen, maybe scrolled: the thread has the background priority and its context, where
 * the driver can, a low one on the GPU, so that the UI's frames go first.
 */
class OffscreenGl(threadName: String) {
    private val glDispatcher = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            task.run()
        }, threadName)
    }.asCoroutineDispatcher()

    /**
     * [draw] draws [width] x [height] into the framebuffer it is given, which is bound, in a context of its own,
     * and frees what it made there. The picture is written to [file] if it returns true, scaled down to
     * [savedWidth]. Throws when this device has no OpenGL ES 3.0, when the file can't be written, and whatever [draw]
     * throws.
     *
     * @return what [draw] did.
     */
    suspend fun drawTo(
        file: File,
        width: Int,
        height: Int,
        savedWidth: Int = width,
        draw: (framebuffer: Int) -> Boolean,
    ): Boolean =
        withContext(glDispatcher) {
            inContext {
                val texture = Gl.genTexture()
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
                GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA8, width, height)
                val framebuffer = Gl.genFramebuffer()
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
                GLES30.glFramebufferTexture2D(
                    GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture, 0,
                )
                check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) {
                    "No RGBA8 target"
                }
                val drawn = draw(framebuffer)
                if (drawn) {
                    val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
                    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
                    GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
                    save(pixels, width, height, file, scale = savedWidth.toFloat() / width)
                }
                drawn // the target goes with the context
            }
        }

    private fun inContext(block: () -> Boolean): Boolean {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
        val config = chooseConfig(display)
        val clientVersion = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3)
        val extensions = EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS).orEmpty().split(' ')
        val lowPriority = if ("EGL_IMG_context_priority" in extensions) {
            intArrayOf(EGL_CONTEXT_PRIORITY_LEVEL_IMG, EGL_CONTEXT_PRIORITY_LOW_IMG)
        } else {
            intArrayOf()
        }
        val eglContext = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT, clientVersion + lowPriority + EGL14.EGL_NONE, 0,
        ).takeIf { it != EGL14.EGL_NO_CONTEXT }
            // A driver that names the extension and still refuses the priority.
            ?: EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, clientVersion + EGL14.EGL_NONE, 0)
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "No ES 3.0 context" }
        val size = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val surface = EGL14.eglCreatePbufferSurface(display, config, size, 0)
        try {
            check(EGL14.eglMakeCurrent(display, surface, surface, eglContext)) { "eglMakeCurrent" }
            return block()
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglReleaseThread()
        }
    }

    private fun save(pixels: ByteBuffer, width: Int, height: Int, file: File, scale: Float) {
        val raw = createBitmap(width, height)
        pixels.position(0)
        raw.copyPixelsFromBuffer(pixels)
        // GL rows start at the bottom.
        val flipped = Bitmap.createBitmap(raw, 0, 0, width, height, Matrix().apply { preScale(scale, -scale) }, scale != 1f)
        raw.recycle()
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        // Neither says why, and a full disk may be it.
        val isWritten = temp.outputStream().use { flipped.compress(Bitmap.CompressFormat.PNG, 100, it) }
        flipped.recycle()
        if (!isWritten || !temp.renameTo(file)) {
            temp.delete()
            throw IOException("Can't write ${file.name}")
        }
    }

    private fun chooseConfig(display: EGLDisplay): EGLConfig {
        val attributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) { "No ES 3.0 config" }
        return configs[0]!!
    }

    private companion object {
        // EGL_IMG_context_priority: not in EGL14.
        const val EGL_CONTEXT_PRIORITY_LEVEL_IMG = 0x3100
        const val EGL_CONTEXT_PRIORITY_LOW_IMG = 0x3103
    }
}
