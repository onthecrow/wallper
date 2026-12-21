package com.onthecrow.wallper.editor

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorHostReducerTest {

    private val reducer = EditorHostReducer()

    private suspend fun EditorHostState.on(vararg events: EditorHostEvent): EditorHostState =
        events.fold(this) { state, event -> reducer.reduce(state, event) }

    @Test
    fun `the list opens and closes`() = runTest {
        val open = EditorHostState().on(EditorHostEvent.OnListClick)

        assertTrue(open.isListOpen)
        assertFalse(open.on(EditorHostEvent.OnListClick).isListOpen)
        assertFalse(open.on(EditorHostEvent.OnListClose).isListOpen)
    }

    @Test
    fun `the editor is left at once, or after it asked where changes would be lost`() = runTest {
        assertTrue(EditorHostState().on(EditorHostEvent.OnCloseClick(asks = false)).isClosed)

        val asked = EditorHostState().on(EditorHostEvent.OnCloseClick(asks = true))
        assertEquals(HostQuestion.Discard, asked.question)
        assertFalse(asked.isClosed)
        assertFalse(asked.on(EditorHostEvent.OnQuestionDismiss).isClosed)
        assertTrue(asked.on(EditorHostEvent.OnDiscardConfirm).isClosed)
    }

    @Test
    fun `one wallpaper is saved at once, several after the editor said how many`() = runTest {
        val one = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 1))
        assertTrue(one.isSaving)
        assertEquals(1, one.saveRun)

        val asked = EditorHostState(isListOpen = true).on(EditorHostEvent.OnSaveClick(count = 3))
        assertEquals(HostQuestion.SaveAll(3), asked.question)
        assertFalse(asked.isSaving)
        assertFalse(asked.on(EditorHostEvent.OnQuestionDismiss).isSaving)

        val saving = asked.on(EditorHostEvent.OnSaveConfirm)
        assertNull(saving.question)
        assertTrue(saving.isSaving)
        assertFalse(saving.isListOpen)
    }

    @Test
    fun `of several, only the one on screen can be saved, and the editor stays with the others`() = runTest {
        val asked = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 3, current = "media:1"))
        assertEquals(HostQuestion.SaveAll(3, current = "media:1"), asked.question)

        val saving = asked.on(EditorHostEvent.OnSaveCurrentConfirm)
        assertNull(saving.question)
        assertTrue(saving.isSaving)
        assertEquals("media:1", saving.saveOnly)

        val saved = saving.on(EditorHostEvent.OnSaveEnded(saved = true))
        assertFalse(saved.isClosed)
        assertFalse(saved.isSaving)
        assertNull(saved.saveOnly)

        // All of them is still all of them.
        val all = asked.on(EditorHostEvent.OnSaveConfirm)
        assertNull(all.saveOnly)
        assertTrue(all.on(EditorHostEvent.OnSaveEnded(saved = true)).isClosed)

        // The one on screen has nothing to save: there is no such choice.
        val others = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 2))
        assertFalse(others.on(EditorHostEvent.OnSaveCurrentConfirm).isSaving)
    }

    @Test
    fun `with nothing changed Save only leaves`() = runTest {
        val left = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 0))

        assertTrue(left.isClosed)
        assertFalse(left.isSaving)
        assertNull(left.question)
    }

    @Test
    fun `a save under way isn't started again, nor left`() = runTest {
        val saving = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 1))

        assertSame(saving, saving.on(EditorHostEvent.OnSaveClick(count = 1)))
        assertSame(saving, saving.on(EditorHostEvent.OnCloseClick(asks = true)))
    }

    @Test
    fun `the editor closes once everything is saved, and stays when a page stopped the save`() = runTest {
        val saving = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 1))

        assertTrue(saving.on(EditorHostEvent.OnSaveEnded(saved = true)).isClosed)

        val stopped = saving.on(EditorHostEvent.OnSaveEnded(saved = false))
        assertFalse(stopped.isClosed)
        assertFalse(stopped.isSaving)
        // The next one is another run.
        assertEquals(2, stopped.on(EditorHostEvent.OnSaveClick(count = 1)).saveRun)
    }

    @Test
    fun `with no wallpaper left the editor closes, but a save says its own end`() = runTest {
        assertTrue(EditorHostState().on(EditorHostEvent.OnEmptied).isClosed)

        val saving = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 1))
        assertFalse(saving.on(EditorHostEvent.OnEmptied).isClosed)
    }
}
