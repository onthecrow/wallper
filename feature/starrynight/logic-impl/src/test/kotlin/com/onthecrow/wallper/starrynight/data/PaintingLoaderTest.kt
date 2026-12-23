package com.onthecrow.wallper.starrynight.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The painting as it comes with the app: what `scan.frag` and the renderer take for granted about it. */
class PaintingLoaderTest {

    private val parts = PaintingLoader(piecesAtOnce = 1, ::open).parts().map { it() }.toList()
    private val info = (parts.first() as PaintingPart.Start).info

    @Test
    fun `every part has the size it says`() {
        val pixels = parts.filterIsInstance<PaintingPart.Pixels>().associate { it.texture to it.bytes.size }
        assertEquals(PaintingTexture.entries.toSet(), pixels.keys)
        for ((name, size) in listOf(
            "sky.etc2" to pixels[PaintingTexture.SKY]!!,
            "layers.etc2" to pixels[PaintingTexture.LAYERS]!!,
            "masks.rg8" to pixels[PaintingTexture.MASKS]!!,
            "glow.rg8" to pixels[PaintingTexture.GLOW]!!,
            "field.bin" to pixels[PaintingTexture.FIELD]!!,
            "kinds.rg8" to pixels[PaintingTexture.KINDS]!!,
            "drift.bin" to info.driftWidth * info.driftHeight * 9 * Short.SIZE_BYTES,
        ) + parts.filterIsInstance<PaintingPart.Cells>().mapIndexed { i, cells -> "cells-$i.bin" to cells.bytes.size }) {
            assertEquals(File("src/main/assets/${PaintingLoader.DIRECTORY}/$name").length(), size.toLong(), name)
        }
    }

    @Test
    fun `with little memory a piece is read only once the one before it is taken`() = runBlocking {
        val opened = mutableListOf<String>()
        val openedAtEach = mutableListOf<Int>()
        PaintingLoader(piecesAtOnce = 1) { name -> open(name).also { opened += name } }.load { openedAtEach += opened.size }
        assertEquals((1..parts.size).toList(), openedAtEach)
    }

    @Test
    fun `with more memory the next pieces are read meanwhile, in their order and no more than there is room for`() = runBlocking {
        val opened = AtomicInteger()
        val taken = mutableListOf<PaintingPart>()
        PaintingLoader(piecesAtOnce = 3) { name -> open(name).also { opened.incrementAndGet() } }.load { part ->
            val ahead = minOf(taken.size + 3, parts.size)
            // It waits here until the pieces there is room for are being read, then sees that no more are.
            withTimeout(10_000) { while (opened.get() < ahead) delay(1) }
            delay(20)
            assertEquals(ahead, opened.get())
            taken += part
        }
        assertEquals(parts.map(::told), taken.map(::told))
    }

    @Test
    fun `a file that can't be read ends the loading, whoever reads it`() {
        for (piecesAtOnce in listOf(1, 3)) {
            val loader = PaintingLoader(piecesAtOnce) { name -> if (name == "glow.rg8") throw IOException(name) else open(name) }
            var taken = 0
            assertFailsWith<IOException> { runBlocking { loader.load { taken++ } } }
            assertTrue(taken <= 4, "$taken")
        }
    }

    private fun told(part: PaintingPart): Any = when (part) {
        is PaintingPart.Start -> part.info
        is PaintingPart.Pixels -> part.texture to part.bytes.contentHashCode()
        is PaintingPart.Cells -> part.row to part.bytes.contentHashCode()
        is PaintingPart.Drift -> part.way.contentHashCode()
    }

    @Test
    fun `no piece takes more than its share of memory`() {
        for (part in parts) {
            val size = when (part) {
                is PaintingPart.Start -> 0
                is PaintingPart.Pixels -> part.bytes.size
                is PaintingPart.Cells -> part.bytes.size
                is PaintingPart.Drift -> (part.way.size + part.from.size + part.side.size) * Float.SIZE_BYTES
            }
            assertTrue(size <= 8 shl 20, "$part: $size")
        }
    }

