package com.onthecrow.wallper.editor

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.core.haptics.Haptics
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.editor.domain.CheckStorageSpaceUseCase
import com.onthecrow.wallper.editor.domain.DiscardPreparedMediaUseCase
import com.onthecrow.wallper.editor.domain.IsMediaSupportedUseCase
import com.onthecrow.wallper.editor.domain.PrepareMediaUseCase
import com.onthecrow.wallper.editor.domain.PrepareSavedMediaUseCase
import com.onthecrow.wallper.editor.domain.ProcessingInfoMemory
import com.onthecrow.wallper.editor.domain.SaveWallpaperUseCase
import com.onthecrow.wallper.editor.domain.SeriesAdditions
import com.onthecrow.wallper.editor.domain.model.PreparedMedia
import com.onthecrow.wallper.editor.domain.model.SaveStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import timber.log.Timber

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = EditorViewModel.Factory::class)
internal class EditorViewModel @AssistedInject constructor(
    @Assisted private val destination: EditorDestination,
    reducer: EditorReducer,
    private val prepareMediaUseCase: PrepareMediaUseCase,
    private val prepareSavedMediaUseCase: PrepareSavedMediaUseCase,
    private val saveWallpaperUseCase: SaveWallpaperUseCase,
    private val discardPreparedMediaUseCase: DiscardPreparedMediaUseCase,
    private val isMediaSupportedUseCase: IsMediaSupportedUseCase,
    private val checkStorageSpaceUseCase: CheckStorageSpaceUseCase,
    private val processingInfoMemory: ProcessingInfoMemory,
    private val seriesAdditions: SeriesAdditions,
    private val navigator: Navigator,
    private val haptics: Haptics,
) : BaseViewModel<EditorEvent, EditorState, EditorReducer>(initialState(destination), reducer) {

    @AssistedFactory
    interface Factory {
        fun create(destination: EditorDestination): EditorViewModel
    }

    /** The wallpapers are made for the series being made under the editor. */
    private val isForSeries = (destination as? EditorDestination.New)?.forSeries == true

    /** Picked media waiting to be copied, one at a time, by the id it has in the editor. */
    private val toPrepare = Channel<Pair<Int, String>>(Channel.UNLIMITED)

    /** The id the next media added gets. Touched only on the main thread, like [removed]. */
    private var nextId = (destination as? EditorDestination.New)?.uris?.size ?: 1

    /** Media that left the editor: one still waiting isn't copied, one being copied is deleted after. */
    private val removed = mutableSetOf<Int>()

    init {
        eventFlow.onEach { event ->
            when (event) {
                EditorEvent.OnCropSnapped -> haptics.tick()
                is EditorEvent.OnItemRemove -> discard(event.id)
                // One of several that couldn't be opened is gone from the editor: so is what was copied of it.
                is EditorEvent.OnMediaFailed -> discard(event.id)
                is EditorEvent.OnPreviewFailed -> discard(event.id)
                is EditorEvent.OnMediaPicked -> addMedia(event.uris)
                else -> Unit
            }
        }.launchIn(viewModelScope)

        // The reducer decides when the editor is done: saved, left, or with nothing in it to edit.
        state.map { it.isClosed }.distinctUntilChanged().filter { it }.take(1)
            .onEach { navigator.navigateBack() }
            .launchIn(viewModelScope)

        // The reducer decides when a save starts: once the media is ready, one at a time. A save it lets go of
        // (cancelled) stops its export. The exports a save has made so far don't make it another save.
        state.map { it.save }
            .distinctUntilChanged { old, new -> old?.drafts == new?.drafts && old?.attempt == new?.attempt }
            .flatMapLatest { request -> request?.let(::save) ?: emptyFlow() }
            .launchIn(viewModelScope)

        // Shown is seen, for later editors too.
        state.map { it.processingInfo != null }.distinctUntilChanged().filter { it }
            .onEach { processingInfoMemory.markSeen() }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            onEvent(EditorEvent.OnProcessingInfoSeenLoaded(processingInfoMemory.isSeen()))
        }
        prepareMedia()
    }

    /** The editor is gone: its scratch copies of the media and what the exports made of them go too. */
    override fun onCleared() {
        toPrepare.close()
        discardPreparedMediaUseCase()
    }

    private fun prepareMedia() {
        viewModelScope.launch {
            when (destination) {
                is EditorDestination.Edit -> {
                    destination.wallpaperIds.forEachIndexed { id, wallpaperId ->
                        // Taken out of the editor before its turn came.
                        if (id !in removed) prepareSavedMediaUseCase(wallpaperId, slot = id).report(id)
                    }
                }
                is EditorDestination.New -> {
                    // An edit killed with the process may have left its scratch files behind.
                    discardPreparedMediaUseCase()
                    destination.uris.forEachIndexed { id, uri -> toPrepare.send(id to uri) }
                    for ((id, uri) in toPrepare) {
                        if (id in removed) continue
                        prepareMediaUseCase(uri, slot = id).report(id)
                        // Removed while it was being copied.
                        if (id in removed) discardPreparedMediaUseCase(id)
                    }
                }
            }
        }
    }

    private fun Result<PreparedMedia>.report(id: Int) = fold(
        onSuccess = { media -> onEvent(EditorEvent.OnMediaPrepared(id, media)) },
        onFailure = { error -> onEvent(EditorEvent.OnMediaFailed(id, error)) },
    )

    private fun discard(id: Int) {
        removed += id
        discardPreparedMediaUseCase(id)
    }

    /** More media from the list's «add»: what can be opened joins, if the phone has room for it. */
    private fun addMedia(uris: List<String>) {
        if (destination !is EditorDestination.New) return
        viewModelScope.launch {
            val supported = uris.filter { isMediaSupportedUseCase(it) }
            val skipped = uris.size - supported.size
            if (supported.isEmpty()) {
                onEvent(EditorEvent.OnMediaAdded(emptyList(), skipped))
                return@launch
            }
            val space = checkStorageSpaceUseCase(supported)
            if (!space.isEnough) {
                onEvent(EditorEvent.OnSpaceShort(space))
                return@launch
            }
            val added = supported.map { uri -> nextId++ to uri }
            onEvent(EditorEvent.OnMediaAdded(added.map { it.first }, skipped))
            added.forEach { toPrepare.send(it) }
        }
    }

    private fun save(request: SaveRequest): Flow<SaveStatus> =
        saveWallpaperUseCase(request.drafts, request.exported, activate = !isForSeries)
            .onEach { status ->
                // The series under the editor takes each as a member, also those saved before a later one failed.
                if (isForSeries && status is SaveStatus.Saved) seriesAdditions.publish(status.wallpaperId)
                onEvent(EditorEvent.OnSaveStatusChanged(status))
            }
            .catch { error ->
                Timber.e(error, "Can't save the wallpapers")
                onEvent(EditorEvent.OnSaveCrashed(error))
            }

    private companion object {
        fun initialState(destination: EditorDestination): EditorState = when (destination) {
            is EditorDestination.New -> EditorState(
                isNew = true,
                hasList = true,
                items = destination.uris.indices.map { EditorItem(id = it) },
                skipped = destination.skipped,
            )
            // Saved wallpapers have a list only when several were opened; none can be added to them.
            is EditorDestination.Edit -> EditorState(
                isNew = false,
                hasList = destination.wallpaperIds.size > 1,
                items = destination.wallpaperIds.indices.map { EditorItem(id = it) },
            )
        }
    }
}
