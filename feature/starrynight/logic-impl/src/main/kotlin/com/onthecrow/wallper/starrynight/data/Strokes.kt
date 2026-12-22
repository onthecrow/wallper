package com.onthecrow.wallper.starrynight.data

import com.onthecrow.wallper.starrynight.scene.PaintingView
import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlin.math.max

/**
 * The painting's strokes, in the order they are painted. On the screen there is about a third of the painting, so
 * only the strokes that can get there are drawn ([collect]): each is known by the box it never leaves.
 *
 * @param shapes [BYTES] of each stroke: its colour and kind, its shape, its chance, as `stroke.vert` reads them.
 */
internal class Strokes(val count: Int, private val shapes: ByteArray, lines: ShortArray) {

    /** Left, top, right and bottom of every stroke's box, in heights of the painting. */
    private val boxes = FloatArray(count * 4)

    init {
        for (stroke in 0 until count) measure(stroke, lines)
    }

    /**
     * Puts those of the strokes [from] until [until] that may touch [view] into [to], in their order: each
     * [INSTANCE_BYTES], its [shapes] and its number. Returns how many.
     */
    fun collect(from: Int, until: Int, view: PaintingView, to: ByteBuffer): Int {
        val right = view.x + view.width
        val bottom = view.y + view.height
        var found = 0
        for (stroke in from until until) {
            val box = stroke * 4
            if (boxes[box] > right || boxes[box + 2] < view.x || boxes[box + 1] > bottom || boxes[box + 3] < view.y) continue
            to.put(shapes, stroke * BYTES, BYTES).putInt(stroke)
            found++
        }
        return found
    }

    private fun byte(stroke: Int, at: Int) = shapes[stroke * BYTES + at].toInt() and 0xFF

    private fun measure(stroke: Int, lines: ShortArray) {
        val first = stroke * POINTS * 2
        val kind = byte(stroke, KIND)
        val halfWidth = byte(stroke, HALF_WIDTH) / 255f * WIDEST
        val box = stroke * 4
        if (kind == STAR) { // It goes round the star's middle, its second point.
            val middleX = place(lines[first + 2])
            val middleY = place(lines[first + 3])
            val reach = hypot(place(lines[first]) - middleX, place(lines[first + 1]) - middleY) + halfWidth + SLACK
            boxes[box] = middleX - reach
            boxes[box + 1] = middleY - reach
            boxes[box + 2] = middleX + reach
            boxes[box + 3] = middleY + reach
            return
        }
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (point in 0..lastPoint(kind, byte(stroke, END))) {
            val x = place(lines[first + point * 2])
            val y = place(lines[first + point * 2 + 1])
            left = minOf(left, x)
            top = minOf(top, y)
            right = maxOf(right, x)
            bottom = maxOf(bottom, y)
        }
        // The curve through the points may bulge past them a little; what stands on the ground sways in the wind.
        val margin = halfWidth + SLACK + max(right - left, bottom - top) * BULGE
        val sway = if (kind in CYPRESS..HOUSES) SWAY else 0f
        boxes[box] = left - margin - sway
        boxes[box + 1] = top - margin
        boxes[box + 2] = right + margin + sway
        boxes[box + 3] = bottom + margin
    }

    companion object {
        /** Of a stroke's shape in the data. */
        const val BYTES = 12

        /** Of a stroke in what [collect] gives: its shape and its number. */
        const val INSTANCE_BYTES = 16

        /** Of a stroke's line. */
        const val POINTS = 16

        /** Strokes a row of the texture with their lines, as `stroke.vert` finds them. */
        const val IN_ROW = 128

        private const val KIND = 3
        private const val HALF_WIDTH = 4
        private const val END = 6

        // The kinds stroke.vert knows, as far as a box depends on them.
        private const val STAR = 1
        private const val CYPRESS = 2
        private const val HOUSES = 5

        /** What a half width of 255 is. */
        private const val WIDEST = 0.012f
        private const val SLACK = 0.001f
        private const val BULGE = 0.1f

        /** The cypress' top goes no further aside (`sway` in `common.glsl`: 0.016 times 1.2 to the power of 1.6). */
        private const val SWAY = 0.022f

        /** The last point of its line a stroke of [kind] uses, whose line ends at [end] of 255. */
        fun lastPoint(kind: Int, end: Int): Int = if (kind == STAR) 2 else max((end / 255f * 15 + 0.5f).toInt(), 1)

        /** A coordinate as the lines keep it, in heights of the painting. */
        fun place(stored: Short): Float = (stored.toInt() and 0xFFFF) / 65535f * 2 - 0.25f
    }
}
