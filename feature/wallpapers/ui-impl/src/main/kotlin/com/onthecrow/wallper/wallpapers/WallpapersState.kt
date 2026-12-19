package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.model.ListEntry
import com.onthecrow.wallper.wallpapers.model.ListView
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
    /** The wallpaper whose deletion waits for the user's confirmation. */
    val deleteCandidate: Int? = null,
    /** The «+» asks whether to add one wallpaper or a series. */
    val isAddDialogShown: Boolean = false,
    /** There are enough wallpapers for a series ([Wallpaper.Group.MIN_MEMBERS]): the «+» offers one. */
    val offersSeries: Boolean = false,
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

    /**
     * What each series' picture is to be made of, by group id: its cover's pictures, once every built-in among
     * them has its preview (or is known to have none).
     */
    fun seriesCovers(): Map<Int, List<String?>> = items
        .filter { item -> item.isGroup && item.cover.all { it.builtIn == null || it.builtIn in builtInPreviews } }
        .associate { group -> group.id to group.cover.map { it.picturePath } }
}
