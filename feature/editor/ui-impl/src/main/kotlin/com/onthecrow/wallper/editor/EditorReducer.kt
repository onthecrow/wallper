package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.core.mvi.Reducer
import com.onthecrow.wallper.editor.domain.model.ExportStatus
import com.onthecrow.wallper.editor.domain.model.SaveStatus
import com.onthecrow.wallper.editor.domain.model.WallpaperDraft
import javax.inject.Inject

internal class EditorReducer @Inject constructor() : Reducer<EditorState, EditorEvent> {
    override suspend fun reduce(state: EditorState, event: EditorEvent): EditorState =
        when (event) {
            is EditorEvent.OnTrimChange -> state.updateCurrent { it.copy(trim = event.trim) }
            // The buttons are off when the kept part would get too short, but a click may come in the same frame.
            is EditorEvent.OnSetTrimStartClick ->
                state.updateCurrent { item -> item.trim.withStartAt(event.positionMs)?.let { item.copy(trim = it) } ?: item }
            is EditorEvent.OnSetTrimEndClick ->
                state.updateCurrent { item -> item.trim.withEndAt(event.positionMs)?.let { item.copy(trim = it) } ?: item }
            EditorEvent.OnPlayPauseClick -> state.copy(isPlaying = !state.isPlaying)
            EditorEvent.OnPlaybackEnded -> state.copy(isPlaying = false)
            EditorEvent.OnOptimisedToggle -> when {
                state.isOptimised -> state.share(SharedChange.Optimised(false))
                // The first switch to optimised waits for the explanation.
                !state.isProcessingInfoSeen -> state.showProcessingInfo(optimisesOnConfirm = true)
                else -> state.share(SharedChange.Optimised(true))
            }
            EditorEvent.OnProcessingInfoClick -> state.showProcessingInfo(optimisesOnConfirm = false)
            EditorEvent.OnProcessingInfoConfirm -> {
                val closed = state.copy(processingInfo = null)
                if (state.processingInfo?.optimisesOnConfirm == true) closed.share(SharedChange.Optimised(true)) else closed
            }
            EditorEvent.OnProcessingInfoDismiss -> state.copy(processingInfo = null)
            is EditorEvent.OnProcessingInfoSeenLoaded ->
                state.copy(isProcessingInfoSeen = state.isProcessingInfoSeen || event.isSeen)

            is EditorEvent.OnMediaPrepared -> state.copy(
                items = state.items.map { item ->
                    if (item.id != event.id) return@map item
                    item.copy(
                        media = event.media,
                        trim = event.media.initialTrim,
                        // A tint given to every media while this one was still being copied stays.
                        tint = if (item.tint == TintChoice()) event.media.initialTint else item.tint,
                    )
                },
            )
            is EditorEvent.OnMediaFailed -> state.dropUnusable(event.id, event.error)
            // The same as media that can't be opened: alone, its error closes the editor.
            is EditorEvent.OnPreviewFailed -> state.dropUnusable(event.id, event.error)
            is EditorEvent.OnMediaAdded -> state.copy(
                items = state.items + event.ids.map { EditorItem(id = it) },
                skipped = state.skipped + event.skipped,
            )
            is EditorEvent.OnSpaceShort -> state.copy(question = EditorQuestion.NoSpace(event.space))

            EditorEvent.OnResetClick -> if (state.isBatch) {
                state.copy(question = EditorQuestion.Reset)
            } else {
                state.updateCurrent { it.reset() }
            }
            is EditorEvent.OnResetConfirm -> if (event.all) {
                state.copy(items = state.items.map { it.reset() }, isTintShared = false, question = null)
            } else {
                state.updateCurrent { it.reset() }.copy(question = null)
            }

            // There is nothing to tint until the media is there.
            EditorEvent.OnTintClick -> state.copy(isTintOpen = !state.isTintOpen && state.media != null)
            EditorEvent.OnTintClose -> state.copy(isTintOpen = false)
            EditorEvent.OnTintToggle -> state.share(SharedChange.TintSwitch(!state.tint.isOn))
            // Only the colour: the switch says whether the wallpaper has the tint. Shared, the colour goes to all.
            is EditorEvent.OnTintColorChange -> if (state.isTintShared) {
                state.copy(items = state.items.map { it.copy(tint = it.tint.copy(color = event.color)) })
            } else {
                state.updateCurrent { it.copy(tint = it.tint.copy(color = event.color)) }
            }
            is EditorEvent.OnApplyToAll -> (state.question as? EditorQuestion.ApplyToAll)
                ?.let { state.apply(it.change, toAll = event.all).copy(question = null) }
                ?: state

            EditorEvent.OnListClick -> state.copy(isListOpen = !state.isListOpen, isPlaying = false)
            EditorEvent.OnListClose -> state.copy(isListOpen = false)
            is EditorEvent.OnItemClick -> if (state.items.any { it.id == event.id }) {
                // Another media starts paused, as the editor opens.
                state.copy(currentId = event.id, isListOpen = false, isPlaying = state.isPlaying && event.id == state.currentId)
            } else {
                state
            }
            // The last one stays: an editor of nothing is closed, with back.
            is EditorEvent.OnItemRemove -> if (state.isBatch) state.without(event.id) else state

            EditorEvent.OnCloseClick -> if (state.isBatch) state.copy(question = EditorQuestion.Discard) else state.copy(isClosed = true)
            EditorEvent.OnDiscardConfirm -> state.copy(question = null, isClosed = true)
            // Cancel after a save that failed: nothing more is saved.
            EditorEvent.OnQuestionDismiss -> if (state.question is EditorQuestion.SaveFailed) {
                state.copy(question = null, save = null)
            } else {
                state.copy(question = null)
            }

            is EditorEvent.OnSaveClick -> when {
                !state.canSave -> state
                state.isBatch -> state.copy(question = EditorQuestion.Save(event.framings))
                else -> state.startSave(event.framings)
            }
            EditorEvent.OnSaveConfirm -> (state.question as? EditorQuestion.Save)
                ?.takeIf { state.canSave }
                ?.let { state.startSave(it.framings) }
                ?: state.copy(question = null)
            is EditorEvent.OnSaveStatusChanged -> state.onSaveStatus(event.status)
            EditorEvent.OnSaveSkip -> state.saveAgain(skipFailed = true)
            EditorEvent.OnSaveRetry -> state.saveAgain(skipFailed = false)
            // A failed save can be tried again.
            is EditorEvent.OnSaveCrashed -> if (state.save == null) {
                state
            } else {
                state.copy(save = null, exportStep = null, exportStatus = ExportStatus.Error(event.error))
            }
            // The ViewModel stops the export once the save is gone; it can be started again.
            EditorEvent.OnExportCancel -> if (state.exportStatus is ExportStatus.InProgress) {
                state.copy(save = null, exportStatus = null, exportStep = null)
            } else {
                state
            }
            // Media that can't be edited leaves nothing to do here.
            EditorEvent.OnErrorDismiss -> state.copy(exportStatus = null, isClosed = state.isClosed || state.isBroken)

            // The ViewModel's.
            EditorEvent.OnCropSnapped, is EditorEvent.OnMediaPicked -> state
        }

