package com.onthecrow.wallper.core.engine.impl.engine

import kotlin.random.Random

/**
 * Which of a series' [count] slides comes after which: in their order, round the end, or, shuffled, in a
 * random one. Shuffled they come out of a bag: every slide once, in a random order, before any shows again, and
 * never the same slide twice in a row, also where one bag ends and the next begins.
 *
 * The schedule asks what comes next twice, first to prepare it and then to show it: [next] gives the same
 * answer until the series has moved on ([onShown]). Not thread-safe: the series' engine lives on one thread.
 */
internal class SlideOrder(
    private val count: Int,
    private val shuffle: Boolean,
    private val random: Random = Random.Default,
) {
    /** What is left of the bag, the next one first. */
    private val bag = ArrayDeque<Int>()

    /** What [next] said last, kept until it is shown. */
    private var planned: Int? = null

    init {
        require(count > 0) { "A series needs slides" }
    }

    /** The slide a series starts with: the first, or any, shuffled. */
    fun first(): Int = if (shuffle) draw(after = null, failed = emptySet()) ?: 0 else 0

    /**
     * The slide after [after] among those that haven't [failed]; [after] itself if it is the only one left,
     * null if none is.
     */
    fun next(after: Int, failed: Set<Int>): Int? {
        planned?.takeIf { it != after && it !in failed }?.let { return it }
        val next = if (shuffle) {
            draw(after, failed)
        } else {
            (1..count).map { (after + it) % count }.firstOrNull { it !in failed }
        }
        planned = next
        return next
    }

    /** [slide] is on screen: what comes next is asked anew. */
    fun onShown(slide: Int) {
        if (planned == slide) planned = null
    }

    /** The next one out of the bag that can be shown after [after], refilling the bag when it runs out. */
    private fun draw(after: Int?, failed: Set<Int>): Int? {
        val playable = (0 until count).filter { it !in failed }
        if (playable.isEmpty()) return null
        if (playable.size == 1) return playable.single()
        // Twice through at most: what is left of this bag, then a new one.
        repeat(2) {
            while (bag.isNotEmpty()) {
                val slide = bag.removeFirst()
                if (slide != after && slide !in failed) return slide
            }
            bag += playable.shuffled(random)
            // A new bag doesn't start with the slide the last one ended on.
            if (bag.first() == after) bag.addLast(bag.removeFirst())
        }
        return null
    }
}
