package com.onthecrow.wallper.series

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.core.model.TransitionEffect
import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.wallpapers.model.WallpaperItem

internal sealed interface GroupEditorEvent : Event {
    // User actions
    /** Ticks or unticks a wallpaper on the pick step. */
    data class OnWallpaperClick(val id: Int) : GroupEditorEvent
    /** The pick is done: new members join at the end, unticked ones leave. */
    data object OnPickConfirm : GroupEditorEvent
    /** Back from adding to an existing set of members: nothing changes. */
    data object OnPickCancel : GroupEditorEvent
    /** «Add wallpaper»: asks where from, every time. */
    data object OnAddClick : GroupEditorEvent
    data object OnAddDismiss : GroupEditorEvent
    /** From the wallpapers there are: the pick step, the members ticked. */
    data object OnAddExistingClick : GroupEditorEvent
    /** From the gallery: the screen opens the system's picker. */
    data object OnAddFromGalleryClick : GroupEditorEvent
    /** Media picked in the gallery: the editor opens with it, and what it saves joins the group. */
    data class OnMediaPicked(val uris: List<String>) : GroupEditorEvent
    data object OnSpaceShortDismiss : GroupEditorEvent
    /** Leaving without saving: the wallpapers made for the group stay as wallpapers of their own. */
    data object OnLeaveKeepClick : GroupEditorEvent
    /** Leaving without saving: the wallpapers made for the group go too. */
    data object OnLeaveDeleteClick : GroupEditorEvent
    /** Not leaving after all. */
    data object OnLeaveDismiss : GroupEditorEvent
    data class OnMemberRemove(val id: Int) : GroupEditorEvent
    /** A member's pencil: its editor. */
    data class OnMemberEditClick(val id: Int) : GroupEditorEvent
    /** A built-in member's pencil: its settings. */
    data class OnMemberSettingsClick(val wallpaper: BuiltInWallpaper) : GroupEditorEvent
    /** A member dragged to another place: the members in their new order. */
    data class OnMembersReorder(val memberIds: List<Int>) : GroupEditorEvent
    data class OnDurationPick(val duration: SlideDuration) : GroupEditorEvent
    /** The bar's shuffle button: a random order, or the members' own again. */
    data object OnShuffleClick : GroupEditorEvent
    /** The bar's tint button: the tint's step, where the series' tint is switched and coloured. */
    data object OnTintClick : GroupEditorEvent
    /** Back from the tint's step to the members, with the tint chosen there. */
    data object OnTintClose : GroupEditorEvent
    /** The tint's switch; switching it on may say first what it does. */
    data object OnTintToggle : GroupEditorEvent
    /** A touch on the picker: the tint's colour, whether it is on or off; only the switch switches it. */
    data class OnTintColorChange(val color: HsvColor) : GroupEditorEvent
    /** OK on the notice: the tint is on. With [dontShowAgain] it isn't shown before the next one. */
    data class OnTintNoticeConfirm(val dontShowAgain: Boolean) : GroupEditorEvent
    /** Back or Cancel on the notice: the tint stays off. */
    data object OnTintNoticeDismiss : GroupEditorEvent
    /** Opens the transition's step, where the members play through it. */
    data object OnTransitionClick : GroupEditorEvent
    /** Back from the transition's step to the members, with the transition chosen there. */
    data object OnTransitionClose : GroupEditorEvent
    data class OnTransitionEffectPick(val effect: TransitionEffect) : GroupEditorEvent
    data class OnTransitionDurationPick(val durationMs: Long) : GroupEditorEvent
    data object OnSaveClick : GroupEditorEvent
    /** Leaves without saving; with wallpapers made for the group it asks about them first. */
    data object OnCloseClick : GroupEditorEvent

    // Internal events
    data class OnWallpapersChanged(val items: List<WallpaperItem>) : GroupEditorEvent
    data class OnBuiltInPreviewLoaded(val wallpaper: BuiltInWallpaper, val path: String) : GroupEditorEvent
    data class OnGroupLoaded(
        val memberIds: List<Int>,
        val slideDuration: SlideDuration,
        val transition: SlideTransition,
        val shuffle: Boolean = false,
        val tint: Tint? = null,
    ) : GroupEditorEvent
    data class OnTintNoticeLoaded(val isDue: Boolean) : GroupEditorEvent
    data class OnTransitionsOffered(val offered: Boolean) : GroupEditorEvent
    data class OnPreviewSlidesLoaded(val slides: List<WallpaperSpec>) : GroupEditorEvent
    data class OnSwipeHintLoaded(val shows: Boolean) : GroupEditorEvent

    /** The editor saved a wallpaper made for this group: a member, at the end. */
    data class OnWallpaperAdded(val id: Int) : GroupEditorEvent
    /** The picked media doesn't fit: the editor doesn't open. */
    data class OnSpaceShort(val space: StorageSpace) : GroupEditorEvent

    // One-off effects, handled by the screen
    data object OnSaveFailed : GroupEditorEvent
    /** The editor saves all it has open: this series too, and the screen stays the editor's. */
    data object OnHostSave : GroupEditorEvent
    /** A save the editor asked for is done. */
    data object OnHostSaved : GroupEditorEvent
    /** None of the picked media can be opened. */
    data object OnUnsupportedMediaPicked : GroupEditorEvent
}
