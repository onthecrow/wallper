package com.onthecrow.wallper.starrynight.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.InputStream
import javax.inject.Inject

/** Reads the painting that comes with the app (`assets/starry-night`). Nothing keeps it in memory: each time it is read anew. */
internal class PaintingLoader(private val open: (String) -> InputStream) {

    @Inject
    constructor(@ApplicationContext context: Context) : this({ name -> context.assets.open("$DIRECTORY/$name") })

    /** How to read each piece, in the order the renderer takes them. */
    val parts: List<() -> PaintingPart> = listOf<() -> PaintingPart>(::lines) +
        PaintingTexture.entries.map { texture -> { pixels(texture) } }

    private val info by lazy {
        Json.decodeFromString<PaintingInfo>(open("painting.json").use { it.readBytes() }.decodeToString())
    }

    /** [give] gets the pieces one after another and returns once each is taken: only then the next one is read. */
    suspend fun load(give: suspend (PaintingPart) -> Unit) {
        for (read in parts) give(withContext(Dispatchers.IO) { read() })
    }

    private fun lines(): PaintingPart {
        val shapes = shapes(info.strokes)
        val lines = lines(info.strokes)
        return PaintingPart.Lines(info, Strokes(info.strokes, shapes, lines), lines)
    }

    private fun pixels(texture: PaintingTexture): PaintingPart {
        val bytes = when (texture) {
            PaintingTexture.SKY -> bytes("sky.etc2", info.pictureBytes)
            PaintingTexture.GROUND -> bytes("ground.etc2", info.pictureBytes)
            PaintingTexture.MASKS -> bytes("masks.rg8", info.maskWidth * info.maskHeight * 2)
            PaintingTexture.GLOW -> bytes("glow.rg8", info.glowWidth * info.glowHeight * 2)
            PaintingTexture.BRISTLES -> bytes("bristles.r8", info.bristlesWidth * info.bristlesHeight)
        }
        return PaintingPart.Pixels(texture, bytes)
    }

    /** Straight into the array it stays in: reading it into one that grows takes twice as much for a moment. */
    private fun bytes(name: String, size: Int) = ByteArray(size).also { bytes ->
        DataInputStream(open(name)).use { it.readFully(bytes) }
    }

    /** Hands [use] the file's [columns] columns one after another, a byte of every stroke each. */
    private inline fun forEachColumn(name: String, columns: Int, count: Int, use: (column: Int, bytes: ByteArray) -> Unit) {
        val bytes = ByteArray(count)
        DataInputStream(open(name)).use { input ->
            for (column in 0 until columns) {
                input.readFully(bytes)
                use(column, bytes)
            }
        }
    }

    /** Kept a column after another, the first byte of every stroke, then the second one: that packs smaller. */
    private fun shapes(count: Int): ByteArray {
        val shapes = ByteArray(count * Strokes.BYTES)
        forEachColumn("strokes.bin", Strokes.BYTES, count) { column, bytes ->
            for (stroke in 0 until count) shapes[stroke * Strokes.BYTES + column] = bytes[stroke]
        }
        return shapes
    }

    /**
     * Kept as how far each point is from where the two before it point to, for the same reason: all the low bytes,
     * then all the high ones, the sign in the lowest bit.
     */
    private fun lines(count: Int): ShortArray {
        val row = Strokes.POINTS * 2
        val lines = ShortArray((count + Strokes.IN_ROW - 1) / Strokes.IN_ROW * Strokes.IN_ROW * row)
        forEachColumn("lines.bin", row * 2, count) { column, bytes ->
            val shift = if (column < row) 0 else 8
            var at = column % row
            for (stroke in 0 until count) {
                lines[at] = (lines[at].toInt() or ((bytes[stroke].toInt() and 0xFF) shl shift)).toShort()
                at += row
            }
        }
        for (first in 0 until count * row step row) {
            for (column in 0 until row) {
                val at = first + column
                val stored = lines[at].toInt() and 0xFFFF
                val step = (stored ushr 1) xor -(stored and 1)
                val expected = when {
                    column < 2 -> 0
                    column < 4 -> lines[at - 2].toInt()
                    else -> 2 * lines[at - 2] - lines[at - 4]
                }
                lines[at] = (expected + step).toShort()
            }
        }
        return lines
    }

    companion object {
        /** In the assets: the painting's data and its shaders. */
        const val DIRECTORY = "starry-night"
    }
}
