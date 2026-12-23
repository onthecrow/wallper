@file:OptIn(ExperimentalMaterial3Api::class)

package com.onthecrow.wallper.starrynight

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.onthecrow.wallper.core.designsystem.component.ChoiceRow
import com.onthecrow.wallper.core.designsystem.component.EditorListButton
import com.onthecrow.wallper.core.designsystem.component.LeaveWithoutSavingDialog
import com.onthecrow.wallper.core.designsystem.component.ResetButton
import com.onthecrow.wallper.core.designsystem.component.SaveBar
import com.onthecrow.wallper.core.designsystem.component.SwitchRow
import com.onthecrow.wallper.core.designsystem.component.crop.CropEditor
import com.onthecrow.wallper.core.designsystem.component.phoneframe.rememberScreenAspectRatio
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestState
import com.onthecrow.wallper.core.designsystem.component.suggest.suggest
import com.onthecrow.wallper.core.designsystem.component.tint.TintButton
import com.onthecrow.wallper.core.designsystem.component.tint.TintChoice
import com.onthecrow.wallper.core.designsystem.component.tint.TintControls
import com.onthecrow.wallper.editor.EditorHost
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingFrame
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import com.onthecrow.wallper.starrynight.ui.R
import com.onthecrow.wallper.starrynight.view.LivePainting
import com.onthecrow.wallper.starrynight.view.PaintingUnderFrame
import com.onthecrow.wallper.starrynight.view.PositionRow
import com.onthecrow.wallper.core.designsystem.R as DesignR

