@file:OptIn(ExperimentalMaterial3Api::class)

package com.onthecrow.wallper.series

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.withoutVisualEffect
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import com.onthecrow.wallper.core.designsystem.component.EditorListButton
import com.onthecrow.wallper.core.designsystem.component.SaveBar
import com.onthecrow.wallper.editor.EditorHost
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import kotlinx.coroutines.launch
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestState
import com.onthecrow.wallper.core.designsystem.component.suggest.suggest
import com.onthecrow.wallper.core.designsystem.component.suggest.suggestWhen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.onthecrow.wallper.core.designsystem.component.NotEnoughSpaceDialog
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.core.designsystem.component.FAB
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.TransitionEffect
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.series.ui.R
import com.onthecrow.wallper.wallpapers.view.CornerEditButton
import com.onthecrow.wallper.wallpapers.view.KindLabel
import com.onthecrow.wallper.wallpapers.view.WallpaperCard
import com.onthecrow.wallper.wallpapers.view.WallpaperPicture
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first

/**
 * Makes or edits a series: the pick step (the list's cards, ticked ones tinted), the arrange step (the
 * members in order, swiped aside to take them out; on a panel below them, the time each shows, the transition
 * where there are any, and save) and the transition's step ([TransitionStep]).
 */
@Composable
internal fun GroupEditorScreen(
    state: GroupEditorState,
    eventFlow: Flow<GroupEditorEvent>,
    onEvent: (GroupEditorEvent) -> Unit,
    modifier: Modifier = Modifier,
    host: EditorHost? = null,
) {
    // In the editor with several wallpapers open, leaving and saving are the editor's.
    val leavesWithEditor = host?.isBatch == true
    val onCloseClick = { if (leavesWithEditor) host?.onCloseClick() ?: Unit else onEvent(GroupEditorEvent.OnCloseClick) }
    val saveFailedMessage = stringResource(R.string.group_save_failed)
    val unsupportedFileMessage = stringResource(R.string.unsupported_file)
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(eventFlow) {
        eventFlow.collect { event ->
            // Its own coroutine: a snackbar waits until it is gone.
            when (event) {
                GroupEditorEvent.OnSaveFailed ->
                    launch { snackbarHostState.showSnackbar(saveFailedMessage, duration = SnackbarDuration.Long) }
                GroupEditorEvent.OnUnsupportedMediaPicked -> launch { snackbarHostState.showSnackbar(unsupportedFileMessage) }
                else -> Unit
            }
        }
    }
    // One or several: the editor makes a wallpaper of each, and each joins the series.
    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(EditorDestination.MAX_MEDIA),
    ) { uris ->
        if (uris.isNotEmpty()) onEvent(GroupEditorEvent.OnMediaPicked(uris.map { it.toString() }))
    }

    // Out here, not in the arrange step: that leaves the composition while more are picked, and coming back
    // the members are where they were.
    val memberListState = rememberLazyListState()

    // Back from adding, or from the transition, goes back to the members; otherwise it leaves, like the arrow.
    val backEvent = when (state.step) {
        GroupEditorStep.PICK -> GroupEditorEvent.OnPickCancel
        GroupEditorStep.TRANSITION -> GroupEditorEvent.OnTransitionClose
        GroupEditorStep.TINT -> GroupEditorEvent.OnTintClose
        GroupEditorStep.ARRANGE -> null
    }
    // With wallpapers made for the series, leaving asks about them first: the system's back too.
    BackHandler(enabled = backEvent != null || (!leavesWithEditor && state.added.isNotEmpty())) {
        backEvent?.let(onEvent) ?: onCloseClick()
    }

    if (state.isAddDialogShown) {
        AddToSeriesDialog(
            offersExisting = state.pickable.isNotEmpty(),
            onExistingClick = { onEvent(GroupEditorEvent.OnAddExistingClick) },
            onGalleryClick = {
                onEvent(GroupEditorEvent.OnAddFromGalleryClick)
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onDismiss = { onEvent(GroupEditorEvent.OnAddDismiss) },
        )
    }
    if (state.asksAboutAdded) {
        KeepAddedDialog(
            count = state.added.size,
            onDelete = { onEvent(GroupEditorEvent.OnLeaveDeleteClick) },
            onKeep = { onEvent(GroupEditorEvent.OnLeaveKeepClick) },
            onDismiss = { onEvent(GroupEditorEvent.OnLeaveDismiss) },
        )
    }
    state.spaceShort?.let { space ->
        NotEnoughSpaceDialog(
            neededBytes = space.neededBytes,
            availableBytes = space.availableBytes,
            onDismiss = { onEvent(GroupEditorEvent.OnSpaceShortDismiss) },
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            when {
                                state.step == GroupEditorStep.PICK -> R.string.group_pick_title
                                state.step == GroupEditorStep.TRANSITION -> R.string.group_transition_title
                                state.step == GroupEditorStep.TINT -> R.string.group_tint
                                state.isNew -> R.string.group_new_title
                                else -> R.string.group_edit_title
                            }
                        )
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { backEvent?.let(onEvent) ?: onCloseClick() },
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    // Over the members only; the series' own settings are beside Save.
                    if (state.step == GroupEditorStep.ARRANGE && host?.hasList == true) {
                        EditorListButton(onClick = host::onListClick)
                    }
                },
            )
        },
        floatingActionButton = {
            // Comes up from below once something is ticked, and goes back down when nothing is.
            AnimatedVisibility(
                visible = state.step == GroupEditorStep.PICK && state.canConfirmPick,
                enter = slideInVertically { height -> height * FAB_TRAVEL },
                exit = slideOutVertically { height -> height * FAB_TRAVEL },
            ) {
                FAB(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(android.R.string.ok),
                    onClick = { onEvent(GroupEditorEvent.OnPickConfirm) },
                )
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = state.step,
            // As the app's screens come and go (NavigationProviderImpl): a step that opens comes from the right.
            transitionSpec = {
                if (state.stepGoesBack) {
                    slideInHorizontally(initialOffsetX = { -it }) togetherWith slideOutHorizontally(targetOffsetX = { it })
                } else {
                    slideInHorizontally(initialOffsetX = { it }) togetherWith slideOutHorizontally(targetOffsetX = { -it })
                }
            },
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            label = "group step",
        ) { step ->
            // The members' panel goes down to the screen's edge, under the system's navigation; the other steps
            // end above it.
            val aboveNavigation = Modifier.padding(bottom = padding.calculateBottomPadding())
            when (step) {
                GroupEditorStep.PICK -> Box(aboveNavigation) {
                    PickGrid(
                        wallpapers = state.pickable,
                        picked = state.picked,
                        onClick = { onEvent(GroupEditorEvent.OnWallpaperClick(it)) },
                    )
                }
                GroupEditorStep.ARRANGE -> ArrangeStep(
                    state = state,
                    listState = memberListState,
                    canSave = host?.canSave ?: state.canSave,
                    bottomInset = padding.calculateBottomPadding(),
                    onSave = { host?.onSaveClick() ?: onEvent(GroupEditorEvent.OnSaveClick) },
                    onEvent = onEvent,
                )
                GroupEditorStep.TRANSITION -> Box(aboveNavigation) { TransitionStep(state = state, onEvent = onEvent) }
                GroupEditorStep.TINT -> Box(aboveNavigation) { TintStep(state = state, onEvent = onEvent) }
            }
        }
    }
}

