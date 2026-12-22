package com.onthecrow.wallper.starrynight.renderer

import android.opengl.GLES30
import com.onthecrow.wallper.core.gl.Gl
import com.onthecrow.wallper.starrynight.data.PaintingPart
import com.onthecrow.wallper.starrynight.data.PaintingTexture
import com.onthecrow.wallper.starrynight.data.Strokes
import com.onthecrow.wallper.starrynight.scene.PaintingView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer

/**
 * The painting in textures (about 35 MB) and a buffer with those of its strokes that are on the screen. It comes
 * piece by piece: [first], then [add] until it [isWhole]. GL thread only; throws where the device can't hold it.
 *
 * GL gets the pieces' arrays as they are, each from its start, without a direct buffer to copy it into: that is on
 * the same heap, which a small one hasn't the room for. Never from an array's middle: Android 9's own GLES bindings
 * give such an array back by the wrong address, which crashed the process in native code.
 */
internal class PaintingOnGpu(first: PaintingPart.Lines) {
    val info = first.info
    private val strokes = first.strokes

    val lines: Int

    /** By [PaintingTexture], 0 until it is here. */
    private val textures = IntArray(PaintingTexture.entries.size)
    val isWhole: Boolean get() = textures.none { it == 0 }

    private val buffer = IntArray(1)

    /** How to read [buffer] for the sky's strokes, which come first in it, and for the ground's. */
    private val layouts = IntArray(2)
    private val drawn = IntArray(2)

    /** The part of the painting [buffer] has every stroke of. */
    private var kept: PaintingView? = null
    private val instances: ByteBuffer =
        ByteBuffer.allocateDirect(strokes.count * Strokes.INSTANCE_BYTES).order(ByteOrder.nativeOrder())

    init {
        val largest = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, largest, 0)
        check(largest[0] >= maxOf(info.pictureWidth, info.pictureHeight)) { "Textures only up to ${largest[0]}" }
        lines = upload { lines(first.values) }
        GLES30.glGenBuffers(1, buffer, 0)
        GLES30.glGenVertexArrays(2, layouts, 0)
    }

    operator fun get(texture: PaintingTexture): Int = textures[texture.ordinal]

    fun add(part: PaintingPart.Pixels) {
        val bytes = part.bytes
        Gl.deleteTexture(textures[part.texture.ordinal])
        textures[part.texture.ordinal] = upload {
            when (part.texture) {
                PaintingTexture.SKY, PaintingTexture.GROUND -> picture(bytes)
                PaintingTexture.MASKS ->
                    pixels(GLES30.GL_RG8, GLES30.GL_RG, info.maskWidth, info.maskHeight, bytes, hasLevels = true)
                PaintingTexture.GLOW ->
                    pixels(GLES30.GL_RG8, GLES30.GL_RG, info.glowWidth, info.glowHeight, bytes, hasLevels = false)
                PaintingTexture.BRISTLES ->
                    pixels(GLES30.GL_R8, GLES30.GL_RED, info.bristlesWidth, info.bristlesHeight, bytes, hasLevels = true)
                        .also { repeats() }
            }
        }
    }

    private inline fun upload(texture: () -> Int): Int {
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val made = texture()
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        val error = GLES30.glGetError()
        check(error == GLES30.GL_NO_ERROR) { "The painting doesn't fit: GL error $error" }
        return made
    }

    /** ETC2, every level after the larger one: an eighth of the memory plain pixels take, and quicker to read. */
    private fun picture(blocks: ByteArray): Int {
        val texture = StarryNightRenderer.texture(
            GLES30.GL_COMPRESSED_RGB8_ETC2, info.pictureLevels, info.pictureWidth, info.pictureHeight,
        )
        var start = 0
        for (level in 0 until info.pictureLevels) {
            val size = info.levelBytes(level)
            GLES30.glCompressedTexSubImage2D(
                GLES30.GL_TEXTURE_2D, level, 0, 0,
                maxOf(1, info.pictureWidth shr level), maxOf(1, info.pictureHeight shr level),
                GLES30.GL_COMPRESSED_RGB8_ETC2, size,
                // Only the largest level is at the array's start; the others are small.
                ByteBuffer.wrap(if (level == 0) blocks else blocks.copyOfRange(start, start + size)),
            )
            start += size
        }
        return texture
    }

    private fun pixels(format: Int, layout: Int, width: Int, height: Int, bytes: ByteArray, hasLevels: Boolean): Int {
        val texture = StarryNightRenderer.texture(format, if (hasLevels) Gl.mipLevels(maxOf(width, height)) else 1, width, height)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D, 0, 0, 0, width, height, layout, GLES30.GL_UNSIGNED_BYTE, ByteBuffer.wrap(bytes),
        )
        if (hasLevels) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        return texture
    }

    private fun repeats() {
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
    }

    /** [Strokes.IN_ROW] strokes a row, read point by point in `stroke.vert`. */
    private fun lines(values: ShortArray): Int {
        val texture = Gl.genTexture()
        val width = Strokes.IN_ROW * Strokes.POINTS
        val height = values.size / 2 / width
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RG16UI, width, height)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D, 0, 0, 0, width, height, GLES30.GL_RG_INTEGER, GLES30.GL_UNSIGNED_SHORT, ShortBuffer.wrap(values),
        )
        return texture
    }

    /** Has the strokes of [view] ready, and those a little round it: the pages may move it by a step at a time. */
    fun keepWhatIsIn(view: PaintingView) {
        if (kept?.contains(view) == true) return
        val part = view.grown(MARGIN)
        kept = part
        instances.clear()
        drawn[SKY] = strokes.collect(0, info.skyStrokes, part, instances)
        drawn[GROUND] = strokes.collect(info.skyStrokes, info.strokes, part, instances)
        instances.flip()
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, instances.remaining(), instances, GLES30.GL_DYNAMIC_DRAW)
        layOut(SKY, start = 0)
        layOut(GROUND, start = drawn[SKY] * Strokes.INSTANCE_BYTES)
        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun layOut(part: Int, start: Int) {
        GLES30.glBindVertexArray(layouts[part])
        for (attribute in 0..NUMBER) {
            GLES30.glEnableVertexAttribArray(attribute)
            GLES30.glVertexAttribDivisor(attribute, 1)
            val at = start + attribute * 4
            if (attribute == NUMBER) {
                GLES30.glVertexAttribIPointer(attribute, 1, GLES30.GL_UNSIGNED_INT, Strokes.INSTANCE_BYTES, at)
            } else {
                GLES30.glVertexAttribPointer(attribute, 4, GLES30.GL_UNSIGNED_BYTE, true, Strokes.INSTANCE_BYTES, at)
            }
        }
    }

    /** The vertex array is unbound again: other renderers of the same context know nothing of them. */
    fun drawStrokes(isGround: Boolean) {
        val part = if (isGround) GROUND else SKY
        GLES30.glBindVertexArray(layouts[part])
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, VERTICES, drawn[part])
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        textures.forEach(Gl::deleteTexture)
        Gl.deleteTexture(lines)
        GLES30.glDeleteVertexArrays(2, layouts, 0)
        GLES30.glDeleteBuffers(1, buffer, 0)
    }

    private companion object {
        const val SKY = 0
        const val GROUND = 1

        /** The attribute after the three of a stroke's shape. */
        const val NUMBER = 3

        /** Of a ribbon, as `stroke.vert` counts them. */
        const val VERTICES = 16

        const val MARGIN = 0.06f
    }
}
