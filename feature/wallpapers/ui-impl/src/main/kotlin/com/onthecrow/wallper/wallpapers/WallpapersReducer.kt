package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.core.mvi.Reducer
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.model.SelectionDrag
import com.onthecrow.wallper.wallpapers.model.selectionRange
import com.onthecrow.wallper.wallpapers.model.withCardPreviews
import javax.inject.Inject

internal class WallpapersReducer @Inject constructor() : Reducer<WallpapersState, WallpapersEvent> {
    override suspend fun reduce(state: WallpapersState, event: WallpapersEvent): WallpapersState =
        when (event) {
            is WallpapersEvent.OnWallpapersChanged -> state.copy(
                entries = event.entries.withCardPreviews(state.builtInPreviews, state.seriesPictures),
                view = event.view,
                // What left the list (deleted, or folded away with its section) is no longer selected.
                selection = state.selection.intersect(event.selectableIds),
                selectionDrag = state.selectionDrag?.takeIf { it.anchor in event.selectableIds },
                deleteCandidates = state.deleteCandidates.filter { it in event.selectableIds },
                // A download that ended meanwhile has nothing left to stop.
                stopCandidate = state.stopCandidate?.takeIf { id -> event.items.any { it.catalogId == id && it.isDownloading } },
            )
            is WallpapersEvent.OnCatalogClick ->
                if (event.item.isDownloading) state.copy(stopCandidate = event.item.catalogId) else state
            is WallpapersEvent.OnDownloadNoticeDue -> state.copy(downloadNotice = event.wallpaper)
            is WallpapersEvent.OnDownloadConfirm,
            WallpapersEvent.OnDownloadDismiss -> state.copy(downloadNotice = null)
            is WallpapersEvent.OnStopDownloadConfirm,
            WallpapersEvent.OnStopDownloadDismiss -> state.copy(stopCandidate = null)
            is WallpapersEvent.OnSpaceShort -> state.copy(spaceShort = event.space)
            WallpapersEvent.OnSpaceShortDismiss -> state.copy(spaceShort = null)
            is WallpapersEvent.OnWallpapersLoadFailed -> state.copy(error = event.message)
            is WallpapersEvent.OnWallpaperChecked -> state.copy(isWallpaperSet = event.isSet)
            is WallpapersEvent.OnSelectionStart -> if (event.id in state.selectable) {
                state.copy(selection = state.selection + event.id, selectionDrag = SelectionDrag(event.id, state.selection))
            } else {
                state
            }
            is WallpapersEvent.OnSelectionDrag -> state.selectionDrag?.let { drag ->
                state.copy(selection = drag.base + selectionRange(state.selectable, drag.anchor, event.id))
            } ?: state
            WallpapersEvent.OnSelectionDragEnd -> state.copy(selectionDrag = null)
            is WallpapersEvent.OnSelectionToggle -> when (event.id) {
                in state.selection -> state.copy(selection = state.selection - event.id)
                in state.selectable -> state.copy(selection = state.selection + event.id)
                else -> state
            }
            WallpapersEvent.OnSelectAllClick -> state.copy(selection = state.selectable.toSet())
            WallpapersEvent.OnSelectionClear -> state.copy(selection = emptySet(), selectionDrag = null)
            // The selection waits under the editor as it is: back there, it is what it was.
            is WallpapersEvent.OnSelectionEditClick -> state.copy(selectionDrag = null)
            is WallpapersEvent.OnSelectionDeleteClick -> state.copy(deleteCandidates = event.ids)
            is WallpapersEvent.OnDeleteConfirm ->
                state.copy(deleteCandidates = emptyList(), selection = emptySet(), selectionDrag = null)
            WallpapersEvent.OnDeleteDismiss -> state.copy(deleteCandidates = emptyList())
            WallpapersEvent.OnAddClick,
            WallpapersEvent.OnNoneOfMineClick -> state.copy(isAddDialogShown = true)
            WallpapersEvent.OnAddDismiss,
            WallpapersEvent.OnAddMediaClick,
            WallpapersEvent.OnAddSeriesClick -> state.copy(isAddDialogShown = false)
            is WallpapersEvent.OnBuiltInPreviewLoaded -> {
                val previews = state.builtInPreviews + (event.wallpaper to event.path)
                state.copy(entries = state.entries.withCardPreviews(previews, state.seriesPictures), builtInPreviews = previews)
            }
            is WallpapersEvent.OnSeriesPictureMade -> {
                val pictures = state.seriesPictures + (event.groupId to event.path)
                state.copy(entries = state.entries.withCardPreviews(state.builtInPreviews, pictures), seriesPictures = pictures)
            }
            else -> state
        }
}