/**
 * Which part of the painting the screen shows, chosen as in the editor of a photo or a video: the painting itself,
 * moving, under the phone's frame of the crop editor, where the fingers drag, zoom and turn it. Below it only the
 * tint, whose button opens its picker over the row, the reset and Save. What is in the frame is what the wallpaper
 * shows, on the launcher's first page when it moves with the pages. The bar of a debuggable build has a gear for the
 * rest ([DebugControls]).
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
    val leavesWithEditor = host?.isBatch == true && !state.showsTint
    val onCloseClick = {
        if (leavesWithEditor) host.onCloseClick() else onEvent(StarryNightSettingsEvent.OnCloseClick)
    }
    // Back closes the tint's picker first. Then, alone, with changes it asks; without any it just leaves.
    BackHandler(enabled = state.showsTint || (!leavesWithEditor && state.hasChanges)) { onEvent(StarryNightSettingsEvent.OnCloseClick) }
    if (state.asksLeave) {
        LeaveWithoutSavingDialog(
            text = stringResource(DesignR.string.leave_without_saving_text),
            onConfirm = { onEvent(StarryNightSettingsEvent.OnLeaveConfirm) },
            onDismiss = { onEvent(StarryNightSettingsEvent.OnLeaveDismiss) },
        )
    }

    // The slider's painting goes with the finger; anything else takes it on its way.
    var isStepped by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            SettingsBar(
                onCloseClick = onCloseClick,
                onDebugClick = {
                    isStepped = false
                    onEvent(StarryNightSettingsEvent.OnDebugClick)
                }.takeIf { state.isDebugBuild },
                showsDebug = state.showsDebug,
                onListClick = host?.takeIf { it.hasList }?.let { it::onListClick },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val mostOfControls = maxHeight * CONTROLS_HEIGHT_FRACTION
            Column(Modifier.fillMaxSize()) {
                FramedPainting(state, isStepped, onEvent, Modifier.fillMaxWidth().weight(1f))
                if (state.showsDebug) {
                    Column(
                        Modifier
                            .heightIn(max = mostOfControls)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                    ) {
                        DebugControls(
                            state = state,
                            onEvent = { event ->
                                isStepped = event is StarryNightSettingsEvent.OnPositionChange ||
                                    event is StarryNightSettingsEvent.OnPositionStep
                                onEvent(event)
                            },
                        )
                    }
                }
                if (state.showsTint) {
                    TintControls(
                        tint = state.tint,
                        onColorChange = { onEvent(StarryNightSettingsEvent.OnTintColorChange(it)) },
                        onToggle = { onEvent(StarryNightSettingsEvent.OnTintToggle) },
                        sidePadding = TintPadding,
                    )
                }
                SaveBar(
                    // The editor saves all it has open; alone, the draft is stored and the screen closes.
                    onSaveClick = {
                        host?.onSaveClick() ?: onEvent(StarryNightSettingsEvent.OnSaveClick(state.settings))
                    },
                    canSave = host?.canSave ?: true,
                ) {
                    TintButton(
                        isOn = state.tint.isOn,
                        isOpen = state.showsTint,
                        onClick = {
                            isStepped = false
                            onEvent(StarryNightSettingsEvent.OnTintClick)
                        },
                        modifier = Modifier.offset(x = ButtonsShift),
                    )
                    ResetButton(
                        visible = state.canReset,
                        onClick = {
                            isStepped = false
                            onEvent(StarryNightSettingsEvent.OnResetClick)
                        },
                        description = stringResource(R.string.starry_night_reset),
                        modifier = Modifier.offset(x = ButtonsShift),
                    )
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** The painting under the phone's frame, where the draft has it. */
@Composable
private fun FramedPainting(
    state: StarryNightSettingsState,
    isStepped: Boolean,
    onEvent: (StarryNightSettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val proportions = rememberScreenAspectRatio()
    LaunchedEffect(proportions) { onEvent(StarryNightSettingsEvent.OnFitChanged(PaintingFit(proportions))) }
    val painting = remember(state.fit) { PaintingUnderFrame(state.fit, state.crop) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(painting, state.crop) { painting.follow(state.crop, isStepped, scope) }

    Box(modifier) {
        var area by remember { mutableStateOf(Size.Zero) }
        // Of this renderer: the next one, once the screen is turned or opened again, may do better.
        var isFailed by remember { mutableStateOf(false) }
        CropEditor(
            state = painting.cropState,
            onSnap = { onEvent(StarryNightSettingsEvent.OnCropSnapped) },
            onGestureEnd = { onEvent(StarryNightSettingsEvent.OnCropChange(painting.onGestureEnd())) },
            // Not lifted: a surface of its own is in it. The touch that closes it is the painting's own.
            modifier = Modifier
                .fillMaxSize()
                .suggest(
                    SuggestState(
                        key = "starry_night_frame",
                        title = stringResource(R.string.suggest_starry_night_frame_title),
                        text = stringResource(R.string.suggest_starry_night_frame_text),
                        priority = 1,
                        lifts = false,
                    ),
                ),
        ) { screen ->
            LivePainting(
                view = { if (area.width > 0 && area.height > 0) painting.view(screen, area) else null },
                speedups = state.settings.speedups,
                tint = state.settings.tint,
                beyond = MaterialTheme.colorScheme.background,
                onFailure = { isFailed = true },
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { area = it.toSize() },
            )
        }
        if (isFailed) {
            Text(
                text = stringResource(R.string.starry_night_failed),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(48.dp),
            )
        }
    }
}

@Composable
private fun SettingsBar(onCloseClick: () -> Unit, onDebugClick: (() -> Unit)?, showsDebug: Boolean, onListClick: (() -> Unit)?) {
    CenterAlignedTopAppBar(
        title = { Text(stringResource(R.string.starry_night_settings_title)) },
        navigationIcon = {
            IconButton(onClick = onCloseClick) {
                Icon(painter = painterResource(DesignR.drawable.ic_arrow_back), contentDescription = stringResource(DesignR.string.back))
            }
        },
        actions = {
            if (onDebugClick != null) {
                IconButton(onClick = onDebugClick) {
                    Icon(
                        painter = painterResource(DesignR.drawable.ic_settings),
                        contentDescription = stringResource(R.string.starry_night_debug),
                        tint = if (showsDebug) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    )
                }
            }
            if (onListClick != null) EditorListButton(onClick = onListClick)
        },
    )
}

/**
 * A debuggable build's only: what the part in the frame is for (an end of the way the wallpaper goes with the
 * launcher's pages, or the one that stays), the place across the painting to a tenth of a percent, and the ways to
 * draw it with less work. Another frame takes the painting there: between the two ends that is what a swipe over all
 * the pages shows.
 */
@Composable
private fun DebugControls(state: StarryNightSettingsState, onEvent: (StarryNightSettingsEvent) -> Unit) {
    ChoiceRow(
        options = PaintingFrame.entries,
        selected = state.frame,
        label = {
            stringResource(
                when (it) {
                    PaintingFrame.STILL -> R.string.starry_night_stays
                    PaintingFrame.FIRST_PAGE -> R.string.starry_night_first_page
                    PaintingFrame.LAST_PAGE -> R.string.starry_night_last_page
                },
            )
        },
        onSelect = { onEvent(StarryNightSettingsEvent.OnFrameClick(it)) },
    )
    Text(
        text = stringResource(
            when {
                state.isInUse != false -> R.string.starry_night_in_use
                state.frame.movesWithPages -> R.string.starry_night_moves_unused
                else -> R.string.starry_night_stays_unused
            },
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        // As high either way: the frame above takes what is left.
        minLines = 2,
    )
    PositionRow(
        position = state.position,
        onPositionChange = { onEvent(StarryNightSettingsEvent.OnPositionChange(it)) },
        onStep = { onEvent(StarryNightSettingsEvent.OnPositionStep(it)) },
        enabled = state.canMove,
    )
    SpeedupControls(state.settings.speedups, onChange = { onEvent(StarryNightSettingsEvent.OnSpeedupsChange(it)) })
}

/** The painting above shows each at once, the wallpaper once it is saved. */
@Composable
private fun SpeedupControls(speedups: PaintingSpeedups, onChange: (PaintingSpeedups) -> Unit) {
    Text(
        text = stringResource(R.string.starry_night_speedups),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
    SwitchRow(
        text = stringResource(R.string.starry_night_skips_unseen),
        supportingText = stringResource(R.string.starry_night_skips_unseen_text),
        checked = speedups.skipsUnseen,
        onCheckedChange = { onChange(speedups.copy(skipsUnseen = it)) },
    )
    SwitchRow(
        text = stringResource(R.string.starry_night_slides_painted),
        supportingText = stringResource(R.string.starry_night_slides_painted_text),
        checked = speedups.slidesPainted,
        onCheckedChange = { onChange(speedups.copy(slidesPainted = it)) },
    )
    SwitchRow(
        text = stringResource(R.string.starry_night_paints_smaller),
        supportingText = stringResource(R.string.starry_night_paints_smaller_text),
        checked = speedups.paintsSmaller,
        onCheckedChange = { onChange(speedups.copy(paintsSmaller = it)) },
    )
    SwitchRow(
        text = stringResource(R.string.starry_night_flow_table),
        supportingText = stringResource(R.string.starry_night_flow_table_text),
        checked = speedups.usesFlowTable,
        onCheckedChange = { onChange(speedups.copy(usesFlowTable = it)) },
    )
}

@Preview
@Composable
private fun StarryNightSettingsScreenPreview() {
    StarryNightSettingsScreen(
        state = StarryNightSettingsState(settings = StarryNightSettings(firstPage = PaintingCrop(0.6f))),
        onEvent = {},
    )
}

@Preview
@Composable
private fun StarryNightSettingsScreenTintPreview() {
    StarryNightSettingsScreen(
        state = StarryNightSettingsState(tint = TintChoice(isOn = true), showsTint = true),
        onEvent = {},
    )
}

@Preview
@Composable
private fun StarryNightSettingsScreenDebugPreview() {
    StarryNightSettingsScreen(
        state = StarryNightSettingsState(movesWithPages = true, isDebugBuild = true, showsDebug = true),
        onEvent = {},
    )
}

/** The first one's icon as far from the screen's edge as Save is from the other one. */
private val ButtonsShift = (-12).dp

/** From the screen's sides to the tint's picker, as in the editor of a photo or a video. */
private val TintPadding = 24.dp

/** How much of the screen the debug controls may take: on a low one they scroll, and the frame keeps its half. */
private const val CONTROLS_HEIGHT_FRACTION = 0.45f
