package com.onthecrow.wallper.wallpapers

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.engine.BuiltInPreviews
import com.onthecrow.wallper.core.engine.LiveWallpaperController
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.editor.domain.CheckStorageSpaceUseCase
import com.onthecrow.wallper.editor.domain.IsMediaSupportedUseCase
import com.onthecrow.wallper.series.WallpaperGroupDestination
import com.onthecrow.wallper.settings.SettingsDestination
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.wallpapers.domain.ActivateWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.CancelCatalogDownloadUseCase
import com.onthecrow.wallper.wallpapers.domain.CatalogNoticeMemory
import com.onthecrow.wallper.wallpapers.domain.DownloadCatalogWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveCatalogUseCase
import com.onthecrow.wallper.wallpapers.domain.ResumeCatalogDownloadsUseCase
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import com.onthecrow.wallper.wallpapers.domain.DeleteWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.MakeSeriesPictureUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpapersUseCase
import com.onthecrow.wallper.wallpapers.mapper.toItem
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.wallpapers.model.ListSection
import com.onthecrow.wallper.wallpapers.model.SelectionEdit
import com.onthecrow.wallper.wallpapers.model.listEntries
import com.onthecrow.wallper.wallpapers.model.listView
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class WallpapersViewModel @Inject constructor(
    reducer: WallpapersReducer,
    observeWallpapersUseCase: ObserveWallpapersUseCase,
    observeCatalogUseCase: ObserveCatalogUseCase,
    private val downloadCatalogWallpaperUseCase: DownloadCatalogWallpaperUseCase,
    private val cancelCatalogDownloadUseCase: CancelCatalogDownloadUseCase,
    resumeCatalogDownloadsUseCase: ResumeCatalogDownloadsUseCase,
    private val catalogNoticeMemory: CatalogNoticeMemory,
    private val activateWallpaperUseCase: ActivateWallpaperUseCase,
    private val deleteWallpaperUseCase: DeleteWallpaperUseCase,
    private val isMediaSupportedUseCase: IsMediaSupportedUseCase,
    private val checkStorageSpaceUseCase: CheckStorageSpaceUseCase,
    private val liveWallpaperController: LiveWallpaperController,
    private val builtInPreviews: BuiltInPreviews,
    private val makeSeriesPictureUseCase: MakeSeriesPictureUseCase,
    private val appSettings: AppSettingsSource,
    private val navigator: Navigator,
    private val dispatchersProvider: DispatchersProvider,
) : BaseViewModel<WallpapersEvent, WallpapersState, WallpapersReducer>(WallpapersState(), reducer) {

    /** Built-ins whose previews are followed. Touched only from [eventFlow], on the main thread. */
    private val followedPreviews = mutableSetOf<BuiltInWallpaper>()

    /** Catalog videos seen downloading, to say when one gives up. Touched only from [eventFlow], on the main thread. */
    private val downloading = mutableSetOf<String>()

    private val wallpaperChecks = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        // A force stop cancelled the downloads under way: they go on, also while the collection is folded and the
        // catalog isn't asked for.
        resumeCatalogDownloadsUseCase()
        eventFlow.onEach { event ->
            when (event) {
                is WallpapersEvent.OnWallpaperClick -> activateWallpaper(event.id)
                is WallpapersEvent.OnSelectionEditClick -> navigator.navigate(
                    when (val edit = event.edit) {
                        is SelectionEdit.BuiltInSettings -> edit.wallpaper.settingsDestination()
                        is SelectionEdit.Group -> WallpaperGroupDestination(edit.id)
                        is SelectionEdit.Editor -> EditorDestination.Edit(edit.ids, edit.seriesIds, edit.builtIns)
                    }
                )
                WallpapersEvent.OnAddSeriesClick -> navigator.navigate(WallpaperGroupDestination())
                is WallpapersEvent.OnDeleteConfirm -> deleteWallpapers(event.ids)
                is WallpapersEvent.OnWallpapersChanged -> {
                    event.items.flatMap { it.previewsShown }.forEach(::followPreview)
                    reportFailedDownloads(event.items)
                }
                is WallpapersEvent.OnCatalogClick -> onCatalogClick(event.item, event.screenAspectRatio)
                is WallpapersEvent.OnDownloadConfirm -> {
                    if (event.dontShowAgain) catalogNoticeMemory.dismiss()
                    download(event.wallpaper, event.screenAspectRatio)
                }
                is WallpapersEvent.OnStopDownloadConfirm -> cancelCatalogDownloadUseCase(event.catalogId)
                is WallpapersEvent.OnMediaPicked -> openEditor(event.uris)
                WallpapersEvent.OnSettingsClick -> navigator.navigate(SettingsDestination)
                WallpapersEvent.OnResume -> wallpaperChecks.tryEmit(Unit)
                is WallpapersEvent.OnSectionClick -> appSettings.update { settings ->
                    when (event.section) {
                        ListSection.MINE -> settings.copy(myWallpapersCollapsed = !settings.myWallpapersCollapsed)
                        ListSection.COLLECTION -> settings.copy(collectionCollapsed = !settings.collectionCollapsed)
                        else -> {
                            val name = event.section.name
                            val folded = settings.collapsedTypeSections
                            settings.copy(collapsedTypeSections = if (name in folded) folded - name else folded + name)
                        }
                    }
                }
                is WallpapersEvent.OnGroupingPick -> appSettings.update { it.copy(mainListGrouping = event.grouping) }
                is WallpapersEvent.OnSortPick -> appSettings.update { it.copy(mainListSort = event.sort) }
                is WallpapersEvent.OnFilterPick -> appSettings.update { it.copy(collectionFilter = event.filter) }
                else -> Unit
            }
        }.launchIn(viewModelScope)

        val view = appSettings.settings.map { it.listView() }.distinctUntilChanged()
        combine(
            observeWallpapersUseCase(),
            // A folded collection doesn't ask for the catalog at all: no previews, no Remote Config. One that
            // fails (WorkManager's database, a catalog that makes no address) goes for this list's life; the
            // user's own wallpapers go on updating without it.
            view.map { it.wantsCatalog }.distinctUntilChanged().flatMapLatest { wanted ->
                if (wanted) {
                    observeCatalogUseCase()
                        .onStart { emit(null) }
                        .catch { error ->
                            Timber.e(error, "The catalog failed: the list goes on without it")
                            emit(null)
                        }
                } else {
                    flowOf(null)
                }
            },
            view,
        ) { wallpapers, catalog, view ->
            // A built-in this device can't draw never shows.
            val rows = wallpapers.map { it.toItem() }.filter { item -> item.builtIn?.let(liveWallpaperController::isSupported) ?: true }
            WallpapersEvent.OnWallpapersChanged(
                entries = listEntries(rows, catalog, view),
                view = view,
                // What a new series offers to pick: everything here but the groups.
            )
        }
            .distinctUntilChanged()
            .onEach(::onEvent)
            .catch { onEvent(WallpapersEvent.OnWallpapersLoadFailed(it.message.orEmpty())) }
            .flowOn(dispatchersProvider.io)
            .launchIn(viewModelScope)

        followSeriesPictures()

        // As the settings' «Wallpaper» row does: one check at a time, so an older answer never lands after a
        // newer one, and the first one doesn't wait for the screen's resume.
        merge(wallpaperChecks, liveWallpaperController.wallpaperChanges())
            .onStart { emit(Unit) }
            .conflate()
            .map { liveWallpaperController.isWallpaperSet() }
            .flowOn(dispatchersProvider.io)
            .onEach { isSet -> onEvent(WallpapersEvent.OnWallpaperChecked(isSet)) }
            .launchIn(viewModelScope)
    }

    /** A download under way asks whether to stop (the reducer); otherwise it starts, asking first if it should. */
    private fun onCatalogClick(item: WallpaperItem, screenAspectRatio: Float) {
        val wallpaper = item.catalog ?: return
        if (item.isDownloading) return
        viewModelScope.launch {
            if (catalogNoticeMemory.isDue()) {
                onEvent(WallpapersEvent.OnDownloadNoticeDue(wallpaper))
            } else {
                download(wallpaper, screenAspectRatio)
            }
        }
    }

    private fun download(wallpaper: CatalogWallpaper, screenAspectRatio: Float) {
        val startsNow = downloadCatalogWallpaperUseCase(wallpaper, screenAspectRatio)
        onEvent(WallpapersEvent.OnDownloadStarted)
        if (!startsNow) onEvent(WallpapersEvent.OnDownloadWaitsForNetwork)
    }

    /** Once for each download this list saw going that gave up: a failure from before isn't news. */
    private fun reportFailedDownloads(items: List<WallpaperItem>) {
        items.forEach { item ->
            val id = item.catalogId ?: return@forEach
            when (val download = item.download) {
                is CatalogDownload.Waiting, is CatalogDownload.Running -> downloading += id
                is CatalogDownload.Failed -> if (downloading.remove(id)) onEvent(WallpapersEvent.OnDownloadFailed(download.error))
                null -> downloading -= id
            }
        }
    }

    /**
     * The editor with the picked media it can open, if the phone has room for it: it keeps a copy of each. It
     * says itself how many it couldn't; with none it could, the list says so.
     */
    private fun openEditor(uris: List<String>) {
        viewModelScope.launch(dispatchersProvider.io) {
            val supported = uris.filter { isMediaSupportedUseCase(it) }
            if (supported.isEmpty()) {
                onEvent(WallpapersEvent.OnUnsupportedMediaPicked)
                return@launch
            }
            val space = checkStorageSpaceUseCase(supported)
            if (space.isEnough) {
                navigator.navigate(EditorDestination.New(supported, skipped = uris.size - supported.size))
            } else {
                onEvent(WallpapersEvent.OnSpaceShort(space))
            }
        }
    }

    private fun activateWallpaper(id: Int) {
        viewModelScope.launch(dispatchersProvider.io) {
            activateWallpaperUseCase(id)
        }
    }

    private fun deleteWallpapers(ids: List<Int>) {
        viewModelScope.launch(dispatchersProvider.io) {
            ids.forEach { deleteWallpaperUseCase(it) }
        }
    }

    /**
     * Once per built-in, for as long as the list lives: a new picture comes after its settings change.
     * The first render may take seconds; the card shows a placeholder until then.
     */
    private fun followPreview(wallpaper: BuiltInWallpaper) {
        if (!followedPreviews.add(wallpaper)) return
        // Only a series can hold one: the list hides them. Its part of the series' picture stays empty.
        if (!liveWallpaperController.isSupported(wallpaper)) {
            onEvent(WallpapersEvent.OnBuiltInPreviewLoaded(wallpaper, null))
            return
        }
        builtInPreviews.previews(wallpaper)
            .onEach { path -> onEvent(WallpapersEvent.OnBuiltInPreviewLoaded(wallpaper, path)) }
            .flowOn(dispatchersProvider.io)
            .launchIn(viewModelScope)
    }

    /**
     * Makes each series' picture once what it shows is known, again whenever that changes: its first members,
     * their pictures, a built-in's new preview. Unchanged pictures are found made before, so a change elsewhere
     * costs little.
     */
    private fun followSeriesPictures() {
        state.map { it.seriesCovers() }
            .distinctUntilChanged()
            .mapLatest { covers ->
                covers.forEach { (groupId, pictures) ->
                    makeSeriesPictureUseCase(groupId, pictures)?.let { onEvent(WallpapersEvent.OnSeriesPictureMade(groupId, it)) }
                }
            }
            .flowOn(dispatchersProvider.io)
            .launchIn(viewModelScope)
    }
}
