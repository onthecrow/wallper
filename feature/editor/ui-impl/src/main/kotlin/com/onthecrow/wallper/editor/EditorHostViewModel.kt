package com.onthecrow.wallper.editor

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import javax.inject.Inject

/** The editor above its pages. It only closes the screen: the pages' ViewModels do their own work. */
@HiltViewModel
internal class EditorHostViewModel @Inject constructor(
    reducer: EditorHostReducer,
    private val navigator: Navigator,
) : BaseViewModel<EditorHostEvent, EditorHostState, EditorHostReducer>(EditorHostState(), reducer) {

    init {
        // The reducer decides when the editor is done: saved, left, or with nothing in it to edit.
        state.map { it.isClosed }.distinctUntilChanged().filter { it }.take(1)
            .onEach { navigator.navigateBack() }
            .launchIn(viewModelScope)
    }
}
