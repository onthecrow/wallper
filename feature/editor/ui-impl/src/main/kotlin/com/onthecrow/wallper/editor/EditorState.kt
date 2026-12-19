package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.designsystem.component.trimbar.TrimBarDefaults.MIN_DURATION_MS
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.editor.domain.model.ExportStatus
import com.onthecrow.wallper.editor.domain.model.PreparedMedia
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.editor.domain.model.WallpaperDraft

/**
 * The editor of one media or of several picked together ([items]), each with its own trim, tint and
 * original / optimised choice; it shows one of them at a time ([currentId]), and saves them all together.
 * Their crops live in the screen's composition; the save brings them.
 */
internal data class EditorState(
    /** New wallpapers, not one being edited: what the bar says. */
    val isNew: Boolean = true,
    /**
     * The bar has the list of the media: new wallpapers, to which more can be added there, and saved ones
     * opened several at once.
     */
    val hasList: Boolean = isNew,
    /** The media being edited, in the order they were picked. */
    val items: List<EditorItem> = emptyList(),
    /** The [EditorItem.id] of the one on screen. */
    val currentId: Int = 0,
    /**
     * Whether the user wants the preview to play: not until they press play, and not after the kept part
     * has played to its end. Dragging the trim bar pauses it without changing this.
     */
    val isPlaying: Boolean = false,
    /** Whether the explanation of original and optimised was ever shown, in this editor or an earlier one. */
    val isProcessingInfoSeen: Boolean = false,
    /** The explanation on screen, null when it isn't. */
    val processingInfo: ProcessingInfo? = null,
    /** The tint's picker and switch are on screen, in place of the trim bar and the save row. */
    val isTintOpen: Boolean = false,
    /**
     * The user gave every media the same tint («for all»): from then on a change of its colour goes to all of
     * them, until a tint is switched for one media alone.
     */
    val isTintShared: Boolean = false,
    /** The list of the media is on screen, beside the editor moved aside. */
    val isListOpen: Boolean = false,
    /** What the editor asks before it goes on, null when nothing. */
    val question: EditorQuestion? = null,
    /** The save under way, from its start until it fails; the editor closes once it succeeds. */
    val save: SaveRequest? = null,
    /** The export of the save under way, or why the media can't be edited or the save went wrong. */
    val exportStatus: ExportStatus? = null,
    /** Which of the save's exports [exportStatus] is, where there are several. */
    val exportStep: ExportStep? = null,
    /** Nothing here can be edited: the editor closes once its error is read. */
    val isBroken: Boolean = false,
    /** How many media were left out because they couldn't be opened or played; the screen says each time it grows. */
    val skipped: Int = 0,
    /** The editor is done, saved or left: the ViewModel closes it. */
    val isClosed: Boolean = false,
) : State {

    /** The media on screen. */
    val current: EditorItem? get() = items.firstOrNull { it.id == currentId }

    /** Several media at once: they have a list, and the editor asks before a change or a way out that concerns all. */
    val isBatch: Boolean get() = items.size > 1

    /** Null until the current media is copied and inspected, or the saved wallpaper is read. */
    val media: PreparedMedia? get() = current?.media
    val trim: ClipRange get() = current?.trim ?: ClipRange(startMs = 0, endMs = 0)
    val isOptimised: Boolean get() = current?.isOptimised ?: false
    val tint: TintChoice get() = current?.tint ?: TintChoice()

    /** Whether the current media's trim, tint or original / optimised choice differs from what it opened with. */
    val hasEdits: Boolean get() = current?.hasEdits ?: false

    /** Every media is ready: until then there is nothing whole to save. */
    val canSave: Boolean get() = items.isNotEmpty() && items.all { it.media != null } && save == null
}

/**
 * One media in the editor. [id] is also its scratch slot.
 */
internal data class EditorItem(
    val id: Int,
    /** Null until the picked file is copied and inspected, or the saved wallpaper is read. */
    val media: PreparedMedia? = null,
    /** The part of the video the wallpaper keeps: all of it once it is prepared, `0..0` if its length is unknown. */
    val trim: ClipRange = ClipRange(startMs = 0, endMs = 0),
    /**
     * Optimised: only a cropped and trimmed export of the video is kept, which can't be edited again.
     * Original, the default: the video is kept as it is and cropped while it plays.
     */
    val isOptimised: Boolean = false,
    /** The colour the wallpaper is seen through, and whether it is. */
    val tint: TintChoice = TintChoice(),
) {
    val isVideo: Boolean get() = media?.type == MediaType.VIDEO

    /** Whether the trim, the tint or the original / optimised choice differs from what the editor opened with. */
    val hasEdits: Boolean
        get() = media != null && (trim != media.initialTrim || isOptimised || tint.tint != media.edited?.tint)

    /** The tint it opened with: none for a new wallpaper, also one still being copied. */
    val initialTint: TintChoice get() = media?.initialTint ?: TintChoice()

    /** Back to the trim, the tint and the choice it opened with. */
    fun reset(): EditorItem =
        copy(trim = media?.initialTrim ?: trim, isOptimised = false, tint = media?.initialTint ?: tint)
}

