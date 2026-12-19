package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.core.mvi.Reducer
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.model.withCardPreviews
import javax.inject.Inject

internal class WallpapersReducer @Inject constructor() : Reducer<WallpapersState, WallpapersEvent> {
    override suspend fun reduce(state: WallpapersState, event: WallpapersEvent): WallpapersState =
        when (event) {
            is WallpapersEvent.OnWallpapersChanged -> state.copy(
                entries = event.entries.withCardPreviews(state.builtInPreviews, state.seriesPictures),
                view = event.view,
                offersSeries = event.seriesCandidates >= Wallpaper.Group.MIN_MEMBERS,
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
            is WallpapersEvent.OnDeleteClick -> state.copy(deleteCandidate = event.id)
            is WallpapersEvent.OnDeleteConfirm,
            WallpapersEvent.OnDeleteDismiss -> state.copy(deleteCandidate = null)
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
