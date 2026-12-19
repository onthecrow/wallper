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
    fun `one wallpaper is left at once, several after the editor asked`() = runTest {
        assertTrue(EditorHostState().on(EditorHostEvent.OnCloseClick(isBatch = false)).isClosed)

        val asked = EditorHostState().on(EditorHostEvent.OnCloseClick(isBatch = true))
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
    fun `a save under way isn't started again, nor left`() = runTest {
        val saving = EditorHostState().on(EditorHostEvent.OnSaveClick(count = 1))

        assertSame(saving, saving.on(EditorHostEvent.OnSaveClick(count = 1)))
        assertSame(saving, saving.on(EditorHostEvent.OnCloseClick(isBatch = true)))
        assertFalse(EditorHostState().on(EditorHostEvent.OnSaveClick(count = 0)).isSaving)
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