/**
 * Opens the series' tint. As the editor's tint button: with a tint ([isOn]) the icon is filled and in the
 * accent.
 */
@Composable
private fun TintButton(isOn: Boolean, onClick: () -> Unit) {
    val iconColor by animateColorAsState(
        targetValue = if (isOn) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        label = "tint button",
    )
    val enabled = stringResource(R.string.group_tint_enabled)
    val disabled = stringResource(R.string.group_tint_disabled)
    val suggest = SuggestState(
        key = "series_tint",
        title = stringResource(R.string.group_tint),
        text = stringResource(R.string.suggest_series_tint_text),
        priority = 1,
        lifts = false,
        shape = CircleShape,
    )
    IconButton(
        onClick = onClick,
        modifier = Modifier.suggest(suggest).semantics { stateDescription = if (isOn) enabled else disabled },
    ) {
        Icon(
            painter = painterResource(if (isOn) R.drawable.ic_tint_filled else R.drawable.ic_tint),
            contentDescription = stringResource(R.string.group_tint),
            tint = iconColor,
        )
    }
}

/**
 * The members in a random order, or in theirs: on, the icon is the boxed one and in the accent. A plain icon
 * button, toggled like a switch.
 */
@Composable
private fun ShuffleButton(isOn: Boolean, onClick: () -> Unit) {
    val iconColor by animateColorAsState(
        targetValue = if (isOn) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        label = "shuffle button",
    )
    val on = stringResource(R.string.group_shuffle_on)
    val off = stringResource(R.string.group_shuffle_off)
    val suggest = SuggestState(
        key = "series_shuffle",
        title = stringResource(R.string.group_shuffle),
        text = stringResource(R.string.suggest_series_shuffle_text),
        lifts = false,
        shape = CircleShape,
    )
    IconToggleButton(
        checked = isOn,
        onCheckedChange = { onClick() },
        modifier = Modifier.suggest(suggest).semantics { stateDescription = if (isOn) on else off },
    ) {
        Icon(
            painter = painterResource(if (isOn) R.drawable.ic_shuffle_on else R.drawable.ic_shuffle),
            contentDescription = stringResource(R.string.group_shuffle),
            tint = iconColor,
        )
    }
}

