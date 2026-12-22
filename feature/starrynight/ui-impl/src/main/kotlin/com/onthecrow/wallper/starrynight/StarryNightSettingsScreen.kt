@file:OptIn(ExperimentalMaterial3Api::class)

package com.onthecrow.wallper.starrynight

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.core.designsystem.component.ChoiceRow
import com.onthecrow.wallper.core.designsystem.component.ControlsSheet
import com.onthecrow.wallper.core.designsystem.component.EditorListButton
import com.onthecrow.wallper.core.designsystem.component.LeaveWithoutSavingDialog
import com.onthecrow.wallper.core.designsystem.component.SHEET_HEIGHT_FRACTION
import com.onthecrow.wallper.core.designsystem.component.SaveBar
import com.onthecrow.wallper.editor.EditorHost
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import com.onthecrow.wallper.starrynight.ui.R
import com.onthecrow.wallper.starrynight.view.LivePainting
import com.onthecrow.wallper.starrynight.view.PositionRow
import com.onthecrow.wallper.core.designsystem.R as DesignR

/**
 * Which part of the painting the screen shows: the painting itself on the whole screen, as the wallpaper will have
 * it, dragged to its place, under a clear bar; and in a bottom sheet over it the place as a number, for the way the
 * wallpaper stays and for the ends of the way it goes with the launcher's pages. Another of the three slides the
 * painting there: between the two ends that is what a swipe over all the pages shows.
 *
 * In the editor ([host]) the bar has its list and Save is its save of everything; with several wallpapers open
 * there, leaving is the editor's too.
 */
