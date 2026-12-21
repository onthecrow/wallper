package com.onthecrow.wallper.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier

/**
 * What a feature gives the editor: the pages for the wallpapers of an [EditorDestination] that are its own to
 * edit. Bound with `@IntoSet`; the editor knows no kind of wallpaper by name.
 */
interface EditorPageProvider {

    /**
     * The pages for what of [destination] is this feature's, none if nothing is. Called for as long as the
     * editor is on screen, whichever page shows: what a page keeps (its ViewModel, what it remembers) lives as
     * long as the editor does.
     */
    @Composable
    fun rememberPages(destination: EditorDestination, host: EditorHost): List<EditorPage>
}

/**
 * A screen of the editor: what a feature edits its wallpapers on, one wallpaper or several of a kind (the
 * media, which are set and exported together). The editor lists the wallpapers of all its pages
 * ([entries]), shows the page of the one picked and saves them all at once.
 *
 * Everything here is read in composition, and changes with the page's state.
 */
@Stable
interface EditorPage {

    /** Its wallpapers as the editor lists them; empty once none is left, and the page goes. */
    val entries: List<EditorEntry>

    /** The entry its [Content] shows; null when it has none. */
    val currentKey: String? get() = entries.firstOrNull()?.key

    /** Nothing waits to be loaded and what is here can be saved. The editor saves only when all its pages can. */
    val canSave: Boolean

    /** Opens the picker for more wallpapers to edit with these; null where none can be added. */
    val onAddClick: (() -> Unit)? get() = null

    /** The editor shows the entry with [key]: the page's content is that one's from now on. */
    fun show(key: String) = Unit

    /** The entry with [key] leaves the editor, unsaved. */
    fun remove(key: String)

    /**
     * Saves its wallpapers, or of them [only] the entry with that key, while it is on screen: what it asks or
     * shows meanwhile is part of [Content]. False if not all of them were saved (it failed, or the user stopped
     * it): the editor stays, and what was saved is no longer among [entries].
     */
    suspend fun save(only: String? = null): Boolean

    /** The screen itself, with the bar and the save row every page has ([EditorHost]). */
    @Composable
    fun Content(modifier: Modifier)
}

/** A wallpaper in the editor's list. */
data class EditorEntry(
    /** Unique among the editor's entries, and the same for as long as the wallpaper is in it. */
    val key: String,
    /** The saved wallpaper it is; null for one being made. The editor lists saved ones in the order it was given. */
    val wallpaperId: Int? = null,
    /** A picture of it, a file's path; null while there is none. */
    val picturePath: String? = null,
    /** False while it is being read: the card says so. */
    val isReady: Boolean = true,
    /** What kind it is, as the main list's cards say it; null for nothing. */
    val label: String? = null,
    /** The label is outlined, not filled: the main list's «Optimised». */
    val isLabelOutlined: Boolean = false,
    /** Something of it was changed here and isn't saved. */
    val isEdited: Boolean = false,
)

/**
 * The editor as its pages see it. A page puts the list's button at the end of its bar while there is a list,
 * and sends its back and its save here: with several wallpapers open they concern them all.
 */
@Stable
interface EditorHost {

    /** Several wallpapers are open: leaving and saving are the editor's, not the page's. */
    val isBatch: Boolean

    /** There is a list to open: several wallpapers, or new ones, to which more can be added there. */
    val hasList: Boolean

    /** Every page can be saved, and no save is under way. */
    val canSave: Boolean

    /** Where the entry on screen is in the list, from 1, and how many there are. */
    val position: Int
    val total: Int

    /** The list is on screen, beside the page moved aside: nothing on the page plays meanwhile. */
    val isListOpen: Boolean

    fun onListClick()

    /** Save: every page's wallpapers, the one on screen included. */
    fun onSaveClick()

    /** Back or the bar's arrow, once the page has nothing of its own to close first. */
    fun onCloseClick()
}