    @Test
    fun `the cells come row after row and tell the painting's strokes apart`() {
        val cells = parts.filterIsInstance<PaintingPart.Cells>()
        assertTrue(cells.size > 1)
        assertEquals(info.maskHeight, cells.fold(0) { row, part -> assertEquals(row, part.row); row + part.rows })
        val all = cells.map { it.bytes }.reduce(ByteArray::plus)
        val places = info.maskWidth * info.maskHeight
        assertEquals(places * 4, all.size)

        fun at(x: Float, y: Float) = ((y * info.maskHeight).toInt() * info.maskWidth + (x / info.aspect * info.maskWidth).toInt()) * 4
        // The cypress, and the sky beside it and between two of its tips.
        assertEquals(-1, all[at(0.25f, 0.6f) + 2])
        assertEquals(0, all[at(0.9f, 0.6f) + 2])
        assertEquals(0, all[at(0.338f, 0.64f) + 2])
        // The steeple, and the hills on both sides of it: under LOW no star's stroke is there but the village.
        assertEquals(-1, all[at(0.709f, 0.7304f) + 3])
        assertEquals(0, all[at(0.68f, 0.7304f) + 3])
        assertEquals(0, all[at(0.735f, 0.7304f) + 3])
        // Between LOW and the steeple's tip there is nothing: neither the last star nor the village reaches there.
        for (y in (LOW * info.maskHeight).toInt()..(LOW * info.maskHeight).toInt() + 5) {
            assertTrue((0 until info.maskWidth).all { all[(y * info.maskWidth + it) * 4 + 3].toInt() == 0 }, "row $y")
        }
        // Where the land passes from the piece of it that lies aside to its own place, both have the same strokes.
        for (y in info.maskHeight * 3 / 4 until info.maskHeight) {
            val own = y * info.maskWidth + info.maskWidth / 2
            val aside = own + (ASIDE_X * info.maskWidth).roundToInt() + (ASIDE_Y * info.maskHeight).roundToInt() * info.maskWidth
            assertEquals(all[own * 4 + 1], all[aside * 4 + 1], "row $y")
        }
        for (kind in 2..3) {
            val share = (0 until places).count { all[it * 4 + kind].toInt() != 0 } / places.toFloat()
            assertTrue(share in 0.03f..0.3f, "$kind: $share")
        }
        // A stroke is one number over many places: a byte read wrong would leave none next to its like.
        for (number in 0..1) {
            val alike = (0 until places - 1).count { all[it * 4 + number] == all[it * 4 + 4 + number] } / places.toFloat()
            assertTrue(alike in 0.7f..0.98f, "$number: $alike")
            assertEquals(256, (0 until places).mapTo(mutableSetOf()) { all[it * 4 + number] }.size)
        }
    }

    @Test
    fun `the sky's flow carries paint everywhere`() {
        val drift = parts.last() as PaintingPart.Drift
        val places = info.driftWidth * info.driftHeight
        assertEquals(listOf(places * 4, places * 4, places), listOf(drift.way.size, drift.from.size, drift.side.size))
        for (values in listOf(drift.way, drift.from, drift.side)) assertTrue(values.all { it in -2f..2f })
        // As fast as the strokes, about: a byte read wrong would leave the numbers after it anywhere.
        val speeds = (0 until places).map { hypot(drift.way[it * 4], drift.way[it * 4 + 1]) }
        assertTrue(speeds.average() in 0.8..1.2, "${speeds.average()}")
        assertTrue(speeds.count { it < 0.1f } < places * 0.03, "${speeds.count { it < 0.1f }} of $places are still")
        assertTrue((0 until places).all { drift.way[it * 4 + 2] in -0.001f..1.001f })
    }

    @Test
    fun `the strokes' field has directions near the stars and in the layers`() {
        val field = parts.filterIsInstance<PaintingPart.Pixels>().first { it.texture == PaintingTexture.FIELD }.bytes
        fun length(place: Int, at: Int): Float {
            fun part(c: Int) = (field[place * 4 + at + c].toInt() and 0xFF) / 127f - 1
            return hypot(part(0), part(1))
        }
        val places = field.size / 4
        for (at in listOf(0, 2)) {
            val lengths = (0 until places).map { length(it, at) }
            // One long, or none where it isn't needed.
            assertTrue(lengths.count { it > 0.05f && it !in 0.8f..1.2f } < places * 0.02)
            assertTrue(lengths.count { it > 0.8f } > places * 0.1)
        }
    }

    private fun open(name: String) = File("src/main/assets/${PaintingLoader.DIRECTORY}/$name").inputStream()

    private companion object {
        /** Of `scan.frag`: where the piece of the land lies. */
        const val ASIDE_X = 0.4375f
        const val ASIDE_Y = -0.6494218f

        /** Of `scan.frag`: over it the stars' strokes are told, under it the village. */
        const val LOW = 0.632f
    }
}