    private fun EditorState.updateCurrent(transform: (EditorItem) -> EditorItem): EditorState =
        copy(items = items.map { if (it.id == currentId) transform(it) else it })

    /**
     * A change that can go to every media: with others it concerns, the editor asks first whether it does;
     * alone, it is made.
     */
    private fun EditorState.share(change: SharedChange): EditorState {
        val current = current ?: return this
        val others = items.filter { it.id != current.id && change.concerns(it) }
        if (others.isEmpty()) return apply(change, toAll = false)
        // «For all» replaces a setting of another media's own: one the user gave it (not what it opened with)
        // that the change would alter. Where all are set alike they were set together: none is anyone's own.
        val overwrites = when (change) {
            is SharedChange.TintSwitch -> {
                val target = current.tint.copy(isOn = change.isOn).tint
                others.any { it.tint.tint != current.tint.tint } &&
                    others.any { it.tint.tint != target && it.tint.tint != it.initialTint.tint }
            }
            is SharedChange.Optimised -> others.any { it.isOptimised != current.isOptimised } &&
                others.any { it.isOptimised != change.isOptimised && it.isOptimised }
        }
        return copy(question = EditorQuestion.ApplyToAll(change, overwrites))
    }

    /** A picture is never optimised; media still being copied may be a video. */
    private fun SharedChange.concerns(item: EditorItem): Boolean = when (this) {
        is SharedChange.TintSwitch -> true
        is SharedChange.Optimised -> item.media == null || item.isVideo
    }

