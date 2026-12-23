package com.onthecrow.wallper.core.engine.impl.pages

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Where the home screen's pages are, guessed from the finger alone: they go with it, and once it lifts they turn or
 * go back, as launchers do it (Android's own turns a page after 0.4 of the screen or a flick).
 *
 * Nobody says how many pages there are: [LAST_PAGE] is as many as Android spreads a static wallpaper over at least.
 * Past either end nothing moves, so whatever the guess got wrong is put right on the launcher's first page.
 *
 * Positions are in pages from the leftmost one, times in milliseconds of the uptime.
 */
internal class SwipePages(
    /** How far a finger goes before it drags, in pixels. */
    private val slop: Float,
    /** From how fast a finger's lift is a flick, in pixels a second. */
    private val flickSpeed: Float,
    startsAtRight: Boolean,
) {

    private var page = if (startsAtRight) LAST_PAGE else 0
    private var touch: Touch? = null
    private var settling: Settling? = null

    /** A finger drags the pages now. */
    val isDragged: Boolean
        get() = touch?.isDragging == true

    fun onDown(x: Float, y: Float, timeMs: Long) {
        touch = Touch(x, y, timeMs)
    }

    /** Whether this move is what began a drag. */
    fun onMove(x: Float, y: Float, timeMs: Long, width: Int): Boolean {
        val touch = touch ?: return false
        if (touch.isDragging) {
            touch.moveTo(x, timeMs)
            return false
        }
        val byX = abs(x - touch.downX)
        val byY = abs(y - touch.downY)
        if (byX <= slop && byY <= slop) return false
        // Up or down is the launcher's drawer or the shade; a finger that was held first carries an icon.
        if (byX <= byY || timeMs - touch.downMs > HOLD_MS) {
            this.touch = null
            return false
        }
        touch.startDrag(x, from = positionAt(timeMs), width = width)
        touch.moveTo(x, timeMs)
        settling = null
        return true
    }

    /** Which way the pages were turned: 1 to the page on the right, -1 to the one on the left, 0 for back again. */
    fun onUp(x: Float, timeMs: Long): Int {
        val touch = touch?.takeIf { it.isDragging }
        this.touch = null
        touch ?: return 0
        touch.moveTo(x, timeMs)
        val speed = touch.speed(timeMs)
        val turn = turnOf(moved = (x - touch.downX) / touch.width, speed = speed)
        settle(touch, turn, speed, timeMs)
        return turn
    }

    /** The touch was something else after all: the pages go back to where they were. */
    fun onCancel(timeMs: Long) {
        val touch = touch?.takeIf { it.isDragging }
        this.touch = null
        if (touch != null) settle(touch, turn = 0, speed = 0f, timeMs = timeMs)
    }

    /** The drag that has just begun takes the pages from [position], wherever they were thought to be. */
    fun dragFrom(position: Float) {
        page = position.roundToInt().coerceIn(0, LAST_PAGE)
        touch?.dragFrom = position
    }

    fun positionAt(timeMs: Long): Float {
        val position = touch?.takeIf { it.isDragging }?.position ?: settling?.at(timeMs, page) ?: page.toFloat()
        return position.coerceIn(0f, LAST_PAGE.toFloat())
    }

    /** The pages still go to where the finger left them for. */
    fun isSettling(timeMs: Long): Boolean = !isDragged && settling?.isOver(timeMs) == false

    private fun turnOf(moved: Float, speed: Float): Int {
        val isFlick = abs(speed) > flickSpeed
        // The page on the right comes as the finger goes left.
        return when {
            // Flicked back from far away: the page it came from.
            isFlick && abs(moved) > BACK_DISTANCE && sign(moved) != sign(speed) -> 0
            isFlick -> -sign(speed).toInt()
            abs(moved) > TURN_DISTANCE -> -sign(moved).toInt()
            else -> 0
        }
    }

    private fun settle(touch: Touch, turn: Int, speed: Float, timeMs: Long) {
        page = (page + turn).coerceIn(0, LAST_PAGE)
        settling = Settling(
            from = touch.position.coerceIn(0f, LAST_PAGE.toFloat()),
            speed = -speed / touch.width,
            startMs = timeMs,
        )
    }

    private class Touch(val downX: Float, val downY: Float, val downMs: Long) {
        var isDragging = false
            private set
        var width = 1
            private set
        private var dragX = 0f
        var dragFrom = 0f
        private var x = downX

        /** The finger's last [SPEED_MS], to tell a flick. */
        private val trail = ArrayDeque<Pair<Long, Float>>()

        val position: Float
            get() = dragFrom - (x - dragX) / width

        fun startDrag(x: Float, from: Float, width: Int) {
            isDragging = true
            // From here, not from where it came down: the picture doesn't jump by the slop.
            dragX = x
            dragFrom = from
            this.width = width.coerceAtLeast(1)
            trail += downMs to downX
        }

        fun moveTo(x: Float, timeMs: Long) {
            this.x = x
            trail += timeMs to x
            while (trail.size > 2 && timeMs - trail.first().first > SPEED_MS) trail.removeFirst()
        }

        /** In pixels a second, to the right. */
        fun speed(timeMs: Long): Float {
            val recent = trail.filter { timeMs - it.first <= SPEED_MS }
            val (startMs, startX) = recent.firstOrNull() ?: return 0f
            val (endMs, endX) = recent.last()
            return if (endMs > startMs) (endX - startX) * 1000 / (endMs - startMs) else 0f
        }
    }

    /** The way from where the finger let go to a page: a spring that never goes past it. */
    private class Settling(private val from: Float, private val speed: Float, private val startMs: Long) {

        fun isOver(timeMs: Long) = timeMs - startMs >= SETTLE_MS

        fun at(timeMs: Long, page: Int): Float {
            if (isOver(timeMs)) return page.toFloat()
            val seconds = (timeMs - startMs).coerceAtLeast(0) / 1000f
            val distance = from - page
            val pull = STIFFNESS * distance
            // Any faster towards the page and it would go past it.
            val start = if (distance > 0) speed.coerceAtLeast(-pull) else speed.coerceAtMost(-pull)
            return page + (distance + (start + pull) * seconds) * exp(-STIFFNESS * seconds)
        }
    }

    companion object {
        const val LAST_PAGE = 3

        /** A finger held longer than this picks something up, in any launcher. */
        private const val HOLD_MS = 400L

        /** In widths of the screen: how far a slow finger turns a page, and from how far a flick back returns. */
        private const val TURN_DISTANCE = 0.4f
        private const val BACK_DISTANCE = 0.33f

        private const val SPEED_MS = 100L
        private const val SETTLE_MS = 700L
        private const val STIFFNESS = 12f
    }
}
