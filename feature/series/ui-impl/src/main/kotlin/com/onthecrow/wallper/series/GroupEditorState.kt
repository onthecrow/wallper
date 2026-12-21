package com.onthecrow.wallper.series

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.wallpapers.domain.SwipeHintMemory
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.model.WallpaperItem

/**
 * A group being made or edited. It opens on its members ([GroupEditorStep.ARRANGE]), none yet in a new one:
 * taken out, more added, the time each one shows chosen. More come from the wallpapers there are, ticked on a
 * step of their own ([GroupEditorStep.PICK]), or from the gallery through the editor ([added]). The transition
 * between them is chosen on a step of its own too ([GroupEditorStep.TRANSITION]), where they play.
 */
internal data class GroupEditorState(
    val isNew: Boolean = true,
    val step: GroupEditorStep = GroupEditorStep.ARRANGE,
    /**
     * The last change of [step] went back, as a screen closes: the steps slide the way the app's screens do
     * when one is closed. Opening a step goes on.
     */
    val stepGoesBack: Boolean = false,
    /** False until an edited group is read; a new one has nothing to read. */
    val isLoaded: Boolean = isNew,
    /**
     * Every wallpaper that can be a member, in the list's order: no groups, no built-in this device can't draw.
     * The user's own come first, in the main list's order.
     */
    val wallpapers: List<WallpaperItem> = emptyList(),
    /** Previews rendered so far, kept apart from [wallpapers] so that they survive list updates. */
    val builtInPreviews: Map<BuiltInWallpaper, String> = emptyMap(),
    /** The wallpapers ticked on the pick step. */
    val picked: Set<Int> = emptySet(),
    /** The group as it will be saved, in order. */
    val members: List<Int> = emptyList(),
    val slideDuration: SlideDuration = SlideDuration.DEFAULT,
    /** The members show in a random order, each once before any shows again, not in theirs. */
    val shuffle: Boolean = false,
    /** The series' own tint, which every member shows through in place of its own. */
    val tint: GroupTint = GroupTint(),
    /** Switching the tint on still says what it does first ([tintNotice]); false until that is read. */
    val isTintNoticeDue: Boolean = false,
    /** The notice is on screen: the tint waits for its OK. */
    val tintNotice: Boolean = false,
    /** How one member comes in after another; kept as it was read where it isn't offered. */
    val transition: SlideTransition = SlideTransition.NONE,
    /** Series blend their slides here: they change on one GL thread they share (`SeriesSwitch.SHARED_GL`). */
    val offersTransitions: Boolean = false,
    /**
     * The first [PREVIEW_MEMBERS] members as the engines take them, which the transition step plays one into
     * the other and back; null until they are read.
     */
    val previewSlides: List<WallpaperSpec>? = null,
    /**
     * Whether the members show the «swipe aside» hint: on the first few visits only ([SwipeHintMemory]). Null
     * until it is known: the members wait for it, as a list doesn't show what comes in above its first item.
     */
    val showsSwipeHint: Boolean? = null,
    /** «Add wallpaper» asks where from: the wallpapers there are, or the gallery. */
    val isAddDialogShown: Boolean = false,
    /**
     * The wallpapers made from the gallery for this group, on this visit. They are wallpapers of their own;
     * leaving without saving the group asks whether they stay ([asksAboutAdded]).
     */
    val added: Set<Int> = emptySet(),
    /** Leaving asks whether the wallpapers made for the group stay or go with it. */
    val asksAboutAdded: Boolean = false,
    /** The media picked for the group needs more room than the phone has. */
    val spaceShort: StorageSpace? = null,
    /** The group as it was read, or as the editor last saved it; null for a new one, which is all changes. */
    val stored: GroupSaveRequest? = null,
    /** The save under way, until it fails; the screen closes once it succeeds, unless the editor asked for it. */
    val save: GroupSaveRequest? = null,
    /** How many saves the editor asked for have ended well, and how many saves failed: whoever waits sees it end. */
    val savedRuns: Int = 0,
    val failedRuns: Int = 0,
    /** The screen is left without saving: the ViewModel deletes what goes with it and closes it. */
    val leave: GroupLeave? = null,
) : State {

    /** What the pick step offers: every wallpaper that can be a member. */
    val pickable: List<WallpaperItem> get() = wallpapers

    /** The members that still exist, in order. */
    val memberItems: List<WallpaperItem>
        get() = members.mapNotNull { id -> wallpapers.firstOrNull { it.id == id } }

    val canSave: Boolean get() = memberItems.size >= MIN_MEMBERS && save == null

    /** Anything differs from the group as it is stored. Its members as the user left them, also one that is gone. */
    val hasChanges: Boolean
        get() = isLoaded && GroupSaveRequest(members, slideDuration, transition, shuffle, tint.tint) != stored

    /** The pick step goes on with anything ticked; whether there are enough for a series is Save's to say. */
    val canConfirmPick: Boolean get() = picked.isNotEmpty()

    /** The members can show: the group is read and so is whether the hint shows. */
    val isArrangeReady: Boolean get() = isLoaded && showsSwipeHint != null

    companion object {
        const val MIN_MEMBERS = Wallpaper.Group.MIN_MEMBERS

        /** A transition shows between two wallpapers: the first two, whatever follows them. */
        const val PREVIEW_MEMBERS = 2

        fun initial(groupId: Int?) = GroupEditorState(isNew = groupId == null)
    }
}

internal enum class GroupEditorStep { PICK, ARRANGE, TRANSITION, TINT }

/**
 * A series' tint as its screen holds it: the picker keeps its [color] while the tint [isOn] or off, so
 * switching it off and on again brings the same colour back. As the editor's tint of one wallpaper.
 */
internal data class GroupTint(
    val isOn: Boolean = false,
    val color: HsvColor = DEFAULT_COLOR,
) {
    /** What the series gets: nothing while it is off, or as good as off, fully transparent. */
    val tint: Tint? get() = if (isOn) Tint(color.toArgb()).orNull() else null

    companion object {
        /** What the first switch gives: black at 30 %, as the editor's. */
        val DEFAULT_COLOR = HsvColor(hue = 210f, saturation = 0f, value = 0f, alpha = 0.3f)

        fun of(tint: Tint?): GroupTint = tint?.let { GroupTint(isOn = true, color = HsvColor.fromArgb(it.argb)) } ?: GroupTint()
    }
}

/** Leaving without saving; [deleteIds] are the wallpapers made for the group that go with it. */
internal data class GroupLeave(val deleteIds: List<Int> = emptyList())

internal data class GroupSaveRequest(
    val memberIds: List<Int>,
    val slideDuration: SlideDuration,
    val transition: SlideTransition,
    val shuffle: Boolean = false,
    val tint: Tint? = null,
    /** The screen closes once it is saved. Not when the editor saves all it has open: that closes itself. */
    val closes: Boolean = true,
)
