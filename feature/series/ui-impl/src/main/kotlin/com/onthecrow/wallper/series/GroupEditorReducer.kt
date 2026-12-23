package com.onthecrow.wallper.series

import com.onthecrow.wallper.core.designsystem.component.tint.TintChoice
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.mvi.Reducer
import com.onthecrow.wallper.wallpapers.model.withPreviews
import javax.inject.Inject

internal class GroupEditorReducer @Inject constructor() : Reducer<GroupEditorState, GroupEditorEvent> {
    override suspend fun reduce(state: GroupEditorState, event: GroupEditorEvent): GroupEditorState =
        when (event) {
            is GroupEditorEvent.OnWallpapersChanged -> state.copy(
                wallpapers = event.items.withPreviews(state.builtInPreviews),
            )
            is GroupEditorEvent.OnBuiltInPreviewLoaded -> {
                val previews = state.builtInPreviews + (event.wallpaper to event.path)
                state.copy(wallpapers = state.wallpapers.withPreviews(previews), builtInPreviews = previews)
            }
            is GroupEditorEvent.OnSwipeHintLoaded -> state.copy(showsSwipeHint = event.shows)
            is GroupEditorEvent.OnGroupLoaded -> state.copy(
                members = event.memberIds,
                slideDuration = event.slideDuration,
                transition = event.transition,
                shuffle = event.shuffle,
                tint = TintChoice.of(event.tint),
                isLoaded = true,
                stored = GroupSaveRequest(event.memberIds, event.slideDuration, event.transition, event.shuffle, TintChoice.of(event.tint).tint),
            )
            is GroupEditorEvent.OnTransitionsOffered -> if (!event.offered && state.step == GroupEditorStep.TRANSITION) {
                // The step closes under the user: back to the members.
                state.copy(offersTransitions = false, step = GroupEditorStep.ARRANGE, stepGoesBack = true)
            } else {
                state.copy(offersTransitions = event.offered)
            }
            // The members may have changed since the last time: they are read again.
            GroupEditorEvent.OnTransitionClick -> if (state.offersTransitions && state.step == GroupEditorStep.ARRANGE) {
                state.copy(step = GroupEditorStep.TRANSITION, stepGoesBack = false, previewSlides = null)
            } else {
                state
            }
            GroupEditorEvent.OnTransitionClose -> if (state.step == GroupEditorStep.TRANSITION) {
                state.copy(step = GroupEditorStep.ARRANGE, stepGoesBack = true, previewSlides = null)
            } else {
                state
            }
            is GroupEditorEvent.OnTransitionEffectPick -> state.copy(transition = state.transition.copy(effect = event.effect))
            is GroupEditorEvent.OnTransitionDurationPick ->
                state.copy(transition = state.transition.copy(durationMs = SlideTransition.duration(event.durationMs)))
            is GroupEditorEvent.OnPreviewSlidesLoaded ->
                if (state.step == GroupEditorStep.TRANSITION) state.copy(previewSlides = event.slides) else state
            is GroupEditorEvent.OnWallpaperClick -> state.copy(
                picked = if (event.id in state.picked) state.picked - event.id else state.picked + event.id,
            )
            GroupEditorEvent.OnPickConfirm -> state.confirmPick()
            GroupEditorEvent.OnPickCancel -> state.copy(step = GroupEditorStep.ARRANGE, stepGoesBack = true, picked = emptySet())
            GroupEditorEvent.OnAddClick -> if (state.step == GroupEditorStep.ARRANGE) state.copy(isAddDialogShown = true) else state
            GroupEditorEvent.OnAddDismiss -> state.copy(isAddDialogShown = false)
            GroupEditorEvent.OnAddExistingClick -> state.copy(
                isAddDialogShown = false,
                step = GroupEditorStep.PICK,
                stepGoesBack = false,
                picked = state.members.toSet(),
            )
            // The screen opens the picker.
            GroupEditorEvent.OnAddFromGalleryClick -> state.copy(isAddDialogShown = false)
            // At the end, as picked later. One that is a member already (the same id told twice) stays where it is.
            is GroupEditorEvent.OnWallpaperAdded -> state.copy(
                members = if (event.id in state.members) state.members else state.members + event.id,
                added = state.added + event.id,
            )
            is GroupEditorEvent.OnSpaceShort -> state.copy(spaceShort = event.space)
            GroupEditorEvent.OnSpaceShortDismiss -> state.copy(spaceShort = null)
            // Wallpapers made for a group that isn't saved: the user says whether they stay.
            GroupEditorEvent.OnCloseClick -> when {
                state.leave != null -> state
                state.added.isNotEmpty() -> state.copy(asksAboutAdded = true)
                else -> state.copy(leave = GroupLeave())
            }
            GroupEditorEvent.OnLeaveKeepClick -> state.copy(asksAboutAdded = false, leave = GroupLeave())
            GroupEditorEvent.OnLeaveDeleteClick -> state.copy(asksAboutAdded = false, leave = GroupLeave(state.added.toList()))
            GroupEditorEvent.OnLeaveDismiss -> state.copy(asksAboutAdded = false)
            is GroupEditorEvent.OnMemberRemove -> state.copy(members = state.members - event.id)
            is GroupEditorEvent.OnMembersReorder -> state.copy(members = event.memberIds)
            is GroupEditorEvent.OnDurationPick -> state.copy(slideDuration = event.duration)
            GroupEditorEvent.OnShuffleClick -> state.copy(shuffle = !state.shuffle)
            GroupEditorEvent.OnTintClick -> if (state.step == GroupEditorStep.ARRANGE) {
                state.copy(step = GroupEditorStep.TINT, stepGoesBack = false)
            } else {
                state
            }
            GroupEditorEvent.OnTintClose -> if (state.step == GroupEditorStep.TINT) {
                state.copy(step = GroupEditorStep.ARRANGE, stepGoesBack = true, tintNotice = false)
            } else {
                state
            }
            GroupEditorEvent.OnTintToggle -> if (state.tint.isOn) {
                state.copy(tint = state.tint.copy(isOn = false))
            } else {
                state.switchTintOn()
            }
            // Only the colour: the switch says whether the series has the tint.
            is GroupEditorEvent.OnTintColorChange -> state.copy(tint = state.tint.copy(color = event.color))
            is GroupEditorEvent.OnTintNoticeConfirm -> if (state.tintNotice) {
                state.copy(
                    tint = state.tint.copy(isOn = true),
                    tintNotice = false,
                    isTintNoticeDue = state.isTintNoticeDue && !event.dontShowAgain,
                )
            } else {
                state
            }
            GroupEditorEvent.OnTintNoticeDismiss -> state.copy(tintNotice = false)
            is GroupEditorEvent.OnTintNoticeLoaded -> state.copy(isTintNoticeDue = event.isDue)
            GroupEditorEvent.OnSaveClick -> if (state.canSave) state.copy(save = state.saveRequest(closes = true)) else state
            // Nothing to save it with counts as a save that failed: the editor waits for an end.
            GroupEditorEvent.OnHostSave -> if (state.canSave) {
                state.copy(save = state.saveRequest(closes = false))
            } else {
                state.copy(failedRuns = state.failedRuns + 1)
            }
            // What was made for it from the gallery is its own now.
            GroupEditorEvent.OnHostSaved -> state.copy(
                save = null,
                savedRuns = state.savedRuns + 1,
                added = emptySet(),
                stored = state.save?.copy(closes = true) ?: state.stored,
            )
            GroupEditorEvent.OnSaveFailed -> state.copy(save = null, failedRuns = state.failedRuns + 1)
            is GroupEditorEvent.OnMediaPicked,
            GroupEditorEvent.OnUnsupportedMediaPicked,
            is GroupEditorEvent.OnMemberEditClick,
            is GroupEditorEvent.OnMemberSettingsClick -> state
        }

    private fun GroupEditorState.saveRequest(closes: Boolean) =
        GroupSaveRequest(memberItems.map { it.id }, slideDuration, transition, shuffle, tint.tint, closes)

    /** The series' tint on; first the notice of what it does, while that is due. */
    private fun GroupEditorState.switchTintOn(): GroupEditorState =
        if (isTintNoticeDue) copy(tintNotice = true) else copy(tint = tint.copy(isOn = true))

    /** Members keep their order; the newly picked ones follow, in the list's order. Then back to the members. */
    private fun GroupEditorState.confirmPick(): GroupEditorState {
        if (!canConfirmPick) return this
        val kept = members.filter { it in picked }
        val added = pickable.map { it.id }.filter { it in picked && it !in kept }
        return copy(
            step = GroupEditorStep.ARRANGE,
            stepGoesBack = true,
            members = kept + added,
            picked = emptySet(),
        )
    }
}
