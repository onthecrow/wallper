package com.onthecrow.wallper.starrynight.scene

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** What of the painting was painted at one go: [view] of it, on [width] x [height] pixels. */
internal data class PaintedPart(val view: PaintingView, val width: Int, val height: Int)

/**
 * What to paint for a screen of [width] x [height] pixels while the picture moves over it: a little more than it
 * shows, on the side it goes to, so that the frames after this one find theirs in it and only move it.
 *
 * @param spare how many pixels more than the screen's a part may have, across and down.
 */
internal data class PaintedScreen(val width: Int, val height: Int, val spare: Int) {

    fun exactly(view: PaintingView) = PaintedPart(view, width, height)

    /**
     * [view] and where it will be [AHEAD] frames later if it goes on as it did since the last one, which showed
     * [before]. For one that stays it is [view] exactly; and what is there of [view] lies pixel on pixel always.
     */
    fun ahead(view: PaintingView, before: PaintingView?): PaintedPart {
        if (before == null || before == view) return exactly(view)
        var left = 0f
        var top = 0f
        var right = 1f
        var bottom = 1f
        before.corners().zip(CORNERS) { (x, y), (across, down) ->
            val (wasAcross, wasDown) = view.placeOf(x, y)
            val nextAcross = across + (across - wasAcross) * AHEAD
            val nextDown = down + (down - wasDown) * AHEAD
            left = min(left, nextAcross)
            right = max(right, nextAcross)
            top = min(top, nextDown)
            bottom = max(bottom, nextDown)
        }
        val (atLeft, atRight) = spared(-left * width, (right - 1) * width)
        val (atTop, atBottom) = spared(-top * height, (bottom - 1) * height)
        val asideAcross = (atRight - atLeft) / 2f / width
        val asideDown = (atBottom - atTop) / 2f / height
        val (acrossX, acrossY) = view.across
        val (downX, downY) = view.down
        val partWidth = width + atLeft + atRight
        val partHeight = height + atTop + atBottom
        return PaintedPart(
            view = view.copy(
                centerX = view.centerX + acrossX * asideAcross + downX * asideDown,
                centerY = view.centerY + acrossY * asideAcross + downY * asideDown,
                width = view.width * partWidth / width,
                height = view.height * partHeight / height,
            ),
            width = partWidth,
            height = partHeight,
        )
    }

    /** All that the screen shows of [view] is in [part], in about as many pixels as it takes on the screen. */
    fun isIn(part: PaintedPart, view: PaintingView): Boolean {
        val nearer = part.height / part.view.height / (height / view.height)
        if (abs(nearer - 1) > MOST_NEARER) return false
        return view.corners().all { (x, y) ->
            val (across, down) = part.view.placeOf(x, y)
            isWithin(across, part.width) && isWithin(down, part.height)
        }
    }

    private fun isWithin(place: Float, pixels: Int) = place * pixels >= -SLACK && (place - 1) * pixels <= SLACK

    /** Whole pixels for as many on either side, less of both where that is more than there are. */
    private fun spared(before: Float, after: Float): Pair<Int, Int> {
        val part = min(1f, spare / max(before + after, 1f))
        val first = ceil(before * part - ROUNDING).toInt()
        return Pair(first, min(ceil(after * part - ROUNDING).toInt(), spare - first))
    }

    private companion object {
        /** The frames of a swipe from one painting to the next, 3 at 60 a second and 20, and some for its getting faster. */
        const val AHEAD = 4f

        /** A picture that comes nearer is painted anew before it gets soft. */
        const val MOST_NEARER = 0.03f

        /** Of a pixel. */
        const val SLACK = 0.5f
        const val ROUNDING = 0.01f

        /** Of a screen, across and down, as [PaintingView.corners] has them. */
        val CORNERS = listOf(Pair(0f, 0f), Pair(1f, 0f), Pair(0f, 1f), Pair(1f, 1f))
    }
}

/** The places on the painting under the screen's corners: top left, top right, bottom left, bottom right. */
internal fun PaintingView.corners(): List<Pair<Float, Float>> {
    val (x, y) = corner
    val (acrossX, acrossY) = across
    val (downX, downY) = down
    return listOf(Pair(x, y), Pair(x + acrossX, y + acrossY), Pair(x + downX, y + downY), Pair(x + acrossX + downX, y + acrossY + downY))
}

/** Where on the screen the place [x], [y] of the painting is: 0 to 1 from its top left corner, across and down. */
internal fun PaintingView.placeOf(x: Float, y: Float): Pair<Float, Float> {
    val (cornerX, cornerY) = corner
    val (acrossX, acrossY) = across
    val (downX, downY) = down
    return Pair(
        ((x - cornerX) * acrossX + (y - cornerY) * acrossY) / (acrossX * acrossX + acrossY * acrossY),
        ((x - cornerX) * downX + (y - cornerY) * downY) / (downX * downX + downY * downY),
    )
}
