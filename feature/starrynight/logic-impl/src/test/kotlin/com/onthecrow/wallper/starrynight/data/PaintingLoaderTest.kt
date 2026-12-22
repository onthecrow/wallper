package com.onthecrow.wallper.starrynight.data

import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingView
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The painting as it comes with the app: what `stroke.vert` and the renderer take for granted about it. */
class PaintingLoaderTest {

    private val loader = PaintingLoader { File("src/main/assets/${PaintingLoader.DIRECTORY}/$it").inputStream() }
    private val painting = loader.parts.first()() as PaintingPart.Lines
    private val info = painting.info
    private val everything = PaintingView(-1f, -1f, 4f, 4f)

    @Test
    fun `every part has the size it says`() {
        val pixels = loader.parts.drop(1).map { it() as PaintingPart.Pixels }.associate { it.texture to it.bytes.size }
        assertEquals(PaintingTexture.entries.toSet(), pixels.keys)
        for ((name, size) in listOf(
            "sky.etc2" to pixels[PaintingTexture.SKY]!!,
            "ground.etc2" to pixels[PaintingTexture.GROUND]!!,
            "masks.rg8" to pixels[PaintingTexture.MASKS]!!,
            "glow.rg8" to pixels[PaintingTexture.GLOW]!!,
            "bristles.r8" to pixels[PaintingTexture.BRISTLES]!!,
            "strokes.bin" to info.strokes * Strokes.BYTES,
            "lines.bin" to info.strokes * Strokes.POINTS * 2 * Short.SIZE_BYTES,
        )) {
            assertEquals(File("src/main/assets/${PaintingLoader.DIRECTORY}/$name").length(), size.toLong(), name)
        }
    }

    @Test
    fun `a piece is read only once the one before it is taken`() = runBlocking {
        val opened = mutableListOf<String>()
        val counting = PaintingLoader { name ->
            opened += name
            File("src/main/assets/${PaintingLoader.DIRECTORY}/$name").inputStream()
        }
        val openedAtEach = mutableListOf<Int>()
        counting.load { openedAtEach += opened.size }
        // The strokes come in two files, and the sizes with them; every other piece in one.
        assertEquals(listOf(3, 4, 5, 6, 7, 8), openedAtEach)
    }

    @Test
    fun `the lines fill whole rows of their texture`() {
        val row = Strokes.IN_ROW * Strokes.POINTS * 2
        assertEquals(0, painting.values.size % row)
        assertTrue(painting.values.size >= info.strokes * Strokes.POINTS * 2)
        // OpenGL ES 3.0 promises textures of 2048 x 2048.
        assertTrue(row / 2 <= 2048 && painting.values.size / row <= 2048)
    }

    @Test
    fun `the sky's strokes come before the ground's`() {
        val kinds = kinds()
        assertTrue(kinds.take(info.skyStrokes).all { it in listOf(0, 1, 6, 7) })
        assertTrue(kinds.drop(info.skyStrokes).all { it in 2..5 })
    }

    @Test
    fun `the lines go over the painting smoothly`() {
        val kinds = kinds()
        val shapes = collect(everything, 0, info.strokes).first
        var longest = 0f
        for (stroke in kinds.indices) {
            val last = Strokes.lastPoint(kinds[stroke], shapes.get(stroke * Strokes.INSTANCE_BYTES + 6).toInt() and 0xFF)
            for (point in 0..last) {
                val x = x(stroke, point)
                val y = y(stroke, point)
                assertTrue(x in -0.25f..1.75f && y in -0.25f..1.75f, "Stroke $stroke is at $x, $y")
                if (point > 0 && kinds[stroke] != 1) {
                    longest = maxOf(longest, abs(x - x(stroke, point - 1)), abs(y - y(stroke, point - 1)))
                }
            }
        }
        // A byte read wrong would throw a point across the painting.
        assertTrue(longest < 0.05f, "A step of $longest")
    }

    @Test
    fun `the strokes on the screen are all of those that reach it, in their order`() {
        val view = PaintingFit(1080, 2400).view(StarryNightSettings(), 0.5f)
        val (strokes, count) = collect(view, 0, info.strokes)
        val numbers = (0 until count).map { strokes.getInt(it * Strokes.INSTANCE_BYTES + Strokes.BYTES) }
        assertEquals(numbers.sorted(), numbers)
        // About as much as the screen shows of the painting, and what stands just past its edges.
        assertTrue(count < info.strokes * 0.55, "$count of ${info.strokes}")

        val collected = numbers.toSet()
        val kinds = kinds()
        val shapes = collect(everything, 0, info.strokes).first
        for (stroke in 0 until info.strokes) {
            if (stroke in collected) continue
            val last = Strokes.lastPoint(kinds[stroke], shapes.get(stroke * Strokes.INSTANCE_BYTES + 6).toInt() and 0xFF)
            for (point in 0..last) {
                val x = x(stroke, point)
                val y = y(stroke, point)
                val isIn = x > view.x && x < view.x + view.width && y > view.y && y < view.y + view.height
                assertTrue(!isIn, "Stroke $stroke is on the screen and isn't drawn")
            }
        }
    }

    @Test
    fun `a star's stroke is drawn wherever it turns to`() {
        val star = kinds().indexOf(1)
        val middleX = x(star, 1)
        val middleY = y(star, 1)
        val far = kotlin.math.hypot(x(star, 0) - middleX, y(star, 0) - middleY)
        for ((toX, toY) in listOf(far to 0f, -far to 0f, 0f to far, 0f to -far)) {
            val there = PaintingView(middleX + toX, middleY + toY, 0f, 0f)
            assertEquals(1, collect(there, star, star + 1).second)
        }
    }

    private fun kinds(): List<Int> {
        val (strokes, count) = collect(everything, 0, info.strokes)
        assertEquals(info.strokes, count)
        return (0 until count).map { strokes.get(it * Strokes.INSTANCE_BYTES + 3).toInt() and 0xFF }
    }

    private fun collect(view: PaintingView, from: Int, until: Int): Pair<ByteBuffer, Int> {
        val buffer = ByteBuffer.allocate((until - from) * Strokes.INSTANCE_BYTES)
        return buffer to painting.strokes.collect(from, until, view, buffer)
    }

    private fun x(stroke: Int, point: Int) = Strokes.place(painting.values[(stroke * Strokes.POINTS + point) * 2])
    private fun y(stroke: Int, point: Int) = Strokes.place(painting.values[(stroke * Strokes.POINTS + point) * 2 + 1])
}