@Composable
private fun PickGrid(wallpapers: List<WallpaperItem>, picked: Set<Int>, onClick: (Int) -> Unit) {
    LazyVerticalGrid(
        // At the end the last row stops above the check, not under it.
        contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = PickListEndPadding),
        columns = GridCells.Fixed(2),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(wallpapers, { it.id }) { wallpaper ->
            WallpaperCard(
                wallpaper = wallpaper,
                onClick = { onClick(wallpaper.id) },
                selected = wallpaper.id in picked,
                marksActive = false,
                modifier = Modifier
                    .aspectRatio(1f)
                    .fillMaxWidth()
                    .animateItem(),
            )
        }
    }
}

/**
 * The members, and the panel over the end of their list. «Add wallpaper» keeps its place at the end of the
 * list; while that place is above the panel it is a pill there, and once scrolling takes the place down to the
 * panel it stays there as a round plus ([AddButtonPlacement]). Wherever the button comes near the panel, pill
 * or round, the panel cuts a cradle round it: deeper as it comes down, as wide as it is. Without members the
 * button sits under the empty state, in the middle above the panel.
 *
 * The list runs on behind the panel to a little below the deepest cradle: it shows through the cradle round
 * the button, never below the panel. A shade over the list's end, behind the panel and the button, sets them
 * off from the pictures. The overscroll stretch is drawn by a layer that holds the list, the panel and the
 * button, so that the button never comes apart from the list.
 */