    /** For every media the same tint as the one on screen gets, colour too: from then on they share it. */
    private fun EditorState.apply(change: SharedChange, toAll: Boolean): EditorState = when (change) {
        is SharedChange.TintSwitch -> {
            val tint = tint.copy(isOn = change.isOn)
            if (toAll) {
                copy(items = items.map { it.copy(tint = tint) }, isTintShared = true)
            } else {
                updateCurrent { it.copy(tint = tint) }.copy(isTintShared = false)
            }
        }
        is SharedChange.Optimised -> if (toAll) {
            copy(items = items.map { if (change.concerns(it)) it.copy(isOptimised = change.isOptimised) else it })
        } else {
            updateCurrent { it.copy(isOptimised = change.isOptimised) }
        }
    }

    /** Media that can't be opened or played: the only one closes the editor with its error, one of several leaves. */
    private fun EditorState.dropUnusable(id: Int, error: Throwable): EditorState = when {
        items.none { it.id == id } -> this
        isBatch -> without(id).copy(skipped = skipped + 1)
        else -> copy(isBroken = true, exportStatus = ExportStatus.Error(error))
    }

    /** Without media [id]; if it was on screen, the one that took its place is, or the last. */
    private fun EditorState.without(id: Int): EditorState {
        val index = items.indexOfFirst { it.id == id }
        if (index < 0) return this
        val left = items.filterNot { it.id == id }
        val shown = if (id == currentId) left.getOrNull(index) ?: left.lastOrNull() else current
        return copy(
            items = left,
            currentId = shown?.id ?: currentId,
            isPlaying = isPlaying && id != currentId,
            isTintOpen = isTintOpen && shown?.media != null,
        )
    }

    /** A save of every media, one at a time; a media without a crop from the screen isn't there to save. */
    private fun EditorState.startSave(framings: Map<Int, Framing>): EditorState {
        val drafts = items.mapNotNull { item ->
            val media = item.media ?: return@mapNotNull null
            val framing = framings[item.id] ?: return@mapNotNull null
            WallpaperDraft(item.id, media, framing, item.trim, item.isOptimised, item.tint.tint)
        }
        if (drafts.isEmpty() || save != null) return copy(question = null)
        return copy(question = null, save = SaveRequest(drafts, attempt = 0))
    }

    /** What a save cancelled or given up still sends on its way out comes too late. */
    private fun EditorState.onSaveStatus(status: SaveStatus): EditorState {
        val save = save ?: return this
        return when (status) {
            is SaveStatus.Exporting -> copy(
                exportStatus = status.status,
                exportStep = ExportStep(status.index, status.total).takeIf { status.total > 1 },
            )
            is SaveStatus.Exported -> copy(save = save.copy(exported = save.exported + status.id))
            // A wallpaper now: it has left the editor.
            is SaveStatus.Saved -> without(status.id).copy(save = save)
            is SaveStatus.Failed -> copy(
                exportStatus = null,
                exportStep = null,
                question = EditorQuestion.SaveFailed(status.id, status.error),
            )
            SaveStatus.Done -> copy(exportStatus = null, exportStep = null, isClosed = true)
        }
    }

    /**
     * After a media couldn't be saved: the save again, of what isn't a wallpaper yet, with or without that
     * media. With nothing left to save the editor is done, if anything was saved at all.
     */
    private fun EditorState.saveAgain(skipFailed: Boolean): EditorState {
        val failed = question as? EditorQuestion.SaveFailed ?: return this
        val save = save ?: return copy(question = null)
        val left = save.drafts.filter { draft -> items.any { it.id == draft.id } && !(skipFailed && draft.id == failed.id) }
        if (left.isEmpty()) {
            val savedAny = save.drafts.any { draft -> items.none { it.id == draft.id } }
            return copy(question = null, save = null, isClosed = savedAny)
        }
        return copy(question = null, save = SaveRequest(left, save.exported, save.attempt + 1))
    }

    /** Shown is seen: a later switch to optimised doesn't wait for it. */
    private fun EditorState.showProcessingInfo(optimisesOnConfirm: Boolean) =
        copy(processingInfo = ProcessingInfo(optimisesOnConfirm), isProcessingInfoSeen = true)
}
