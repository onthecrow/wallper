package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.mvi.Reducer
import javax.inject.Inject

internal class EditorHostReducer @Inject constructor() : Reducer<EditorHostState, EditorHostEvent> {
    override suspend fun reduce(state: EditorHostState, event: EditorHostEvent): EditorHostState =
        when (event) {
            EditorHostEvent.OnListClick -> state.copy(isListOpen = !state.isListOpen)
            EditorHostEvent.OnListClose -> state.copy(isListOpen = false)
            is EditorHostEvent.OnCloseClick -> when {
                // A save under way ends first: its page has the way to stop it.
                state.isSaving -> state
                event.asks -> state.copy(question = HostQuestion.Discard)
                else -> state.copy(isClosed = true)
            }
            EditorHostEvent.OnDiscardConfirm -> state.copy(question = null, isClosed = true)
            is EditorHostEvent.OnSaveClick -> when {
                state.isSaving -> state
                // Nothing was changed: as saved as it gets.
                event.count < 1 -> state.copy(isClosed = true)
                event.count > 1 -> state.copy(question = HostQuestion.SaveAll(event.count, event.current))
                else -> state.startSave(only = null)
            }
            EditorHostEvent.OnSaveConfirm -> when (state.question) {
                is HostQuestion.SaveAll if !state.isSaving -> state.startSave(only = null)
                else -> state.copy(question = null)
            }
            EditorHostEvent.OnSaveCurrentConfirm -> when (val question = state.question) {
                is HostQuestion.SaveAll if !state.isSaving && question.current != null -> state.startSave(only = question.current)
                else -> state.copy(question = null)
            }
            EditorHostEvent.OnQuestionDismiss -> state.copy(question = null)
            // After one wallpaper alone the editor stays, with the others.
            is EditorHostEvent.OnSaveEnded -> state.copy(
                isSaving = false,
                saveOnly = null,
                isClosed = state.isClosed || (event.saved && state.saveOnly == null),
            )
            // While a save runs its end says how it went: the pages empty as their wallpapers are saved.
            EditorHostEvent.OnEmptied -> if (state.isSaving) state else state.copy(isClosed = true)
        }

    private fun EditorHostState.startSave(only: String?) =
        copy(question = null, isListOpen = false, isSaving = true, saveOnly = only, saveRun = saveRun + 1)
}
