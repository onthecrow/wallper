package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListGrouping
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.model.ListEntry
import com.onthecrow.wallper.wallpapers.model.ListSection
import com.onthecrow.wallper.wallpapers.model.ListView
import com.onthecrow.wallper.wallpapers.model.SelectionEdit
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.wallpapers.model.cards

internal sealed interface WallpapersEvent : Event {
    // User actions
    /** A tap while nothing is selected: it becomes the wallpaper. */
    data class OnWallpaperClick(val id: Int) : WallpapersEvent
    /** A card held: it is selected, and the finger may go on over others ([OnSelectionDrag]). */
    data class OnSelectionStart(val id: Int) : WallpapersEvent
    /** The finger that started a selection is over card [id] now: everything from the first to it is selected. */
    data class OnSelectionDrag(val id: Int) : WallpapersEvent
    data object OnSelectionDragEnd : WallpapersEvent
    /** A tap while some are selected: in or out of the selection. */
    data class OnSelectionToggle(val id: Int) : WallpapersEvent
    data object OnSelectAllClick : WallpapersEvent
    /** The toolbar's cross, or back: nothing is selected. */
    data object OnSelectionClear : WallpapersEvent
    /** The toolbar's pencil, with what it opens for the selection as the screen showed it. */
    data class OnSelectionEditClick(val edit: SelectionEdit) : WallpapersEvent
    /** The «+»: asks what to add. */
    data object OnAddClick : WallpapersEvent
    data object OnAddDismiss : WallpapersEvent
    /** One wallpaper from the gallery: the screen opens the picker. */
    data object OnAddMediaClick : WallpapersEvent
    data object OnAddSeriesClick : WallpapersEvent
    /** The toolbar's bin, with the selected wallpapers it deletes. Asks first: their files go with them. */
    data class OnSelectionDeleteClick(val ids: List<Int>) : WallpapersEvent
    data class OnDeleteConfirm(val ids: List<Int>) : WallpapersEvent
    data object OnDeleteDismiss : WallpapersEvent
    /** One media or several from the gallery: the editor opens with those it can. */
    data class OnMediaPicked(val uris: List<String>) : WallpapersEvent
    data object OnSpaceShortDismiss : WallpapersEvent
    data object OnSettingsClick : WallpapersEvent
    /**
     * A catalog video not here yet: asks whether to stop its download, or downloads it (asking first unless
     * the user said not to). [screenAspectRatio] (width / height) is its crop's.
     */
    data class OnCatalogClick(val item: WallpaperItem, val screenAspectRatio: Float) : WallpapersEvent
    data class OnDownloadConfirm(
        val wallpaper: CatalogWallpaper,
        val dontShowAgain: Boolean,
        val screenAspectRatio: Float,
    ) : WallpapersEvent
    data object OnDownloadDismiss : WallpapersEvent
    data class OnStopDownloadConfirm(val catalogId: String) : WallpapersEvent
    data object OnStopDownloadDismiss : WallpapersEvent
    /** Back from the system's wallpaper picker, or from anywhere else the phone's wallpaper could have changed. */
    data object OnResume : WallpapersEvent
    /** A section's title: folds it away, or brings it back. */
    data class OnSectionClick(val section: ListSection) : WallpapersEvent
    /** The bar's menu ([com.onthecrow.wallper.wallpapers.view.ListViewMenu]): which sections, or one list. */
    data class OnGroupingPick(val grouping: MainListGrouping) : WallpapersEvent
    data class OnSortPick(val sort: MainListSort) : WallpapersEvent
    data class OnFilterPick(val filter: CollectionFilter) : WallpapersEvent
    /** The card that stands for none of the user's own: as the «+». */
    data object OnNoneOfMineClick : WallpapersEvent

    // Internal events
    /** The grid's rows for [view]. */
    data class OnWallpapersChanged(
        val entries: List<ListEntry>,
        val view: ListView = ListView(),
    ) : WallpapersEvent {
        val items: List<WallpaperItem> get() = entries.cards()

        /** The ids of the wallpapers that can be selected. */
        val selectableIds: Set<Int> get() = items.filter { it.isDownloaded }.mapTo(HashSet()) { it.id }
    }
    data class OnWallpapersLoadFailed(val message: String) : WallpapersEvent
    /** [path] is null for a built-in this device can't render: none will come. */
    data class OnBuiltInPreviewLoaded(val wallpaper: BuiltInWallpaper, val path: String?) : WallpapersEvent
    data class OnSeriesPictureMade(val groupId: Int, val path: String) : WallpapersEvent
    data class OnWallpaperChecked(val isSet: Boolean) : WallpapersEvent
    /** The video asks before it downloads. */
    data class OnDownloadNoticeDue(val wallpaper: CatalogWallpaper) : WallpapersEvent

    /** The picked media needs more room than the phone has: the editor doesn't open. */
    data class OnSpaceShort(val space: StorageSpace) : WallpapersEvent

    // One-off effects, handled by the screen
    data object OnUnsupportedMediaPicked : WallpapersEvent
    /** A download started: the screen asks for notifications, which show it while the app is away. */
    data object OnDownloadStarted : WallpapersEvent
    /** The phone is offline: the download starts once it is online. */
    data object OnDownloadWaitsForNetwork : WallpapersEvent
    data class OnDownloadFailed(val error: CatalogDownloadError) : WallpapersEvent
}
