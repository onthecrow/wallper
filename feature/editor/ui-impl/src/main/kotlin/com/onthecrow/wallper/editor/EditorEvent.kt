package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.editor.domain.model.PreparedMedia
import com.onthecrow.wallper.editor.domain.model.SaveStatus
import com.onthecrow.wallper.editor.domain.model.StorageSpace

internal sealed interface EditorEvent : Event {
    // User actions
    /** Save, with the crops of every media that is ready, by [EditorItem.id]: both ways the screen can be turned. */
    data class OnSaveClick(val framings: Map<Int, Framing>) : EditorEvent
    data class OnTrimChange(val trim: ClipRange) : EditorEvent
    /** Puts the start of the kept part at the playhead, at [positionMs]. */
    data class OnSetTrimStartClick(val positionMs: Long) : EditorEvent
    /** Puts the end of the kept part at the playhead, at [positionMs]. */
    data class OnSetTrimEndClick(val positionMs: Long) : EditorEvent
    data object OnPlayPauseClick : EditorEvent
    /** Original / optimised. */
    data object OnOptimisedToggle : EditorEvent
    data object OnProcessingInfoClick : EditorEvent
    data object OnProcessingInfoConfirm : EditorEvent
    /** Back or a tap outside the explanation: a switch to optimised that waits for it doesn't happen. */
    data object OnProcessingInfoDismiss : EditorEvent
    data object OnErrorDismiss : EditorEvent
    /**
     * Back to the trim, the tint and the choice the editor opened with; the crop resets itself in the screen.
     * With several media it asks first whose ([EditorQuestion.Reset]).
     */
    data object OnResetClick : EditorEvent
    /** The answer to [EditorQuestion.Reset]: every media, or the one on screen. The screen resets their crops. */
    data class OnResetConfirm(val all: Boolean) : EditorEvent
    /** The tint button: its picker and switch come in place of the trim bar and the save row, or go again. */
    data object OnTintClick : EditorEvent
    /** Back while the tint's picker is on screen: it goes. */
    data object OnTintClose : EditorEvent
    /** Back: out of the editor, without saving. With several media it asks first. */
    data object OnCloseClick : EditorEvent
    /** The tint's switch. */
    data object OnTintToggle : EditorEvent
    /** A touch on the picker: the tint's colour, whether it is on or off; only the switch switches it. */
    data class OnTintColorChange(val color: HsvColor) : EditorEvent
    /** The picture snapped level, or its centre to the frame's middle: a tick. */
    data object OnCropSnapped : EditorEvent
    /** Cancel in the export's dialog: the save stops, nothing is saved, and the editor stays as it was. */
    data object OnExportCancel : EditorEvent

    /** The bar's list button: the list of the media comes beside the editor, or goes. */
    data object OnListClick : EditorEvent
    /** Back, or a tap beside the list: it goes. */
    data object OnListClose : EditorEvent
    /** A media of the list: the editor shows it, and the list goes. */
    data class OnItemClick(val id: Int) : EditorEvent
    /** A media's cross in the list: it leaves the editor. */
    data class OnItemRemove(val id: Int) : EditorEvent
    /** More media picked from the list's «add». */
    data class OnMediaPicked(val uris: List<String>) : EditorEvent

    /** The answer to [EditorQuestion.ApplyToAll]: every media, or the one on screen. */
    data class OnApplyToAll(val all: Boolean) : EditorEvent
    /** Back or a tap outside a question: nothing happens. */
    data object OnQuestionDismiss : EditorEvent
    /** Yes to [EditorQuestion.Discard]. */
    data object OnDiscardConfirm : EditorEvent
    /** Yes to [EditorQuestion.Save]. */
    data object OnSaveConfirm : EditorEvent
    /** [EditorQuestion.SaveFailed]: save the others without it. */
    data object OnSaveSkip : EditorEvent
    /** [EditorQuestion.SaveFailed]: try again. */
    data object OnSaveRetry : EditorEvent

    // Internal events
    data class OnProcessingInfoSeenLoaded(val isSeen: Boolean) : EditorEvent
    /** Media [id] is copied and inspected, or the saved wallpaper read. */
    data class OnMediaPrepared(val id: Int, val media: PreparedMedia) : EditorEvent
    /** Media [id] can't be opened. */
    data class OnMediaFailed(val id: Int, val error: Throwable) : EditorEvent
    /** More media join the editor, with these ids; they are prepared next. [skipped] more can't be opened. */
    data class OnMediaAdded(val ids: List<Int>, val skipped: Int = 0) : EditorEvent
    /** The media picked to add doesn't fit. */
    data class OnSpaceShort(val space: StorageSpace) : EditorEvent
    data class OnSaveStatusChanged(val status: SaveStatus) : EditorEvent
    /** The save broke off without a status. */
    data class OnSaveCrashed(val error: Throwable) : EditorEvent
    /** The preview has played the kept part to its end and stopped there. */
    data object OnPlaybackEnded : EditorEvent
    /** The preview can't play media [id]: the file may be gone or unreadable. */
    data class OnPreviewFailed(val id: Int, val error: Throwable) : EditorEvent
}
