package com.onthecrow.wallper.wallpapers.model

import com.onthecrow.wallper.core.model.BuiltInWallpaper

/**
 * A selection being drawn with a finger held down: from the card it was pressed on ([anchor]) to the one the
 * finger is over now, added to what was selected before ([base]). Moving back takes the cards it left out again.
 */
internal data class SelectionDrag(val anchor: Int, val base: Set<Int>)

/**
 * Every id of [order] from [from] to [to], both included, whichever comes first: a finger dragged along a row
 * takes the row, dragged down to another row everything in between, as the list reads. Only [from] if [to]
 * isn't in the list; nothing if [from] isn't.
 */
internal fun selectionRange(order: List<Int>, from: Int, to: Int): Set<Int> {
    val start = order.indexOf(from)
    if (start < 0) return emptySet()
    val end = order.indexOf(to).takeIf { it >= 0 } ?: start
    return order.subList(minOf(start, end), maxOf(start, end) + 1).toSet()
}

/** What the toolbar's pencil opens for the selected wallpapers. */
internal sealed interface SelectionEdit {
    /** A built-in alone: its settings. */
    data class BuiltInSettings(val wallpaper: BuiltInWallpaper) : SelectionEdit

    /** A series alone: its members. */
    data class Group(val id: Int) : SelectionEdit

    /** The editor with these wallpapers, one or several, in the list's order. */
    data class Media(val ids: List<Int>) : SelectionEdit
}

/**
 * What [selected] open to be edited, null for nothing. One alone opens what is its own: a built-in's settings, a
 * series' members, the editor; an optimised video keeps no original and has nothing. Several open the editor
 * together, those of them that it can open: the series, the built-ins and the optimised videos among them are
 * left out.
 */
internal fun selectionEdit(selected: List<WallpaperItem>): SelectionEdit? {
    val single = selected.singleOrNull()
    val builtIn = single?.builtIn
    return when {
        builtIn != null -> SelectionEdit.BuiltInSettings(builtIn)
        single?.isGroup == true -> SelectionEdit.Group(single.id)
        else -> selected.filter { it.isEditableMedia }.map { it.id }.takeIf { it.isNotEmpty() }?.let(SelectionEdit::Media)
    }
}

/** The user's media that keeps its original: what the editor opens. */
private val WallpaperItem.isEditableMedia: Boolean
    get() = isDownloaded && builtIn == null && !isGroup && !isOptimised
