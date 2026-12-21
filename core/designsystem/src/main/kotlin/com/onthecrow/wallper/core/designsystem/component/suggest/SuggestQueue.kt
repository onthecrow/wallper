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
 * [settle]; when it goes, the next one comes after [pause]. A suggest counts as shown from the moment it comes,
 * however it goes.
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

    /** The user closed the one on screen. */
    fun dismiss() {
        shown.value = null
    }

    /** Shows what is offered, one after another, until cancelled. */
    suspend fun run() {
        while (true) {
            offered.first { next(it) != null }
            // The screen settles first; one of a higher priority that came meanwhile goes first.
            delay(settle)
            val key = next(offered.value) ?: continue
            known[key] = true
            memory.markShown(key)
            // Withdrawn while memory was written: it counts as shown all the same, as one closed at once would.
            if (key !in offered.value) continue
            shown.value = key
            shown.first { it != key }
            delay(pause)
        }
    }

    private suspend fun next(offered: Map<String, Int>): String? =
        offered.entries.sortedByDescending { it.value }.firstOrNull { !isShown(it.key) }?.key

    private suspend fun isShown(key: String): Boolean = known.getOrPut(key) { memory.isShown(key) }

    private companion object {
        val SETTLE = 900.milliseconds
        val PAUSE = 500.milliseconds
    }
}
