package com.onthecrow.wallper.starrynight.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.DataInputStream
import java.io.InputStream
import javax.inject.Inject

/**
 * Reads the painting that comes with the app (`assets/starry-night`). Nothing keeps it in memory: each time it is read
 * anew.
 *
 * @param piecesAtOnce how many pieces there is memory for, read or waiting to be taken.
 */
internal class PaintingLoader(private val piecesAtOnce: Int, private val open: (String) -> InputStream) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        piecesAtOnce = if (Runtime.getRuntime().maxMemory() >= ROOMY_HEAP_BYTES) PIECES_IN_ROOMY_HEAP else 1,
        open = { name -> context.assets.open("$DIRECTORY/$name") },
    )

    /** How to read each piece, in the order the renderer takes them. What comes after the first follows from it. */
    fun parts(): Sequence<() -> PaintingPart> = sequence {
        yield { PaintingPart.Start(info) }
        for (texture in PaintingTexture.entries) yield { pixels(texture) }
        for (row in 0 until info.maskHeight step info.cellRows) yield { cells(row) }
        yield(::drift)
    }

    private val info by lazy {
        Json.decodeFromString<PaintingInfo>(open("painting.json").use { it.readBytes() }.decodeToString())
    }

    /**
     * [give] gets the pieces one after another, in their order, and returns once each is taken. The next ones are read
     * meanwhile, side by side, [piecesAtOnce] in memory at most.
     */
    suspend fun load(give: suspend (PaintingPart) -> Unit) {
        val startedNanos = System.nanoTime()
        if (piecesAtOnce == 1) {
            // Nothing here holds a piece that was taken while the next one is read.
            for (read in parts()) give(withContext(Dispatchers.IO) { read() })
        } else {
            coroutineScope {
                val room = Semaphore(piecesAtOnce)
                val pieces = Channel<Deferred<PaintingPart>>(Channel.UNLIMITED)
                launch(Dispatchers.IO) {
                    for (read in parts()) {
                        room.acquire()
                        pieces.send(async { read() })
                    }
                    pieces.close()
                }
                for (piece in pieces) {
                    give(piece.await())
                    room.release()
                }
            }
        }
        Timber.i("The painting took %d ms to load, %d pieces at once", (System.nanoTime() - startedNanos) / 1_000_000, piecesAtOnce)
    }

    private fun pixels(texture: PaintingTexture): PaintingPart {
        val bytes = when (texture) {
            PaintingTexture.SKY -> bytes("sky.etc2", info.pictureBytes)
            PaintingTexture.LAYERS -> bytes("layers.etc2", info.pictureBytes)
            PaintingTexture.MASKS -> bytes("masks.rg8", info.maskWidth * info.maskHeight * 2)
            PaintingTexture.GLOW -> bytes("glow.rg8", info.glowWidth * info.glowHeight * 2)
            PaintingTexture.FIELD -> field(info.fieldWidth, info.fieldHeight)
            PaintingTexture.KINDS -> bytes("kinds.rg8", info.fieldWidth * info.fieldHeight * 2)
        }
        return PaintingPart.Pixels(texture, bytes)
    }

    /** Straight into the array it stays in: reading it into one that grows takes twice as much for a moment. */
    private fun bytes(name: String, size: Int) = ByteArray(size).also { bytes ->
        DataInputStream(open(name)).use { it.readFully(bytes) }
    }

    /** A file for each piece: one number of every place of its rows, then the next one. */
    private fun cells(row: Int): PaintingPart {
        val rows = minOf(info.cellRows, info.maskHeight - row)
        val places = info.maskWidth * rows
        val cells = ByteArray(places * CELL_NUMBERS)
        forEachColumn("cells-${row / info.cellRows}.bin", CELL_NUMBERS, places) { number, bytes ->
            for (i in 0 until places) cells[i * CELL_NUMBERS + number] = bytes[i]
        }
        return PaintingPart.Cells(row, rows, cells)
    }

    /** Kept a number of every pixel after another, each as how far it is from the pixel's before it: that packs smaller. */
    private fun field(width: Int, height: Int): ByteArray {
        val field = ByteArray(width * height * FIELD_NUMBERS)
        forEachColumn("field.bin", FIELD_NUMBERS, width * height) { number, steps ->
            for (y in 0 until height) {
                var value = 0
                for (x in 0 until width) {
                    value += steps[y * width + x]
                    field[(y * width + x) * FIELD_NUMBERS + number] = value.toByte()
                }
            }
        }
        return field
    }

    /** Kept the same way, in two bytes a number, the sign in the lowest bit: the low bytes, then the high ones. */
    private fun drift(): PaintingPart {
        val width = info.driftWidth
        val count = width * info.driftHeight
        val way = FloatArray(count * 4)
        val from = FloatArray(count * 4)
        val side = FloatArray(count)
        val steps = IntArray(count)
        forEachColumn("drift.bin", DRIFT_NUMBERS * 2, count) { column, bytes ->
            if (column % 2 == 0) {
                for (i in 0 until count) steps[i] = bytes[i].toInt() and 0xFF
                return@forEachColumn
            }
            val number = column / 2
            // The way in speeds of the strokes, how far off the hidden paint is in heights of the painting.
            val scale = DRIFT_STEP * when (number) {
                0, 1, 3 -> 2f
                in 4..7 -> 0.5f
                else -> 1f
            }
            for (i in 0 until count) {
                val stored = steps[i] or ((bytes[i].toInt() and 0xFF) shl 8)
                val before = if (i % width > 0) steps[i - 1] else if (i > 0) steps[i - width] else 0
                steps[i] = before + ((stored ushr 1) xor -(stored and 1))
                val value = steps[i] * scale
                when (number) {
                    in 0..3 -> way[i * 4 + number] = value
                    in 4..7 -> from[i * 4 + number - 4] = value
                    else -> side[i] = value
                }
            }
        }
        return PaintingPart.Drift(way, from, side)
    }

    /** Hands [use] the [columns] columns of the file one after another, [count] bytes each. */
    private inline fun forEachColumn(name: String, columns: Int, count: Int, use: (column: Int, bytes: ByteArray) -> Unit) {
        val bytes = ByteArray(count)
        DataInputStream(open(name)).use { input ->
            for (column in 0 until columns) {
                input.readFully(bytes)
                use(column, bytes)
            }
        }
    }

    companion object {
        /** In the assets: the painting's data and its shaders. */
        const val DIRECTORY = "starry-night"

        /**
         * A piece is 8 MB at most, and the painting may be loaded two or three times at once: for the wallpaper, its
         * preview in the system's picker, the settings' screen.
         */
        private const val ROOMY_HEAP_BYTES = 192L shl 20
        private const val PIECES_IN_ROOMY_HEAP = 3

        private const val CELL_NUMBERS = 4
        private const val FIELD_NUMBERS = 4
        private const val DRIFT_NUMBERS = 9

        /** Of the numbers in `drift.bin`: `export.mjs` keeps an eighth of a 16-bit fraction. */
        private const val DRIFT_STEP = 8f / 32767
    }
}