@Composable
private fun ArrangeStep(
    state: GroupEditorState,
    listState: LazyListState,
    canSave: Boolean,
    bottomInset: Dp,
    onSave: () -> Unit,
    onEvent: (GroupEditorEvent) -> Unit,
) {
    val density = LocalDensity.current
    val overscrollEffect = rememberOverscrollEffect()
    var bodyHeight by remember { mutableIntStateOf(0) }
    var panelAreaHeight by remember { mutableIntStateOf(0) }
    var emptyContentHeight by remember { mutableIntStateOf(0) }
    val panelTop = (bodyHeight - panelAreaHeight).toFloat()
    val isEmpty = state.isArrangeReady && state.memberItems.isEmpty()
    val addText = stringResource(R.string.add_wallpaper)
    val addPillWidth = rememberAddWallpaperPillWidth(addText)
    val addButton = if (state.isArrangeReady && bodyHeight > 0 && panelAreaHeight > 0) {
        rememberAddButtonPlacement(listState).apply {
            this.panelTop = panelTop
            // The empty state's content is centred above the panel and ends with the button's place.
            emptyTop = if (isEmpty && emptyContentHeight > 0) {
                (panelTop + emptyContentHeight) / 2 - with(density) { AddWallpaperButtonDefaults.Size.toPx() }
            } else {
                null
            }
        }
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // The button may reach over the panel, never into the app bar.
            .clipToBounds()
            .onSizeChanged { bodyHeight = it.height }
            .overscroll(overscrollEffect),
    ) {
        if (state.isArrangeReady) {
            MemberList(
                members = state.memberItems,
                showsHint = state.showsSwipeHint == true,
                listState = listState,
                overscrollEffect = overscrollEffect?.withoutVisualEffect(),
                onRemove = { onEvent(GroupEditorEvent.OnMemberRemove(it)) },
                onReorder = { onEvent(GroupEditorEvent.OnMembersReorder(it)) },
                onEdit = { member ->
                    onEvent(
                        member.builtIn?.let { GroupEditorEvent.OnMemberSettingsClick(it) }
                            ?: GroupEditorEvent.OnMemberEditClick(member.id),
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        bottom = (with(density) { panelAreaHeight.toDp() } - ListReachIntoPanel).coerceAtLeast(0.dp),
                    ),
            )
        }
        AnimatedVisibility(
            visible = isEmpty,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { panelTop.coerceAtLeast(0f).toDp() }),
        ) {
            EmptyMembers(onContentSized = { emptyContentHeight = it })
        }
        if (panelAreaHeight > 0) {
            ListEndShade(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(x = 0, y = (panelTop - ShadeHeight.toPx()).roundToInt()) },
            )
        }
        ArrangePanel(
            slideDuration = state.slideDuration,
            transition = state.transition.effect.takeIf { state.offersTransitions },
            memberCount = state.memberItems.size,
            canSave = canSave,
            hasTint = state.tint.isOn,
            shuffles = state.shuffle,
            bottomInset = bottomInset,
            // An edited group's time is known once it is read.
            centresChoice = state.isLoaded,
            cradle = {
                addButton?.let { button ->
                    with(density) {
                        val buttonWidth = AddWallpaperButtonDefaults.width(addPillWidth, button.morphProgress)
                        CradleGeometry(
                            radius = CradleRadius.toPx(),
                            halfStraight = ((buttonWidth - AddWallpaperButtonDefaults.Size) / 2).toPx(),
                            lift = panelTop - button.top() - (AddWallpaperButtonDefaults.Size / 2).toPx(),
                            fillet = CradleFilletRadius.toPx(),
                        )
                    }
                }
            },
            onDurationPick = { onEvent(GroupEditorEvent.OnDurationPick(it)) },
            onTransitionClick = { onEvent(GroupEditorEvent.OnTransitionClick) },
            onTintClick = { onEvent(GroupEditorEvent.OnTintClick) },
            onShuffleClick = { onEvent(GroupEditorEvent.OnShuffleClick) },
            onSave = onSave,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { panelAreaHeight = it.height },
        )
        if (addButton != null) {
            AddWallpaperButton(
                text = addText,
                morphProgress = addButton.morphProgress,
                onClick = { onEvent(GroupEditorEvent.OnAddClick) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(x = 0, y = addButton.top().roundToInt()) },
            )
        }
    }
}

@Composable
private fun MemberList(
    members: List<WallpaperItem>,
    showsHint: Boolean,
    listState: LazyListState,
    overscrollEffect: OverscrollEffect?,
    onRemove: (Int) -> Unit,
    onReorder: (List<Int>) -> Unit,
    onEdit: (WallpaperItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val drag = rememberMemberDrag(listState)
    val memberIds = members.map { it.id }
    LaunchedEffect(memberIds) { drag.onMembersChanged() }
    // While a row is dragged, and until the series has the order it was dropped in, the rows are in that order.
    val shown = drag.order?.mapNotNull { id -> members.firstOrNull { it.id == id } } ?: members
    val hasHint = showsHint && members.isNotEmpty()
    val currentMemberIds by rememberUpdatedState(memberIds)
    val currentOnReorder by rememberUpdatedState(onReorder)
    val haptics = LocalHapticFeedback.current
    // What a row takes, said once by the first one, before the panel's buttons: the touch that closes it is the
    // row's own, a swipe or a hold.
    val memberSuggest = SuggestState(
        key = "series_members",
        title = stringResource(R.string.suggest_series_members_title),
        text = stringResource(R.string.suggest_series_members_text),
        priority = 2,
    )
    LazyColumn(
        state = listState,
        overscrollEffect = overscrollEffect,
        // At the end the list stops above the panel, though it runs on behind it.
        contentPadding = PaddingValues(top = ListTopPadding, bottom = ListReachIntoPanel),
        verticalArrangement = Arrangement.spacedBy(MemberSpacing),
        modifier = modifier,
    ) {
        if (hasHint) {
            item(key = HINT_KEY) {
                Text(
                    text = stringResource(R.string.group_swipe_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .animateItem(),
                )
            }
        }
        items(shown, { it.id }) { member ->
            val dismissState = rememberSwipeToDismissBoxState()
            val isDragged = drag.draggedId == member.id
            SwipeToDismissBox(
                state = dismissState,
                backgroundContent = {},
                onDismiss = { onRemove(member.id) },
                modifier = if (isDragged) {
                    // Under the finger, over the rows it passes; the others make way for it.
                    Modifier
                        .zIndex(1f)
                        .graphicsLayer { translationY = drag.offsetOf(member.id) }
                } else {
                    Modifier.animateItem().suggestWhen(memberSuggest) { member.id == shown.firstOrNull()?.id && drag.draggedId == null }
                },
            ) {
                MemberRow(
                    member = member,
                    lifted = isDragged,
                    onEditClick = { onEdit(member) },
                    // A long press picks the row up; a swipe aside without it takes the member out.
                    modifier = Modifier.pointerInput(member.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                drag.start(member.id, currentMemberIds) { orderIndex -> orderIndex + if (hasHint) 1 else 0 }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                drag.drag(amount.y)
                            },
                            onDragEnd = { drag.end()?.let(currentOnReorder) },
                            onDragCancel = { drag.end()?.let(currentOnReorder) },
                        )
                    },
                )
            }
        }
        // The button is drawn over the list (AddButtonPlacement); this keeps its place, so that at the end of
        // the list the whole of it is above the panel.
        item(key = ADD_BUTTON_KEY) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AddButtonPlaceTop + AddWallpaperButtonDefaults.Size),
            )
        }
    }
}

