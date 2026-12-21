package com.onthecrow.wallper.core.designsystem.component.suggest

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class SuggestQueueTest {

    private val shown = mutableSetOf<String>()
    private val memory = object : SuggestMemory {
        override suspend fun isShown(key: String) = key in shown
        override suspend fun markShown(key: String) {
            shown += key
        }
    }
    private val settle = 900.milliseconds
    private val pause = 200.milliseconds

    private fun TestScope.queue(): SuggestQueue =
        SuggestQueue(memory, settle, pause).also { backgroundScope.launch { it.run() } }

    @Test
    fun `a suggest comes once the screen has settled, and counts as shown from then`() = runTest {
        val queue = queue()
        queue.offer("a", priority = 0)

        advanceTimeBy(settle - 1.milliseconds)
        assertNull(queue.current.value)
        assertEquals(emptySet(), shown)

        advanceTimeBy(2.milliseconds)
        assertEquals("a", queue.current.value)
        assertEquals(setOf("a"), shown)
    }

    @Test
    fun `one at a time, the highest priority first, the next as soon as the last has faded`() = runTest {
        val queue = queue()
        queue.offer("low", priority = 0)
        queue.offer("first", priority = 5)
        queue.offer("second", priority = 5)
        advanceTimeBy(settle + 1.milliseconds)
        assertEquals("first", queue.current.value)

        // Nothing else comes while it is there.
        advanceTimeBy(settle * 5)
        assertEquals("first", queue.current.value)

        queue.dismiss()
        runCurrent()
        assertNull(queue.current.value)
        advanceTimeBy(pause - 1.milliseconds)
        assertNull(queue.current.value)
        advanceTimeBy(2.milliseconds)
        assertEquals("second", queue.current.value)

        queue.dismiss()
        advanceTimeBy(pause + 1.milliseconds)
        assertEquals("low", queue.current.value)
    }

    @Test
    fun `after a touch on its element the screen settles before the next one`() = runTest {
        val queue = queue()
        queue.offer("first", priority = 1)
        queue.offer("second", priority = 0)
        advanceTimeBy(settle + 1.milliseconds)

        // The element took the touch: it may be changing the screen.
        queue.dismiss(byElement = true)
        advanceTimeBy(pause + settle - 1.milliseconds)
        assertNull(queue.current.value)
        advanceTimeBy(2.milliseconds)
        assertEquals("second", queue.current.value)
    }

    @Test
    fun `nothing comes while a finger is on the screen, and after it the screen settles`() = runTest {
        val queue = queue()
        queue.setHeld(true)
        queue.offer("a", priority = 0)
        advanceTimeBy(settle * 5)
        assertNull(queue.current.value)
        assertEquals(emptySet(), shown)

        queue.setHeld(false)
        advanceTimeBy(settle - 1.milliseconds)
        assertNull(queue.current.value)
        advanceTimeBy(2.milliseconds)
        assertEquals("a", queue.current.value)

        // Nor one that would follow at once.
        queue.offer("b", priority = 0)
        queue.setHeld(true)
        queue.dismiss()
        advanceTimeBy(pause * 5)
        assertNull(queue.current.value)
        queue.setHeld(false)
        advanceTimeBy(settle + 1.milliseconds)
        assertEquals("b", queue.current.value)
    }

    @Test
    fun `one of a higher priority that comes while the screen settles goes first`() = runTest {
        val queue = queue()
        queue.offer("low", priority = 0)
        advanceTimeBy(settle / 2)
        queue.offer("high", priority = 1)
        advanceTimeBy(settle)

        assertEquals("high", queue.current.value)
        assertEquals(setOf("high"), shown)
    }

    @Test
    fun `a suggest is shown once ever`() = runTest {
        shown += "seen"
        val queue = queue()
        queue.offer("seen", priority = 9)
        queue.offer("new", priority = 0)
        advanceTimeBy(settle + 1.milliseconds)
        assertEquals("new", queue.current.value)

        // Closed, and offered again by its element: not twice.
        queue.dismiss()
        queue.withdraw("new")
        queue.offer("new", priority = 0)
        advanceTimeBy((pause + settle) * 3)
        assertNull(queue.current.value)
    }

    @Test
    fun `withdrawn, a suggest leaves the screen, and one withdrawn before it came isn't spent`() = runTest {
        val queue = queue()
        queue.offer("a", priority = 0)
        advanceTimeBy(settle / 2)
        queue.withdraw("a")
        advanceTimeBy(settle * 2)
        assertNull(queue.current.value)
        assertEquals(emptySet(), shown)

        queue.offer("a", priority = 0)
        advanceTimeBy(settle + 1.milliseconds)
        assertEquals("a", queue.current.value)

        queue.withdraw("a")
        assertNull(queue.current.value)
    }
}