@Composable
internal fun StarryNightSettingsScreen(
    state: StarryNightSettingsState,
    onEvent: (StarryNightSettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    host: EditorHost? = null,
) {
    val leavesWithEditor = host?.isBatch == true
    val onCloseClick = {
        if (leavesWithEditor) host?.onCloseClick() ?: Unit else onEvent(StarryNightSettingsEvent.OnCloseClick)
    }
    // Alone, back with changes asks first; without any it just leaves.
    BackHandler(enabled = !leavesWithEditor && state.hasChanges) { onEvent(StarryNightSettingsEvent.OnCloseClick) }
    if (state.asksLeave) {
        LeaveWithoutSavingDialog(
            text = stringResource(DesignR.string.leave_without_saving_text),
            onConfirm = { onEvent(StarryNightSettingsEvent.OnLeaveConfirm) },
            onDismiss = { onEvent(StarryNightSettingsEvent.OnLeaveDismiss) },
        )
    }

    BoxWithConstraints(modifier = modifier.background(Color.Black)) {
        PaintingToDrag(state, onEvent, Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(BarShade),
        ) {
            SettingsBar(onCloseClick, onListClick = host?.takeIf { it.hasList }?.let { it::onListClick })
            Text(
                text = stringResource(if (state.fit.canMove) R.string.starry_night_drag_hint else R.string.starry_night_no_room),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .padding(start = 8.dp, end = 8.dp, bottom = 24.dp)
                    .background(HintBackground, RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (state.isPreviewFailed) {
            Text(
                text = stringResource(R.string.starry_night_failed),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
            )
        }
        ControlsSheet(
            title = stringResource(R.string.starry_night_sheet),
            isExpanded = state.isPanelExpanded,
            onToggle = { onEvent(StarryNightSettingsEvent.OnPanelToggle) },
            maxContentHeight = maxHeight * SHEET_HEIGHT_FRACTION,
            modifier = Modifier.align(Alignment.BottomCenter),
            footer = {
                SaveBar(
                    // The editor saves all it has open; alone, the draft is stored and the screen closes.
                    onSaveClick = {
                        host?.onSaveClick() ?: onEvent(StarryNightSettingsEvent.OnSaveClick(state.settings))
                    },
                    canSave = host?.canSave ?: true,
                )
            },
        ) {
            PlaceControls(state, onEvent)
        }
    }
}

/** The painting where the draft has it, going with the finger. */
@Composable
private fun PaintingToDrag(
    state: StarryNightSettingsState,
    onEvent: (StarryNightSettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = remember { Animatable(state.position) }
    var shownFrame by remember { mutableStateOf(state.frame) }
    LaunchedEffect(state.frame, state.position) {
        if (state.frame == shownFrame) {
            shown.snapTo(state.position)
        } else {
            shownFrame = state.frame
            shown.animateTo(state.position, tween(FRAME_CHANGE_MS))
        }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val fit by rememberUpdatedState(state.fit)
    val drag = rememberDraggableState { pixels ->
        // The painting goes with the finger, so the screen goes over it the other way.
        if (size.width > 0) onEvent(StarryNightSettingsEvent.OnDrag(-fit.way(pixels, size.width)))
    }
    LivePainting(
        position = { shown.value },
        onFailure = { onEvent(StarryNightSettingsEvent.OnPreviewFailed) },
        modifier = modifier
            .onSizeChanged { next ->
                size = next
                if (next.width > 0 && next.height > 0) {
                    onEvent(StarryNightSettingsEvent.OnFitChanged(PaintingFit(next.width, next.height)))
                }
            }
            .draggable(drag, Orientation.Horizontal, enabled = state.fit.canMove),
    )
}

/** Clear, over the painting, with white content whatever the theme. */
@Composable
private fun SettingsBar(onCloseClick: () -> Unit, onListClick: (() -> Unit)?) {
    CenterAlignedTopAppBar(
        title = { Text(stringResource(R.string.starry_night_settings_title)) },
        navigationIcon = {
            IconButton(onClick = onCloseClick) {
                Icon(painter = painterResource(DesignR.drawable.ic_arrow_back), contentDescription = stringResource(DesignR.string.back))
            }
        },
        actions = {
            if (onListClick != null) EditorListButton(onClick = onListClick)
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White,
        ),
    )
}

@Composable
private fun PlaceControls(state: StarryNightSettingsState, onEvent: (StarryNightSettingsEvent) -> Unit) {
    val moves = state.frame.movesWithPages
    ChoiceRow(
        options = listOf(false, true),
        selected = moves,
        label = { stringResource(if (it) R.string.starry_night_moves else R.string.starry_night_stays) },
        onSelect = {
            if (it != moves) {
                onEvent(StarryNightSettingsEvent.OnFrameClick(if (it) PaintingFrame.FIRST_PAGE else PaintingFrame.STILL))
            }
        },
    )
    Text(
        text = stringResource(
            when {
                state.isInUse != false -> R.string.starry_night_in_use
                moves -> R.string.starry_night_moves_unused
                else -> R.string.starry_night_stays_unused
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    AnimatedVisibility(visible = moves) {
        ChoiceRow(
            options = listOf(PaintingFrame.FIRST_PAGE, PaintingFrame.LAST_PAGE),
            selected = state.frame,
            label = {
                stringResource(
                    if (it == PaintingFrame.LAST_PAGE) R.string.starry_night_last_page else R.string.starry_night_first_page,
                )
            },
            onSelect = { onEvent(StarryNightSettingsEvent.OnFrameClick(it)) },
        )
    }
    PositionRow(
        position = state.position,
        canReset = state.settings != StarryNightSettings(),
        onPositionChange = { onEvent(StarryNightSettingsEvent.OnPositionChange(it)) },
        onStep = { onEvent(StarryNightSettingsEvent.OnPositionStep(it)) },
        onResetClick = { onEvent(StarryNightSettingsEvent.OnResetClick) },
        enabled = state.fit.canMove,
    )
}

@Preview
@Composable
private fun StarryNightSettingsScreenPreview() {
    StarryNightSettingsScreen(
        state = StarryNightSettingsState(frame = PaintingFrame.FIRST_PAGE, movesWithPages = true),
        onEvent = {},
    )
}

/** From one end of the pages' way to the other, about as a few swipes go. */
private const val FRAME_CHANGE_MS = 700
private val HintBackground = Color.Black.copy(alpha = 0.55f)

/** The painting's sky is light in places: the white of the bar needs something darker under it. */
private val BarShade = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))