/** No members: what the series is for, and below it the place of «Add wallpaper». */
@Composable
private fun EmptyMembers(onContentSized: (height: Int) -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .onSizeChanged { onContentSized(it.height) }
                .padding(horizontal = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.group_empty_title),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.group_empty_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(modifier = Modifier.height(AddButtonGap + AddWallpaperButtonDefaults.Size))
        }
    }
}

/**
 * Darkens the list's end towards the panel's top edge, and a little below it where the list shows through the
 * cradle. In the background's colour: over the background itself it shows nothing.
 */
@Composable
private fun ListEndShade(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.background
    val edge = ShadeHeight / (ShadeHeight + ListReachIntoPanel)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ShadeHeight + ListReachIntoPanel)
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    edge / 2 to color.copy(alpha = SHADE_ALPHA / 2),
                    edge to color.copy(alpha = SHADE_ALPHA),
                    1f to color.copy(alpha = SHADE_ALPHA),
                ),
            ),
    )
}

/**
 * A member: its picture across the whole row, the middle of it where it is taller, what it is, and its pencil as
 * on the list's card.
 */
@Composable
private fun MemberRow(member: WallpaperItem, lifted: Boolean, onEditClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = if (lifted) LiftedElevation else 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(MemberHeight)
            .padding(horizontal = 16.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            WallpaperPicture(member, Modifier.matchParentSize())
            CornerEditButton(member, onEditClick)
            KindLabel(member)
        }
    }
}

/**
 * The time each member shows beside its title ([ChoiceChipRow], the chosen one in the middle once
 * [centresChoice]), the [transition] where series have one (null where not), which opens its step, then save;
 * save waits for [GroupEditorState.MIN_MEMBERS]. Its top edge has
 * [cradle] cut into it, null for none. It is read while drawing, so the cradle follows the button through
 * every scroll without recomposing the panel.
 */
