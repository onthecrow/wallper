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

    /**
     * The editor with these wallpapers, in the list's order: the user's media, one or several, and with several,
     * the series ([seriesIds]) and the built-ins ([builtIns], by their keys) among them too.
     */
    data class Editor(
        val ids: List<Int>,
        val seriesIds: Set<Int> = emptySet(),
        val builtIns: Map<Int, String> = emptyMap(),
    ) : SelectionEdit
}

/**
 * What [selected] open to be edited, null for nothing: every one of them that can be edited, which an optimised
 * video can't, keeping no original. One alone opens what is its own: a built-in's settings, a series' members,
 * the editor; several open the editor together, whatever they are.
 */
internal fun selectionEdit(selected: List<WallpaperItem>): SelectionEdit? {
    val editable = selected.filter { it.isEditableMedia || it.isGroup || it.builtIn != null }
    val single = editable.singleOrNull()
    val builtIn = single?.builtIn
    return when {
        editable.isEmpty() -> null
        builtIn != null -> SelectionEdit.BuiltInSettings(builtIn)
        single?.isGroup == true -> SelectionEdit.Group(single.id)
        else -> SelectionEdit.Editor(
            ids = editable.map { it.id },
            seriesIds = editable.filter { it.isGroup }.map { it.id }.toSet(),
            builtIns = editable.mapNotNull { item -> item.builtIn?.let { item.id to it.key } }.toMap(),
        )
    }
}

/** The user's media that keeps its original: what the editor opens. */
private val WallpaperItem.isEditableMedia: Boolean
    get() = isDownloaded && builtIn == null && !isGroup && !isOptimised
