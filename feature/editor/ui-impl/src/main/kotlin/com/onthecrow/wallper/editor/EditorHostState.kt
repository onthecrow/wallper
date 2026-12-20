package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.core.mvi.State

/**
 * What the editor itself holds, above its pages: the list beside them, what it asks before leaving or saving
 * several wallpapers, and the save of all of them. The wallpapers are the pages'.
 */
internal data class EditorHostState(
    /** The list of the wallpapers is on screen, beside the page moved aside. */
    val isListOpen: Boolean = false,
    /** What the editor asks before it goes on, null when nothing. */
    val question: HostQuestion? = null,
    /** Every page is being saved, one after another; the screen runs it. */
    val isSaving: Boolean = false,
    /** Counts the saves, so that one started again is another run. */
    val saveRun: Int = 0,
    /** The editor is done, saved, left or with nothing in it: the ViewModel closes it. */
    val isClosed: Boolean = false,
) : State

internal sealed interface HostQuestion {
    /** Leave without saving what was changed? */
    data object Discard : HostQuestion

    /** Save all [count] that were changed? */
    data class SaveAll(val count: Int) : HostQuestion
}

internal sealed interface EditorHostEvent : Event {
    /** A page's list button: the list comes beside the page, or goes. */
    data object OnListClick : EditorHostEvent
    /** Back, a tap beside the list, or a wallpaper picked in it: it goes. */
    data object OnListClose : EditorHostEvent
    /** Back or a page's arrow: out, without saving. Where that loses something of several wallpapers ([asks]) it asks first. */
    data class OnCloseClick(val asks: Boolean) : EditorHostEvent
    data object OnDiscardConfirm : EditorHostEvent
    /** A page's Save: the [count] wallpapers that have anything to save. With several it asks first; with none it only leaves. */
    data class OnSaveClick(val count: Int) : EditorHostEvent
    data object OnSaveConfirm : EditorHostEvent
    data object OnQuestionDismiss : EditorHostEvent

    // Internal events
    /** The run over the pages ended: all [saved], or a page stopped it. */
    data class OnSaveEnded(val saved: Boolean) : EditorHostEvent
    /** No page has a wallpaper left: all were saved, taken out or couldn't be opened. */
    data object OnEmptied : EditorHostEvent
}