@Composable
private fun ArrangePanel(
    slideDuration: SlideDuration,
    transition: TransitionEffect?,
    memberCount: Int,
    canSave: Boolean,
    hasTint: Boolean,
    shuffles: Boolean,
    bottomInset: Dp,
    centresChoice: Boolean,
    cradle: () -> CradleGeometry?,
    onDurationPick: (SlideDuration) -> Unit,
    onTransitionClick: () -> Unit,
    onTintClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val panelColor = MaterialTheme.colorScheme.surfaceContainerHigh
    Surface(
        modifier = modifier
            .fillMaxWidth()
            // The clip also lets touches in the cradle through to the list behind it.
            .graphicsLayer {
                // A cradle that cuts nothing leaves the shape as it was, so the outline isn't made again.
                shape = CradleShape(PanelCornerRadius.toPx(), cradle()?.takeIf { it.cuts }, squareBottom = true)
                clip = true
                shadowElevation = PanelElevation.toPx()
            },
        color = panelColor,
    ) {
        Column(modifier = Modifier.padding(top = PanelContentTop, bottom = bottomInset)) {
            // The times beside their title, not under it: the members keep the height.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.group_duration_title),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 20.dp),
                )
                ChoiceChipRow(
                    choices = SlideDuration.CHOICES,
                    selected = slideDuration,
                    label = { it.label() },
                    centresChoice = centresChoice,
                    edgeColor = panelColor,
                    onPick = onDurationPick,
                    modifier = Modifier.weight(1f),
                )
            }
            if (transition != null) {
                TransitionRow(transition = transition, onClick = onTransitionClick)
            }
            if (memberCount < GroupEditorState.MIN_MEMBERS) {
                Text(
                    text = pluralStringResource(R.plurals.group_too_few, GroupEditorState.MIN_MEMBERS, GroupEditorState.MIN_MEMBERS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            SaveBar(onSaveClick = onSave, canSave = canSave) {
                // The series' own settings, at the row's start: their icons under the titles above them.
                Row(modifier = Modifier.offset(x = SettingsButtonsShift)) {
                    TintButton(isOn = hasTint, onClick = onTintClick)
                    ShuffleButton(isOn = shuffles, onClick = onShuffleClick)
                }
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Moves the row's icon buttons so that the first icon starts where the panel's titles do, 20 dp from the edge. */
private val SettingsButtonsShift = (-8).dp

/** «Transition» and the one chosen, across the panel: a press opens the transition's step. */
@Composable
private fun TransitionRow(transition: TransitionEffect, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.group_transition_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = transition.label(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

/**
 * Where «Add wallpaper» is. It follows its place at the end of the list: with the list scrolled to its end
 * that is right above the panel. Scrolling back from the end takes the place down until the button would
 * reach its cradle on the panel; from there it stays in the cradle («pinned») as a round plus. Scrolling to
 * the end again, the list picks the button up and it turns back into the pill. Without members it sits at
 * [emptyTop].
 */
@Stable
private class AddButtonPlacement(
    private val listState: LazyListState,
    /** From the top of the button's place in the list to the button. */
    private val gap: Float,
    /** From the pinned button's top down to the panel's edge. */
    private val pinnedRise: Float,
    private val pinThreshold: Float,
) {
    /** The panel's top edge, from the top of the step. */
    var panelTop: Float by mutableFloatStateOf(0f)

    /** The button's top under the empty state while there are no members; null while there are. */
    var emptyTop: Float? by mutableStateOf(null)

    var morphProgress: Float by mutableFloatStateOf(0f)

    private val pinnedTop: Float get() = panelTop - pinnedRise

    /** The button's top at its place in the list, or null when that place is below what the list shows. */
    private fun listTopOrNull(): Float? {
        val layoutInfo = listState.layoutInfo
        // Item offsets start after the top content padding, which the viewport's start offset is minus.
        return layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == ADD_BUTTON_KEY }
            ?.let { item -> item.offset - layoutInfo.viewportStartOffset + gap }
    }

    val isPinned: Boolean by derivedStateOf {
        emptyTop == null && (listTopOrNull()?.let { top -> top > pinnedTop + pinThreshold } ?: true)
    }

    /** Where the button belongs now. */
    private fun targetTop(): Float = emptyTop ?: if (isPinned) pinnedTop else listTopOrNull() ?: pinnedTop

    private val movingTop = Animatable(0f)
    private var isFollowing by mutableStateOf(false)

    /**
     * Where the button is; read while placing, so that it follows every scroll without recomposing. While the
     * list scrolls it is exactly where it belongs and moves with the list; otherwise it springs there, as the
     * members do when one is taken out, or to the empty state when the last one is.
     */
    fun top(): Float = if (!isFollowing || listState.isScrollInProgress) targetTop() else movingTop.value

    /** Runs as long as the button shows. Where it first belongs it starts from, without moving. */
    suspend fun follow() {
        snapshotFlow { targetTop() to listState.isScrollInProgress }.collectLatest { (target, isScrolling) ->
            if (!isFollowing || isScrolling) {
                movingTop.snapTo(target)
                isFollowing = true
            } else {
                movingTop.animateTo(target, MoveSpec)
            }
        }
    }
}

@Composable
private fun rememberAddButtonPlacement(listState: LazyListState): AddButtonPlacement {
    val density = LocalDensity.current
    val placement = remember(listState, density) {
        with(density) {
            AddButtonPlacement(
                listState = listState,
                gap = AddButtonPlaceTop.toPx(),
                pinnedRise = (CradleLift + AddWallpaperButtonDefaults.Size / 2).toPx(),
                pinThreshold = 1.dp.toPx(),
            )
        }
    }
    LaunchedEffect(placement) { placement.follow() }
    placement.morphProgress = animateFloatAsState(
        targetValue = if (placement.isPinned) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "add wallpaper morph",
    ).value
    return placement
}

@Composable
private fun SlideDuration.label(): String = when {
    isOnWake -> stringResource(R.string.group_duration_on_wake)
    ms % HOUR_MS == 0L -> stringResource(R.string.group_duration_hours, (ms / HOUR_MS).toInt())
    ms % MINUTE_MS == 0L -> stringResource(R.string.group_duration_minutes, (ms / MINUTE_MS).toInt())
    else -> stringResource(R.string.group_duration_seconds, (ms / SECOND_MS).toInt())
}

private const val SECOND_MS = 1_000L
private const val MINUTE_MS = 60 * SECOND_MS
private const val HOUR_MS = 60 * MINUTE_MS

private const val ADD_BUTTON_KEY = "add wallpaper"
private const val HINT_KEY = "hint"

/** How far below its place the check FAB starts and ends, in its heights: off the screen. */
private const val FAB_TRAVEL = 3

/** The «+»-sized check (56 dp) and its 16 dp margin, and the grid's own 8 dp gap above it. */
private val PickListEndPadding = 56.dp + 16.dp + 8.dp

/** As the list moves its items: the button keeps up with the members around it. */
private val MoveSpec = spring<Float>(stiffness = Spring.StiffnessMediumLow)

private val ListTopPadding = 8.dp
private val MemberHeight = 120.dp

/** A member's row while it is dragged. */
private val LiftedElevation = 8.dp
private val MemberSpacing = 8.dp

/** Between the last member and «Add wallpaper». */
private val AddButtonGap = 16.dp

/** From the top of the button's place in the list to the button: the list's spacing makes up the rest of the gap. */
private val AddButtonPlaceTop = AddButtonGap - MemberSpacing

/**
 * The cradle keeps [CradleMargin] round the button. The pinned button's centre is [CradleLift] above the panel,
 * the lowest it gets, so its cradle is the deepest.
 */
private val CradleMargin = 6.dp
private val CradleRadius = AddWallpaperButtonDefaults.Size / 2 + CradleMargin
private val CradleLift = 4.dp
private val CradleFilletRadius = 8.dp
private val CradleDepth = CradleRadius - CradleLift

/** Round the panel: it keeps this much from the screen's edges, and the list's end stops this far above it. */
internal val PanelMargin = 16.dp
internal val PanelCornerRadius = 28.dp
internal val PanelElevation = 6.dp

/** The panel's content starts below the cradle. */
private val PanelContentTop = CradleDepth + 6.dp

/** How far the list runs on behind the panel: a little below the cradle, to show through it and nowhere else. */
private val ListReachIntoPanel = CradleDepth + 4.dp

/** The shade over the list's end starts this far above the panel, above the pinned button. */
private val ShadeHeight = 56.dp
private const val SHADE_ALPHA = 0.8f

@Preview
@Composable
private fun GroupPickPreview() {
    GroupEditorScreen(
        state = GroupEditorState(
            wallpapers = listOf(
                WallpaperItem(1, null, false, BuiltInWallpaper.BLACK_HOLE),
                WallpaperItem(2, null, true),
                WallpaperItem(3, null, false, isOptimised = true),
            ),
            picked = setOf(2),
        ),
        eventFlow = emptyFlow(),
        onEvent = {},
    )
}

@Preview
@Composable
private fun GroupArrangePreview() {
    GroupEditorScreen(
        state = GroupEditorState(
            isNew = false,
            step = GroupEditorStep.ARRANGE,
            wallpapers = listOf(
                WallpaperItem(1, null, false, BuiltInWallpaper.BLACK_HOLE),
                WallpaperItem(2, null, true),
                WallpaperItem(3, null, false, isOptimised = true),
            ),
            members = listOf(3, 1, 2),
            showsSwipeHint = true,
        ),
        eventFlow = emptyFlow(),
        onEvent = {},
    )
}
