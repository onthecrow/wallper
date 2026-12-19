package com.onthecrow.wallper.wallpapers.group

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.engine.BuiltInPreviews
import com.onthecrow.wallper.core.engine.LiveWallpaperController
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.engine.WallpaperSpecSource
import com.onthecrow.wallper.core.engine.withSeriesTint
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.editor.domain.CheckStorageSpaceUseCase
import com.onthecrow.wallper.editor.domain.IsMediaSupportedUseCase
import com.onthecrow.wallper.editor.domain.SeriesAdditions
import com.onthecrow.wallper.wallpapers.domain.DeleteWallpaperUseCase
import com.onthecrow.wallper.wallpapers.WallpaperGroupDestination
import com.onthecrow.wallper.wallpapers.settingsDestination
import com.onthecrow.wallper.wallpapers.domain.GetWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpapersUseCase
import com.onthecrow.wallper.wallpapers.domain.SaveWallpaperGroupUseCase
import com.onthecrow.wallper.wallpapers.domain.SeriesTintNoticeMemory
import com.onthecrow.wallper.wallpapers.domain.SwipeHintMemory
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.mapper.toItem
import com.onthecrow.wallper.wallpapers.model.inOrder
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltViewModel(assistedFactory = GroupEditorViewModel.Factory::class)
internal class GroupEditorViewModel @AssistedInject constructor(
    @Assisted private val destination: WallpaperGroupDestination,
    reducer: GroupEditorReducer,
    observeWallpapersUseCase: ObserveWallpapersUseCase,
    private val getWallpaperUseCase: GetWallpaperUseCase,
    private val saveWallpaperGroupUseCase: SaveWallpaperGroupUseCase,
    private val deleteWallpaperUseCase: DeleteWallpaperUseCase,
    private val isMediaSupportedUseCase: IsMediaSupportedUseCase,
    private val checkStorageSpaceUseCase: CheckStorageSpaceUseCase,
    seriesAdditions: SeriesAdditions,
    private val liveWallpaperController: LiveWallpaperController,
    private val builtInPreviews: BuiltInPreviews,
    private val swipeHintMemory: SwipeHintMemory,
    private val seriesTintNoticeMemory: SeriesTintNoticeMemory,
    appSettings: AppSettingsSource,
    wallpaperSettings: WallpaperSettingsSource,
    private val wallpaperSpecs: WallpaperSpecSource,
    private val navigator: Navigator,
    private val dispatchersProvider: DispatchersProvider,
) : BaseViewModel<GroupEditorEvent, GroupEditorState, GroupEditorReducer>(
    GroupEditorState.initial(destination.groupId),
    reducer,
) {

    @AssistedFactory
    interface Factory {
        fun create(destination: WallpaperGroupDestination): GroupEditorViewModel
    }

    /** Built-ins whose previews are followed. Touched only from [eventFlow], on the main thread. */
    private val followedPreviews = mutableSetOf<BuiltInWallpaper>()

    init {
        eventFlow.onEach { event ->
            when (event) {
                is GroupEditorEvent.OnMediaPicked -> openEditor(event.uris)
                is GroupEditorEvent.OnTintNoticeConfirm -> if (event.dontShowAgain) seriesTintNoticeMemory.dismiss()
                // The series waits under the editor as it is, saved or not; what the editor saves shows in it.
                is GroupEditorEvent.OnMemberEditClick -> navigator.navigate(EditorDestination.Edit(event.id))
                is GroupEditorEvent.OnMemberSettingsClick -> navigator.navigate(event.wallpaper.settingsDestination())
                is GroupEditorEvent.OnWallpapersChanged -> event.items.mapNotNull { it.builtIn }.forEach(::followPreview)
                else -> Unit
            }
        }.launchIn(viewModelScope)

        // Groups aren't members; built-ins this device can't draw aren't either. The user's own come first, in
        // the main list's order; then the built-ins and the downloads.
        combine(observeWallpapersUseCase(), appSettings.settings.map { it.mainListSort }) { wallpapers, sort ->
            val (mine, collection) = wallpapers.filterNot { it is Wallpaper.Group }.map { it.toItem() }
                .filter { item -> item.builtIn?.let(liveWallpaperController::isSupported) ?: true }
                .partition { it.builtIn == null && it.catalogId == null }
            GroupEditorEvent.OnWallpapersChanged(mine.inOrder(sort) + collection)
        }
            .distinctUntilChanged()
            .onEach(::onEvent)
            .catch { Timber.e(it, "Can't read the wallpapers") }
            .flowOn(dispatchersProvider.io)
            .launchIn(viewModelScope)

        destination.groupId?.let(::loadGroup)

        // What the editor, opened from here with media from the gallery, saves: members, as they come.
        seriesAdditions.added
            .onEach { id -> onEvent(GroupEditorEvent.OnWallpaperAdded(id)) }
            .launchIn(viewModelScope)

        // The reducer decides when the screen is left without saving, and what goes with it.
        state.map { it.leave }.filterNotNull().take(1)
            .onEach(::leave)
            .launchIn(viewModelScope)

        viewModelScope.launch(dispatchersProvider.io) {
            onEvent(GroupEditorEvent.OnSwipeHintLoaded(swipeHintMemory.isDue()))
        }
        viewModelScope.launch {
            onEvent(GroupEditorEvent.OnTintNoticeLoaded(seriesTintNoticeMemory.isDue()))
        }
        // A visit counts once the members show with the hint, not a new group's empty list: there is nothing to
        // swipe yet. Adding more and coming back is the same visit.
        state.map { it.step == GroupEditorStep.ARRANGE && it.showsSwipeHint == true && it.memberItems.isNotEmpty() }
            .filter { it }
            .take(1)
            .onEach { swipeHintMemory.countShown() }
            .flowOn(dispatchersProvider.io)
            .launchIn(viewModelScope)

        // Transitions come with the series that change on one GL thread: the switch as the wallpaper has it.
        wallpaperSettings.settings
            .map { it.seriesSwitch == SeriesSwitch.SHARED_GL }
            .distinctUntilChanged()
            .onEach { onEvent(GroupEditorEvent.OnTransitionsOffered(it)) }
            .catch { Timber.e(it, "Can't read the wallpaper's settings") }
            .launchIn(viewModelScope)

        // The transition's step plays the first members as they are when it opens, through the series' tint
        // if it has one, as the wallpaper will.
        state.map { editor ->
            (editor.memberItems.take(GroupEditorState.PREVIEW_MEMBERS).map { it.id } to editor.tint.tint)
                .takeIf { editor.step == GroupEditorStep.TRANSITION && editor.previewSlides == null }
        }
            .distinctUntilChanged()
            .filterNotNull()
            .onEach { (ids, tint) ->
                onEvent(GroupEditorEvent.OnPreviewSlidesLoaded(wallpaperSpecs.slides(ids).map { it.withSeriesTint(tint) }))
            }
            .catch { Timber.e(it, "Can't read the series' wallpapers for its preview") }
            .flowOn(dispatchersProvider.io)
            .launchIn(viewModelScope)

        // The reducer decides when a save starts, one at a time.
        state.map { it.save }.distinctUntilChanged().filterNotNull().onEach(::save).launchIn(viewModelScope)
    }

    /**
     * The editor with the picked media it can open, if the phone has room for it; its wallpapers are this
     * group's ([EditorDestination.New.forSeries]).
     */
    private fun openEditor(uris: List<String>) {
        viewModelScope.launch(dispatchersProvider.io) {
            val supported = uris.filter { isMediaSupportedUseCase(it) }
            if (supported.isEmpty()) {
                onEvent(GroupEditorEvent.OnUnsupportedMediaPicked)
                return@launch
            }
            val space = checkStorageSpaceUseCase(supported)
            if (space.isEnough) {
                navigator.navigate(EditorDestination.New(supported, skipped = uris.size - supported.size, forSeries = true))
            } else {
                onEvent(GroupEditorEvent.OnSpaceShort(space))
            }
        }
    }

    /** The wallpapers made for a group that wasn't saved go first, if the user said so; then the screen. */
    private fun leave(leave: GroupLeave) {
        viewModelScope.launch(dispatchersProvider.io) {
            leave.deleteIds.forEach { id ->
                try {
                    deleteWallpaperUseCase(id)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Timber.e(error, "Can't delete wallpaper $id, made for a series that wasn't saved")
                }
            }
            navigator.navigateBack()
        }
    }

    /** A group that is gone (deleted meanwhile) has nothing to edit. */
    private fun loadGroup(id: Int) {
        viewModelScope.launch(dispatchersProvider.io) {
            val group = getWallpaperUseCase(id) as? Wallpaper.Group
            if (group == null) {
                navigator.navigateBack()
            } else {
                onEvent(GroupEditorEvent.OnGroupLoaded(group.members.map { it.id }, group.slideDuration, group.transition, group.shuffle, group.tint))
            }
        }
    }

    private fun save(request: GroupSaveRequest) {
        viewModelScope.launch(dispatchersProvider.io) {
            try {
                saveWallpaperGroupUseCase(
                    destination.groupId, request.memberIds, request.slideDuration, request.transition, request.shuffle,
                    request.tint,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Timber.e(error, "Can't save the group")
                onEvent(GroupEditorEvent.OnSaveFailed)
                return@launch
            }
            navigator.navigateBack()
        }
    }

    /** Once per built-in, for as long as the screen lives; the card shows a placeholder until then. */
    private fun followPreview(wallpaper: BuiltInWallpaper) {
        if (!followedPreviews.add(wallpaper)) return
        builtInPreviews.previews(wallpaper)
            .onEach { path -> onEvent(GroupEditorEvent.OnBuiltInPreviewLoaded(wallpaper, path)) }
            .flowOn(dispatchersProvider.io)
            .launchIn(viewModelScope)
    }
}
