package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.model.ListEntry
import com.onthecrow.wallper.wallpapers.model.ListView
import com.onthecrow.wallper.wallpapers.model.SelectionDrag
import com.onthecrow.wallper.wallpapers.model.SelectionEdit
import com.onthecrow.wallper.wallpapers.model.selectionEdit
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.wallpapers.model.cards
import com.onthecrow.wallper.wallpapers.model.listEntries

internal data class WallpapersState(
    /** The grid's rows: each section's title and cards ([listEntries]). */
    val entries: List<ListEntry> = emptyList(),
    /** The order, the filter and the folded sections, as the titles' controls show them. */
    val view: ListView = ListView(),
    /**
     * Previews rendered so far, null for a built-in this device can't render. Kept apart from [items] so that
     * they survive list updates.
     */
    val builtInPreviews: Map<BuiltInWallpaper, String?> = emptyMap(),
    /** The series' pictures made so far, by group id; kept apart from [items] like [builtInPreviews]. */
    val seriesPictures: Map<Int, String> = emptyMap(),
    val error: String = "",
    /**
     * The wallpapers the user has selected, by id: held to select the first, then tapped or dragged over. While
     * there are any the list selects instead of setting a wallpaper, and the toolbar has their actions.
     */
    val selection: Set<Int> = emptySet(),
    /** The selection a finger is drawing now, null when none is. */
    val selectionDrag: SelectionDrag? = null,
    /** The wallpapers whose deletion waits for the user's confirmation. */
    val deleteCandidates: List<Int> = emptyList(),
    /** The «+» asks whether to add one wallpaper or a series. */
    val isAddDialogShown: Boolean = false,
    /** Whether Wallper is the phone's wallpaper, which the title writes itself for; null until known. */
    val isWallpaperSet: Boolean? = null,
    /** The catalog video that asks before it downloads. */
    val downloadNotice: CatalogWallpaper? = null,
    /** The catalog video whose download waits for the user to say whether to stop it. */
    val stopCandidate: String? = null,
    /** The media just picked doesn't fit on the phone, and by how much: the editor didn't open. */
    val spaceShort: StorageSpace? = null,
) : State {

    /** The cards the grid shows, in order. */
    val items: List<WallpaperItem> get() = entries.cards()

    val isSelecting: Boolean get() = selection.isNotEmpty()

    /** Something is over the list and asks the user: no time to tell them anything else. */
    val isAsking: Boolean
        get() = deleteCandidates.isNotEmpty() || isAddDialogShown || downloadNotice != null || stopCandidate != null ||
            spaceShort != null

    /** What can be selected, in the list's order: every wallpaper here, not the catalog's offers. */
    val selectable: List<Int> get() = items.filter { it.isDownloaded }.map { it.id }

    /** The selected wallpapers, in the list's order. */
    val selected: List<WallpaperItem> get() = items.filter { it.isDownloaded && it.id in selection }

    /** What the toolbar's pencil opens for the selection, null while it has nothing to. */
    val selectionEdit: SelectionEdit? get() = selectionEdit(selected)

    /** The selected wallpapers that can be deleted: the built-ins stay. */
    val deletable: List<Int> get() = selected.filter { it.builtIn == null }.map { it.id }

    val isAllSelected: Boolean get() = selection.containsAll(selectable)

    /**
     * What each series' picture is to be made of, by group id: its cover's pictures, once every built-in among
     * them has its preview (or is known to have none).
     */
    fun seriesCovers(): Map<Int, List<String?>> = items
        .filter { item -> item.isGroup && item.cover.all { it.builtIn == null || it.builtIn in builtInPreviews } }
        .associate { group -> group.id to group.cover.map { it.picturePath } }
}
