package com.onthecrow.wallper.core.engine.impl.pages

/** Where the home screen's pages are, as every wallpaper takes it: [offset] 0 to 1 from the left, a [step] over 0. */
internal data class PageOffset(val offset: Float, val step: Float)

/**
 * Where the launcher's pages are: as the launcher says, or, when it says nothing (One UI Home and other makers' own),
 * as the finger moves them ([SwipePages]).
 *
 * Which launchers are silent isn't known by name but by what they do. One that speaks declares its pages (a step)
 * or moves the offset while a finger swipes, and is believed. The system fills in for one that does neither: the
 * offset stays at an edge, or where the launcher once put it, and the step is negative. The step alone proves
 * nothing: after a change of launcher the system goes on giving the last one's. So a launcher that speaks is taken for
 * silent too once [MAX_MISSES] swipes in a row, each with a page to go to, didn't move the offset, and believed again
 * as soon as a swipe does.
 */
internal class LauncherPages(slop: Float, flickSpeed: Float, startsAtRight: Boolean) {

    private val swipes = SwipePages(slop, flickSpeed, startsAtRight)

    private var offset = 0f
    private var step = 0f
    private var zoom = 0f

    /** The offset has moved with a swipe. */
    private var hasAnswered = false

    /** Swipes in a row the launcher should have answered and didn't. */
    private var misses = 0

    /** The offset has moved since the last swipe began. */
    private var isAnswered = true

    /** The last swipe should have turned a page: with no answer by the next one, it is a miss. */
    private var isAnswerDue = false
    private var liftedMs: Long? = null

    /** The launcher doesn't say where its pages are. */
    val isSilent: Boolean
        get() = misses >= MAX_MISSES || (step <= 0 && !hasAnswered)

    fun onOffset(offset: Float, step: Float, timeMs: Long) {
        // The system says the same again whenever the wallpaper's window changes.
        if (step != this.step && step > 0) misses = 0
        this.step = step
        if (offset == this.offset) return
        this.offset = offset
        if (swipes.isDragged || liftedMs?.let { timeMs - it < ANSWER_MS } == true) {
            hasAnswered = true
            isAnswered = true
            misses = 0
        }
    }

    /** The system draws the wallpaper farther away under the launcher's drawer, its recents and its edit mode. */
    fun onZoom(zoom: Float, timeMs: Long) {
        this.zoom = zoom
        if (zoom >= AWAY_ZOOM) onCancel(timeMs)
    }

    fun onDown(x: Float, y: Float, timeMs: Long) = swipes.onDown(x, y, timeMs)

    fun onMove(x: Float, y: Float, timeMs: Long, width: Int) {
        if (zoom >= AWAY_ZOOM) return
        if (!swipes.onMove(x, y, timeMs, width)) return
        // The picture is where the launcher last said: if it falls silent, the finger takes it from there.
        if (!isSilent) swipes.dragFrom(offset * SwipePages.LAST_PAGE)
        if (isAnswerDue && !isAnswered) misses++
        isAnswerDue = false
        isAnswered = false
        liftedMs = null
    }

    fun onUp(x: Float, timeMs: Long) {
        val wasDragged = swipes.isDragged
        val turn = swipes.onUp(x, timeMs)
        if (!wasDragged) return
        liftedMs = timeMs
        isAnswerDue = hasPage(turn)
    }

    /** Not a swipe after all: a second finger, the system's own gesture, the wallpaper gone from the screen. */
    fun onCancel(timeMs: Long) = swipes.onCancel(timeMs)

    fun at(timeMs: Long): PageOffset =
        if (isSilent) {
            PageOffset(swipes.positionAt(timeMs) / SwipePages.LAST_PAGE, 1f / SwipePages.LAST_PAGE)
        } else {
            PageOffset(offset, if (step > 0) step else 1f)
        }

    /** The finger drags the pages, or they still go to where it left them for: neither is the launcher's word. */
    fun isMoving(timeMs: Long): Boolean = isSilent && (swipes.isDragged || swipes.isSettling(timeMs))

    /** The pages go on moving by themselves, each frame to a place of its own. */
    fun isSettling(timeMs: Long): Boolean = isSilent && swipes.isSettling(timeMs)

    /** Whether there is a page to turn to, by the offset: at an edge there is none, nor for a launcher with one page. */
    private fun hasPage(turn: Int): Boolean = when {
        step > 1 -> false
        turn > 0 -> offset < 1 - EDGE
        turn < 0 -> offset > EDGE
        else -> false
    }

    companion object {
        const val MAX_MISSES = 3

        /** How far the system has drawn the wallpaper away when the launcher shows something over its pages. */
        private const val AWAY_ZOOM = 0.2f

        /** A launcher may move the offset only once its page has settled. */
        private const val ANSWER_MS = 1000L
        private const val EDGE = 0.01f
    }
}
