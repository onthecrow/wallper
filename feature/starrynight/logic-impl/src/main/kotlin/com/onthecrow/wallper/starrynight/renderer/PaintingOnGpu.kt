package com.onthecrow.wallper.starrynight.renderer

import android.opengl.GLES30
import com.onthecrow.wallper.core.gl.Gl
import com.onthecrow.wallper.starrynight.data.PaintingPart
import com.onthecrow.wallper.starrynight.data.PaintingTexture
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.FloatBuffer

/**
 * The painting in textures, about 45 MB, and 14 more with [ways]. It comes piece by piece: [first], then [add] until
 * it [isWhole]. GL thread only; throws where the device can't hold it.
 *
 * GL gets the pieces' arrays as they are, each from its start, without a direct buffer to copy it into: that is on
 * the same heap, which a small one hasn't the room for. Never from an array's middle: Android 9's own GLES bindings
 * give such an array back by the wrong address, which crashed the process in native code.
 */
internal class PaintingOnGpu(first: PaintingPart.Start) {
    val info = first.info

    /** By [PaintingTexture], 0 until it is here. */
    private val textures = IntArray(PaintingTexture.entries.size)

    /** By [Drift]. */
    private val drifts = IntArray(Drift.entries.size)
    val isWhole: Boolean
        get() = textures.none { it == 0 } && drifts.none { it == 0 } && cellRows == info.maskHeight

    /** What tells the painting's own strokes apart, and where the cypress and the village are, its rows here so far. */
    var cells = 0
        private set
    private var cellRows = 0

    /** How far off the sky's flow takes the paint of every place, by how far it goes (`ways.frag`), 0 until [makeWays]. */
    var ways = 0
        private set
    private var canMakeWays = true

    init {
        val largest = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, largest, 0)
        check(largest[0] >= maxOf(info.pictureWidth, info.pictureHeight)) { "Textures only up to ${largest[0]}" }
    }

    operator fun get(texture: PaintingTexture): Int = textures[texture.ordinal]

    operator fun get(drift: Drift): Int = drifts[drift.ordinal]

    fun add(part: PaintingPart.Pixels) {
        val bytes = part.bytes
        Gl.deleteTexture(textures[part.texture.ordinal])
        textures[part.texture.ordinal] = upload {
            when (part.texture) {
                PaintingTexture.SKY, PaintingTexture.LAYERS -> picture(bytes)
                PaintingTexture.MASKS ->
                    pixels(GLES30.GL_RG8, GLES30.GL_RG, info.maskWidth, info.maskHeight, bytes, hasLevels = true)
                PaintingTexture.GLOW ->
                    pixels(GLES30.GL_RG8, GLES30.GL_RG, info.glowWidth, info.glowHeight, bytes, hasLevels = false)
                PaintingTexture.FIELD ->
                    pixels(GLES30.GL_RGBA8, GLES30.GL_RGBA, info.fieldWidth, info.fieldHeight, bytes, hasLevels = false)
                PaintingTexture.KINDS ->
                    pixels(GLES30.GL_RG8, GLES30.GL_RG, info.fieldWidth, info.fieldHeight, bytes, hasLevels = false)
            }
        }
    }

    /** The rows come from the first to the last. */
    fun add(part: PaintingPart.Cells) {
        cells = upload {
            val texture = if (cells != 0) {
                cells.also { GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, it) }
            } else {
                StarryNightRenderer.texture(GLES30.GL_RGBA8, 1, info.maskWidth, info.maskHeight)
            }
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_2D, 0, 0, part.row, info.maskWidth, part.rows,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, ByteBuffer.wrap(part.bytes),
            )
            texture
        }
        cellRows = part.row + part.rows
    }

    fun add(part: PaintingPart.Drift) {
        drifts.forEach(Gl::deleteTexture)
        drifts[Drift.WAY.ordinal] = upload { drift(GLES30.GL_RGBA16F, GLES30.GL_RGBA, part.way) }
        drifts[Drift.FROM.ordinal] = upload { drift(GLES30.GL_RGBA16F, GLES30.GL_RGBA, part.from) }
        drifts[Drift.SIDE.ordinal] = upload { drift(GLES30.GL_R16F, GLES30.GL_RED, part.side) }
    }

    /** Half floats, which the GPU smooths between the places; it makes them of whole ones itself. */
    private fun drift(format: Int, layout: Int, values: FloatArray): Int {
        val texture = StarryNightRenderer.texture(format, 1, info.driftWidth, info.driftHeight)
        GLES30.glTexSubImage2D(
            GLES30.GL_TEXTURE_2D, 0, 0, 0, info.driftWidth, info.driftHeight, layout, GLES30.GL_FLOAT, FloatBuffer.wrap(values),
        )
        return texture
    }

    /**
     * Has [draw] draw each of the [layers] of [ways], once; false where this GPU can't draw into half floats or hasn't
     * the room (14 MB): it goes without. Leaves another framebuffer and viewport than it found.
     */
    fun makeWays(layers: Int, draw: (layer: Int) -> Unit): Boolean {
        if (ways != 0 || !canMakeWays) return ways != 0
        val texture = Gl.genTexture()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, texture)
        GLES30.glTexStorage3D(GLES30.GL_TEXTURE_3D, 1, GLES30.GL_RG16F, info.driftWidth, info.driftHeight, layers)
        Gl.clampLinear(GLES30.GL_TEXTURE_3D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
        val framebuffer = Gl.genFramebuffer()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, framebuffer)
        GLES30.glViewport(0, 0, info.driftWidth, info.driftHeight)
        GLES30.glFramebufferTextureLayer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, texture, 0, 0)
        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        val error = GLES30.glGetError()
        canMakeWays = status == GLES30.GL_FRAMEBUFFER_COMPLETE && error == GLES30.GL_NO_ERROR
        if (canMakeWays) {
            for (layer in 0 until layers) {
                GLES30.glFramebufferTextureLayer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, texture, 0, layer)
                draw(layer)
            }
            ways = texture
        } else {
            Timber.w("No table of the sky's flow: status $status, GL error $error")
            Gl.deleteTexture(texture)
        }
        GLES30.glDeleteFramebuffers(1, intArrayOf(framebuffer), 0)
        return canMakeWays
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
        // The cypress's paint comes from past the painting's lower edge too.
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_MIRRORED_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_MIRRORED_REPEAT)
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

    fun release() {
        textures.forEach(Gl::deleteTexture)
        drifts.forEach(Gl::deleteTexture)
        Gl.deleteTexture(cells)
        Gl.deleteTexture(ways)
    }

    /** The sky's even flow, as `scan.frag` reads it. */
    enum class Drift { WAY, FROM, SIDE }
}