/**
 * A new wallpaper keeps the whole video until the user moves a handle; an edited one starts from its trim. A saved
 * clip without an end of its own plays to the video's end (a catalog download is saved so, whole): the bar shows it
 * up to there, not as nothing.
 */
internal val PreparedMedia.initialTrim: ClipRange
    get() {
        val clip = edited?.clip ?: return ClipRange(startMs = 0, endMs = mediaInfo.durationMs)
        return if (clip.endMsOrNull == null) clip.copy(endMs = mediaInfo.durationMs) else clip
    }

/** A new wallpaper has no tint; an edited one starts from its own, the picker at its colour. */
internal val PreparedMedia.initialTint: TintChoice
    get() = edited?.tint?.let { TintChoice(isOn = true, color = HsvColor.fromArgb(it.argb)) } ?: TintChoice()

/**
 * The tint as the editor holds it: the picker keeps its [color] while the tint [isOn] or off, so switching
 * it off and on again brings the same colour back.
 */
internal data class TintChoice(
    val isOn: Boolean = false,
    val color: HsvColor = DEFAULT_COLOR,
) {
    /** What the wallpaper gets: nothing while it is off, or as good as off, fully transparent. */
    val tint: Tint? get() = if (isOn) Tint(color.toArgb()).orNull() else null

    companion object {
        /**
         * What the first switch gives: black at 30 %, the picture a little darker, so that icons and widgets
         * read better. Black has no hue: the picker's hue thumb starts at a blue, away from the area's thumb in
         * its corner, and that is the tone a drag up the area's right side gives first.
         */
        val DEFAULT_COLOR = HsvColor(hue = 210f, saturation = 0f, value = 0f, alpha = 0.3f)
    }
}

/**
 * The trim with its start moved in to [positionMs]; null unless the playhead is inside the kept part, past its
 * start, and leaves it as long as the trim bar allows. The buttons only narrow the kept part: the handles widen it.
 */
internal fun ClipRange.withStartAt(positionMs: Long): ClipRange? =
    copy(startMs = positionMs).takeIf { positionMs > startMs && it.isLongEnough }

/** The trim with its end moved in to [positionMs]; the same rule as [withStartAt], before its end. */
internal fun ClipRange.withEndAt(positionMs: Long): ClipRange? =
    copy(endMs = positionMs).takeIf { positionMs < endMs && it.isLongEnough }

private val ClipRange.isLongEnough get() = endMs - startMs >= MIN_DURATION_MS

/**
 * The explanation of original and optimised. With [optimisesOnConfirm] it came on the first switch to
 * optimised, which waits for its OK.
 */
internal data class ProcessingInfo(val optimisesOnConfirm: Boolean = false)

/** What the editor of several media asks before it goes on. One at a time. */
internal sealed interface EditorQuestion {
    /**
     * The tint was switched ([isOn]) or the original / optimised choice made ([isOptimised]) for the media on
     * screen: for the others too? With [overwrites] some of them have a setting of their own that it would
     * replace: one the user gave it that the change would alter.
     */
    data class ApplyToAll(val change: SharedChange, val overwrites: Boolean) : EditorQuestion

    /** Undo the changes of the media on screen, or of all? */
    data object Reset : EditorQuestion

    /** Leave without saving any of them? */
    data object Discard : EditorQuestion

    /** Save them all, with the crops the screen gave? */
    data class Save(val framings: Map<Int, Framing>) : EditorQuestion

    /** Media [id] couldn't be exported or saved: leave it out, try again or stop? */
    data class SaveFailed(val id: Int, val error: Throwable) : EditorQuestion

    /** The media picked to add needs more room than the phone has. */
    data class NoSpace(val space: StorageSpace) : EditorQuestion
}

/** A setting that can go to every media at once. */
internal sealed interface SharedChange {
    data class TintSwitch(val isOn: Boolean) : SharedChange
    data class Optimised(val isOptimised: Boolean) : SharedChange
}

/** The [index]th of [total] exports of a save, from 1. */
internal data class ExportStep(val index: Int, val total: Int)

/**
 * A save of [drafts]. [exported] are those whose exports are made already: a save that is tried again after a
 * failure keeps them.
 */
internal data class SaveRequest(
    val drafts: List<WallpaperDraft>,
    val exported: Set<Int> = emptySet(),
    /** Counts the tries, so that the same drafts tried again are a new request. */
    val attempt: Int = 0,
)
