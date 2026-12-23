package com.onthecrow.wallper.series

import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.designsystem.component.tint.TintChoice
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.TransitionEffect
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GroupEditorReducerTest {

    private val reducer = GroupEditorReducer()
    private val items = (1..4).map { WallpaperItem(it, "picture-$it", isActive = false) }
    private val listed = GroupEditorState(wallpapers = items)

    @Test
    fun `a group opens on its members, a new one with none, an edited one once it is read`() {
        val new = GroupEditorState.initial(groupId = null)
        val edited = GroupEditorState.initial(groupId = 3)

        assertEquals(GroupEditorStep.ARRANGE, new.step)
        assertTrue(new.isLoaded)
        assertTrue(new.members.isEmpty())
        assertEquals(GroupEditorStep.ARRANGE, edited.step)
        assertFalse(edited.isLoaded)
    }

    @Test
    fun `picked wallpapers become the members in the list's order`() = runTest {
        var state = listed
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(3))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(1))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(2))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(2))

        state = reducer.reduce(state, GroupEditorEvent.OnPickConfirm)

        assertEquals(GroupEditorStep.ARRANGE, state.step)
        assertEquals(listOf(1, 3), state.members)
        assertEquals(emptySet(), state.picked)
    }

    @Test
    fun `with nothing ticked there is nothing to confirm, and one is enough`() = runTest {
        assertSame(listed, reducer.reduce(listed, GroupEditorEvent.OnPickConfirm))

        val one = reducer.reduce(listed, GroupEditorEvent.OnWallpaperClick(2))
        assertTrue(one.canConfirmPick)
        assertEquals(listOf(2), reducer.reduce(one, GroupEditorEvent.OnPickConfirm).members)
    }

    @Test
    fun `add asks where from every time, and only from the members`() = runTest {
        val asked = reducer.reduce(listed, GroupEditorEvent.OnAddClick)
        assertTrue(asked.isAddDialogShown)
        assertEquals(GroupEditorStep.ARRANGE, asked.step)
        assertFalse(reducer.reduce(asked, GroupEditorEvent.OnAddDismiss).isAddDialogShown)
        assertFalse(reducer.reduce(asked, GroupEditorEvent.OnAddFromGalleryClick).isAddDialogShown)

        val picking = reducer.reduce(asked, GroupEditorEvent.OnAddExistingClick)
        assertFalse(picking.isAddDialogShown)
        assertEquals(GroupEditorStep.PICK, picking.step)
        assertSame(picking, reducer.reduce(picking, GroupEditorEvent.OnAddClick))
    }

    @Test
    fun `wallpapers made from the gallery join at the end, once each`() = runTest {
        var state = listed.copy(members = listOf(3))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperAdded(7))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperAdded(8))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperAdded(7))

        assertEquals(listOf(3, 7, 8), state.members)
        assertEquals(setOf(7, 8), state.added)
    }

    @Test
    fun `leaving a group that isn't saved asks about the wallpapers made for it`() = runTest {
        assertEquals(GroupLeave(), reducer.reduce(listed, GroupEditorEvent.OnCloseClick).leave)

        val added = reducer.reduce(listed, GroupEditorEvent.OnWallpaperAdded(7))
        val asked = reducer.reduce(added, GroupEditorEvent.OnCloseClick)
        assertTrue(asked.asksAboutAdded)
        assertNull(asked.leave)

        assertNull(reducer.reduce(asked, GroupEditorEvent.OnLeaveDismiss).leave)
        assertFalse(reducer.reduce(asked, GroupEditorEvent.OnLeaveDismiss).asksAboutAdded)
        assertEquals(GroupLeave(), reducer.reduce(asked, GroupEditorEvent.OnLeaveKeepClick).leave)
        assertEquals(GroupLeave(listOf(7)), reducer.reduce(asked, GroupEditorEvent.OnLeaveDeleteClick).leave)
    }

    @Test
    fun `adding keeps the members' order, new ones follow and unticked ones leave`() = runTest {
        val arranged = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(3, 1))

        var state = reducer.reduce(arranged, GroupEditorEvent.OnAddExistingClick)
        assertEquals(GroupEditorStep.PICK, state.step)
        assertEquals(setOf(3, 1), state.picked)
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(1))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(4))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(2))
        state = reducer.reduce(state, GroupEditorEvent.OnPickConfirm)

        assertEquals(listOf(3, 2, 4), state.members)
    }

    @Test
    fun `back from adding changes nothing`() = runTest {
        val arranged = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(3, 1))
        val adding = reducer.reduce(reducer.reduce(arranged, GroupEditorEvent.OnAddExistingClick), GroupEditorEvent.OnWallpaperClick(4))

        val state = reducer.reduce(adding, GroupEditorEvent.OnPickCancel)

        // Only the way it slides: back.
        assertEquals(arranged.copy(stepGoesBack = true), state)
    }

    @Test
    fun `the pick step slides on as it opens and back as it closes, confirmed or not`() = runTest {
        var state = reducer.reduce(listed, GroupEditorEvent.OnAddExistingClick)
        assertEquals(GroupEditorStep.PICK, state.step)
        assertFalse(state.stepGoesBack)

        state = reducer.reduce(state, GroupEditorEvent.OnWallpaperClick(3))
        state = reducer.reduce(state, GroupEditorEvent.OnPickConfirm)
        assertEquals(GroupEditorStep.ARRANGE, state.step)
        assertTrue(state.stepGoesBack)

        state = reducer.reduce(state, GroupEditorEvent.OnAddExistingClick)
        assertFalse(state.stepGoesBack)
        state = reducer.reduce(state, GroupEditorEvent.OnPickCancel)
        assertTrue(state.stepGoesBack)
    }

    @Test
    fun `members dropped in a new order keep it`() = runTest {
        val arranged = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(3, 1, 2))

        val state = reducer.reduce(arranged, GroupEditorEvent.OnMembersReorder(listOf(1, 2, 3)))

        assertEquals(listOf(1, 2, 3), state.members)
    }

    @Test
    fun `a swiped member leaves`() = runTest {
        val arranged = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(3, 1, 2))

        assertEquals(listOf(3, 2), reducer.reduce(arranged, GroupEditorEvent.OnMemberRemove(1)).members)
    }

    @Test
    fun `save waits for two members and saves them with the time`() = runTest {
        val one = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(2))
        assertSame(one, reducer.reduce(one, GroupEditorEvent.OnSaveClick))

        val two = reducer.reduce(one.copy(members = listOf(2, 4)), GroupEditorEvent.OnDurationPick(SlideDuration.ON_WAKE))
        val saving = reducer.reduce(two, GroupEditorEvent.OnSaveClick)

        assertEquals(GroupSaveRequest(listOf(2, 4), SlideDuration.ON_WAKE, SlideTransition.NONE), saving.save)
        assertFalse(saving.canSave)
        assertNull(reducer.reduce(saving, GroupEditorEvent.OnSaveFailed).save)
    }

    @Test
    fun `a member deleted meanwhile is neither shown nor saved`() = runTest {
        val arranged = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(2, 9, 4))

        val saving = reducer.reduce(arranged, GroupEditorEvent.OnSaveClick)

        assertEquals(listOf(2, 4), saving.memberItems.map { it.id })
        assertEquals(listOf(2, 4), saving.save?.memberIds)
    }

    @Test
    fun `everything that can be a member is offered, built-ins too`() = runTest {
        val blackHole = WallpaperItem(9, null, false, BuiltInWallpaper.BLACK_HOLE)
        val state = reducer.reduce(GroupEditorState(), GroupEditorEvent.OnWallpapersChanged(items + blackHole))

        assertEquals(items + blackHole, state.pickable)
    }

    @Test
    fun `a rendered preview becomes the built-in's picture and survives list updates`() = runTest {
        val blackHole = WallpaperItem(9, null, false, BuiltInWallpaper.BLACK_HOLE)
        var state = reducer.reduce(GroupEditorState(), GroupEditorEvent.OnWallpapersChanged(listOf(blackHole)))

        state = reducer.reduce(state, GroupEditorEvent.OnBuiltInPreviewLoaded(BuiltInWallpaper.BLACK_HOLE, "previews/bh.png"))
        state = reducer.reduce(state, GroupEditorEvent.OnWallpapersChanged(listOf(blackHole)))

        assertEquals("previews/bh.png", state.wallpapers.single().picturePath)
    }

    @Test
    fun `the transition's step opens only where transitions are offered, and back from it keeps the pick`() = runTest {
        val arranging = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(1, 2))
        assertSame(arranging, reducer.reduce(arranging, GroupEditorEvent.OnTransitionClick))

        var state = reducer.reduce(arranging, GroupEditorEvent.OnTransitionsOffered(true))
        state = reducer.reduce(state, GroupEditorEvent.OnTransitionClick)
        assertEquals(GroupEditorStep.TRANSITION, state.step)
        assertNull(state.previewSlides)

        state = reducer.reduce(state, GroupEditorEvent.OnTransitionEffectPick(TransitionEffect.RIPPLE))
        state = reducer.reduce(state, GroupEditorEvent.OnTransitionDurationPick(60_000))
        state = reducer.reduce(state, GroupEditorEvent.OnTransitionClose)

        assertEquals(GroupEditorStep.ARRANGE, state.step)
        assertEquals(SlideTransition(TransitionEffect.RIPPLE, SlideTransition.MAX_DURATION_MS), state.transition)
    }

    @Test
    fun `the transition's step slides on as it opens and back as it closes, also when it is taken away`() = runTest {
        val arranging = listed.copy(step = GroupEditorStep.ARRANGE, members = listOf(1, 2), offersTransitions = true, stepGoesBack = true)

        var state = reducer.reduce(arranging, GroupEditorEvent.OnTransitionClick)
        assertFalse(state.stepGoesBack)
        state = reducer.reduce(state, GroupEditorEvent.OnTransitionClose)
        assertTrue(state.stepGoesBack)

        state = reducer.reduce(reducer.reduce(state, GroupEditorEvent.OnTransitionClick), GroupEditorEvent.OnTransitionsOffered(false))
        assertEquals(GroupEditorStep.ARRANGE, state.step)
        assertTrue(state.stepGoesBack)
    }

    @Test
    fun `slides read for a step that was left are dropped`() = runTest {
        val arranging = listed.copy(step = GroupEditorStep.ARRANGE, offersTransitions = true)

        val state = reducer.reduce(arranging, GroupEditorEvent.OnPreviewSlidesLoaded(emptyList()))

        assertNull(state.previewSlides)
    }

    @Test
    fun `the save takes the transition along`() = runTest {
        val state = listed.copy(
            step = GroupEditorStep.ARRANGE,
            members = listOf(1, 2),
            transition = SlideTransition(TransitionEffect.LUMA, 800),
        )

        val saving = reducer.reduce(state, GroupEditorEvent.OnSaveClick)

        assertEquals(SlideTransition(TransitionEffect.LUMA, 800), saving.save?.transition)
    }

    @Test
    fun `the tint's step opens from the members and closes back to them`() = runTest {
        val open = reducer.reduce(listed, GroupEditorEvent.OnTintClick)
        assertEquals(GroupEditorStep.TINT, open.step)
        assertFalse(open.stepGoesBack)

        val closed = reducer.reduce(open, GroupEditorEvent.OnTintClose)
        assertEquals(GroupEditorStep.ARRANGE, closed.step)
        assertTrue(closed.stepGoesBack)
        assertSame(listed, reducer.reduce(listed, GroupEditorEvent.OnTintClose))
    }

    @Test
    fun `the tint switches on and off, keeping its colour, and the picker only colours it`() = runTest {
        val green = HsvColor(hue = 120f, saturation = 1f, value = 1f, alpha = 0.5f)

        val on = reducer.reduce(listed, GroupEditorEvent.OnTintToggle)
        assertEquals(TintChoice(isOn = true), on.tint)
        assertEquals(Tint(0x4D000000), on.tint.tint)

        val coloured = reducer.reduce(on, GroupEditorEvent.OnTintColorChange(green))
        val off = reducer.reduce(coloured, GroupEditorEvent.OnTintToggle)
        assertNull(off.tint.tint)
        assertEquals(green, reducer.reduce(off, GroupEditorEvent.OnTintToggle).tint.color)

        // A colour picked while it is off is kept for when it is switched on.
        assertEquals(TintChoice(isOn = false, color = green), reducer.reduce(listed, GroupEditorEvent.OnTintColorChange(green)).tint)
    }

    @Test
    fun `while the notice is due the tint waits for its OK, and the picker never asks`() = runTest {
        val green = HsvColor(hue = 120f, saturation = 1f, value = 1f, alpha = 0.5f)
        val due = reducer.reduce(listed, GroupEditorEvent.OnTintNoticeLoaded(isDue = true))

        val coloured = reducer.reduce(due, GroupEditorEvent.OnTintColorChange(green))
        assertFalse(coloured.tintNotice)
        assertFalse(coloured.tint.isOn)

        val asked = reducer.reduce(coloured, GroupEditorEvent.OnTintToggle)
        assertTrue(asked.tintNotice)
        assertFalse(asked.tint.isOn)

        val dismissed = reducer.reduce(asked, GroupEditorEvent.OnTintNoticeDismiss)
        assertFalse(dismissed.tint.isOn)
        assertFalse(dismissed.tintNotice)

        val confirmed = reducer.reduce(asked, GroupEditorEvent.OnTintNoticeConfirm(dontShowAgain = false))
        assertEquals(TintChoice(isOn = true, color = green), confirmed.tint)
        // Shown again the next time, unless the user said not to.
        assertTrue(confirmed.isTintNoticeDue)
        assertFalse(reducer.reduce(asked, GroupEditorEvent.OnTintNoticeConfirm(dontShowAgain = true)).isTintNoticeDue)

        // Switching off never asks.
        assertFalse(reducer.reduce(confirmed, GroupEditorEvent.OnTintToggle).tintNotice)
    }

    @Test
    fun `the save takes the tint along, and none while it is off`() = runTest {
        val arranged = listed.copy(members = listOf(1, 2))

        val tinted = reducer.reduce(arranged, GroupEditorEvent.OnTintToggle)
        assertEquals(Tint(0x4D000000), reducer.reduce(tinted, GroupEditorEvent.OnSaveClick).save?.tint)
        assertNull(reducer.reduce(arranged, GroupEditorEvent.OnSaveClick).save?.tint)
    }

    @Test
    fun `a series read has no changes until something of it differs, and none again once that is undone or saved`() = runTest {
        val read = reducer.reduce(
            GroupEditorState(isNew = false, wallpapers = items),
            GroupEditorEvent.OnGroupLoaded(listOf(1, 2, 3), SlideDuration.DEFAULT, SlideTransition.NONE),
        )
        assertFalse(GroupEditorState(isNew = false).hasChanges)
        assertFalse(read.hasChanges)

        val reordered = reducer.reduce(read, GroupEditorEvent.OnMembersReorder(listOf(2, 1, 3)))
        assertTrue(reordered.hasChanges)
        assertFalse(reducer.reduce(reordered, GroupEditorEvent.OnMembersReorder(listOf(1, 2, 3))).hasChanges)

        val shuffled = reducer.reduce(read, GroupEditorEvent.OnShuffleClick)
        assertTrue(shuffled.hasChanges)
        assertTrue(reducer.reduce(read, GroupEditorEvent.OnMemberRemove(3)).hasChanges)

        val saved = reducer.reduce(reducer.reduce(shuffled, GroupEditorEvent.OnHostSave), GroupEditorEvent.OnHostSaved)
        assertFalse(saved.hasChanges)
    }
}
