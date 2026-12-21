package com.onthecrow.wallper.core.designsystem.component.suggest

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Which suggests were shown, at earlier starts too: each is shown once ever. */
interface SuggestMemory {
    suspend fun isShown(key: String): Boolean
    suspend fun markShown(key: String)
}

/**
 * The suggests that could be shown now, and the one that is: one at a time, each once ever ([memory]). Elements
 * offer theirs while they are on screen and it makes sense, and withdraw them when not. Of those offered the one
 * of the highest priority is shown, of equals the one offered first, once the screen has been still with it for
 * [settle]. When it goes, one that is offered already follows at once, [pause] later, which is only the time the
 * last takes to fade out; unless the user closed it by touching its element, which is about to do something:
 * then the screen settles again. None comes while a finger is on the screen ([setHeld]): after it lifts, the
 * screen settles first. A suggest counts as shown from the moment it comes, however it goes.
 *
 * No Compose here: tested on the JVM with virtual time.
 */
internal class SuggestQueue(
    private val memory: SuggestMemory,
    private val settle: Duration = SETTLE,
    private val pause: Duration = PAUSE,
) {
    /** Offered, by key with its priority, in the order they came. */
    private val offered = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val shown = MutableStateFlow<String?>(null)
    private val held = MutableStateFlow(false)

    /** The last one went with a touch on its element: the next one waits for the screen to settle. */
    private var settlesAgain = false

    /** What memory said of a key: asked once. */
    private val known = mutableMapOf<String, Boolean>()

    /** The key of the suggest on screen, null for none. */
    val current: StateFlow<String?> = shown.asStateFlow()

    fun offer(key: String, priority: Int) = offered.update { it + (key to priority) }

    /** Its element is gone, or it makes no sense any more: on screen, it goes too. */
    fun withdraw(key: String) {
        offered.update { it - key }
        shown.compareAndSet(key, null)
    }

    /**
     * The user closed the one on screen: by a touch beside it, or on its element ([byElement]), which takes the
     * touch and may change the screen with it.
     */
    fun dismiss(byElement: Boolean = false) {
        if (shown.value != null && byElement) settlesAgain = true
        shown.value = null
    }

    /** A finger is on the screen, or the last one left it. */
    fun setHeld(isHeld: Boolean) {
        held.value = isHeld
    }

    /** Shows what is offered, one after another, until cancelled. */
    suspend fun run() {
        // The one before has just gone: what is offered follows without waiting.
        var follows = false
        while (true) {
            if (!follows) {
                offered.first { next(it) != null }
                // The screen settles first; one of a higher priority that came meanwhile goes first.
                delay(settle)
            }
            follows = false
            // In the middle of a gesture nothing comes; after it the screen settles again.
            if (held.value) {
                held.first { !it }
                continue
            }
            val key = next(offered.value) ?: continue
            known[key] = true
            memory.markShown(key)
            // Withdrawn while memory was written: it counts as shown all the same, as one closed at once would.
            if (key !in offered.value) continue
            settlesAgain = false
            shown.value = key
            shown.first { it != key }
            delay(pause)
            follows = !settlesAgain
        }
    }

    private suspend fun next(offered: Map<String, Int>): String? =
        offered.entries.sortedByDescending { it.value }.firstOrNull { !isShown(it.key) }?.key

    private suspend fun isShown(key: String): Boolean = known.getOrPut(key) { memory.isShown(key) }

    private companion object {
        val SETTLE = 900.milliseconds
        /** As long as a suggest takes to fade out. */
        val PAUSE = 200.milliseconds
    }
}
