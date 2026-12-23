@file:OptIn(ExperimentalMaterial3Api::class)

package com.onthecrow.wallper.wallpapers

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.onthecrow.wallper.core.designsystem.component.NotEnoughSpaceDialog
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.core.designsystem.component.phoneframe.rememberScreenAspectRatio
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.view.DownloadNoticeDialog
import com.onthecrow.wallper.wallpapers.view.StopDownloadDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.onthecrow.wallper.core.designsystem.R as DesignR
import com.onthecrow.wallper.core.designsystem.component.DeleteWallpaperDialog
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.settings.domain.MainListGrouping
import com.onthecrow.wallper.wallpapers.model.ListEntry
import com.onthecrow.wallper.wallpapers.model.ListSection
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.wallpapers.ui.R
import com.onthecrow.wallper.wallpapers.view.AddWallpaperDialog
import com.onthecrow.wallper.wallpapers.view.ListSectionHeader
import com.onthecrow.wallper.wallpapers.view.ListToolbar
import com.onthecrow.wallper.wallpapers.view.scrollToTop
import com.onthecrow.wallper.wallpapers.view.SelectionActions
import com.onthecrow.wallper.wallpapers.view.selectionGestures
import com.onthecrow.wallper.wallpapers.view.NoneOfMineCard
import com.onthecrow.wallper.wallpapers.view.WallpaperCard
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestState
import com.onthecrow.wallper.core.designsystem.component.suggest.suggestWhen
import com.onthecrow.wallper.wallpapers.view.WallperTitle
import com.onthecrow.wallper.wallpapers.view.SectionTitleLead
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
internal fun WallpapersScreen(
    state: WallpapersState,
    eventFlow: Flow<WallpapersEvent>,
    onEvent: (WallpapersEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val unsupportedFileMessage = stringResource(R.string.unsupported_file)
    val waitsForNetworkMessage = stringResource(R.string.catalog_waits_for_network)
    val downloadErrorMessages = CatalogDownloadError.entries.associateWith { stringResource(it.messageRes()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val screenAspectRatio = rememberScreenAspectRatio()
    // A download shows in a notification while the app is away: asked for when one starts, never again once denied.
    val askForNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // One or several: each becomes a wallpaper, edited together.
    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(EditorDestination.MAX_MEDIA),
    ) { uris ->
        if (uris.isNotEmpty()) onEvent(WallpapersEvent.OnMediaPicked(uris.map { it.toString() }))
    }

    // Back from the system wallpaper picker or from anywhere else the wallpaper could have changed.
    LifecycleResumeEffect(Unit) {
        onEvent(WallpapersEvent.OnResume)
        onPauseOrDispose { }
    }

    LaunchedEffect(eventFlow) {
        // Its own coroutine: a snackbar waits until it is gone, and the screen's other events wouldn't.
        fun showMessage(message: String) {
            launch { snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Long) }
        }
        eventFlow.collect { event ->
            when (event) {
                WallpapersEvent.OnUnsupportedMediaPicked -> showMessage(unsupportedFileMessage)
                WallpapersEvent.OnDownloadWaitsForNetwork -> showMessage(waitsForNetworkMessage)
                WallpapersEvent.OnDownloadStarted ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                // Away from the screen a notification says it (the download's worker).
                is WallpapersEvent.OnDownloadFailed ->
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        showMessage(downloadErrorMessages.getValue(event.error))
                    }
                else -> Unit
            }
        }
    }

    val gridState = rememberLazyGridState()
    val haptics = LocalHapticFeedback.current
    // The wallpaper of each card that can be selected, by its key in the grid.
    val selectableIds = remember(state.entries) {
        state.items.filter { it.isDownloaded }.associate { it.key to it.id }
    }
    val hazeState = rememberHazeState()
    // The list goes on under the bar, which is clear: at the list's top the active card's glow reaches over it.
    // Scrolled, what goes under the bar is blurred and dimmed, the most at the top and not at all at its bottom
    // edge, fading in and out.
    val isScrolled by remember { derivedStateOf { gridState.canScrollBackward } }
    // Once the list's first row is gone: nearer the top a flick brings it back as fast.
    val showsScrollToTop by remember { derivedStateOf { gridState.firstVisibleItemIndex > 2 } }
    val scope = rememberCoroutineScope()
    // How wallpapers are selected, said once by the first card that can be: the hold it tells of is made on
    // the card itself, and goes on into the swipe.
    val selectionSuggest = SuggestState(
        key = SELECTION_SUGGEST,
        title = stringResource(R.string.suggest_selection_title),
        text = stringResource(R.string.suggest_selection_text),
        priority = SELECTION_PRIORITY,
    )
    val selectionSuggestKey = remember(state.entries) {
        state.entries.firstOrNull { it is ListEntry.Card && it.item.isDownloaded }?.key
    }
    val barHaze = animateFloatAsState(targetValue = if (isScrolled) 1f else 0f, label = "bar haze")
    val background = MaterialTheme.colorScheme.background
    // Read on every frame of the fade by the blur itself, without recomposing.
    val barBlur = remember(background, barHaze) {
        HazeBlurStyle {
            alpha(barHaze.value)
            // What is behind the list, under its gaps.
            backgroundColor(background)
            blurRadius(BarBlurRadius)
            noiseFactor(0f)
            progressive(HazeProgressive.verticalGradient(startIntensity = 1f, endIntensity = 0f))
            // The background's colour, so it shades a dark theme and keeps the title readable in a light one.
            colorEffects(
                listOf(
                    HazeColorEffect.tint(
                        Brush.verticalGradient(0f to background.copy(alpha = BarDimAlpha), 1f to Color.Transparent),
                    ),
                ),
            )
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = { WallperTitle(writes = state.isWallpaperSet) },
                modifier = Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = barBlur),
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                    // The title, Wallper's name, and the buttons beside it in the accent.
                    titleContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
        // Above the toolbar, not over it.
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = ToolbarRoom)) },
    ) {
        // The grid goes on under the bar and the system's navigation, so that the active card's glow does too
        // instead of ending in a line at the grid's edge. It fills the screen even with a row or two: a lazy grid
        // is only as tall as its content otherwise, and clips the glow below the last row.
        Box(modifier = Modifier.fillMaxSize()) {
        // Not before there is something in it: what a grid begins with is just there, and what comes into an
        // empty one fades in, card by card.
        if (state.entries.isNotEmpty()) LazyVerticalGrid(
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .selectionGestures(
                    gridState = gridState,
                    idOfKey = selectableIds::get,
                    startPadding = ListPadding,
                    onStart = { id ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onEvent(WallpapersEvent.OnSelectionStart(id))
                    },
                    onDrag = { id ->
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onEvent(WallpapersEvent.OnSelectionDrag(id))
                    },
                    onEnd = { onEvent(WallpapersEvent.OnSelectionDragEnd) },
                ),
            // At the end the last row stops above the toolbar, not under it.
            contentPadding = PaddingValues(
                start = ListPadding,
                // The same room under the bar before a section's title as before a card.
                top = it.calculateTopPadding() + 8.dp -
                    if (state.entries.firstOrNull() is ListEntry.Header) SectionTitleLead else 0.dp,
                end = ListPadding,
                bottom = it.calculateBottomPadding() + ListEndPadding,
            ),
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = state.entries,
                key = { entry -> entry.key },
                span = { entry -> if (entry is ListEntry.Card) GridItemSpan(1) else GridItemSpan(maxLineSpan) },
                contentType = { entry -> entry::class },
            ) { entry ->
                when (entry) {
                    is ListEntry.Header -> ListSectionHeader(
                        section = entry.section,
                        isCollapsed = entry.isCollapsed,
                        onToggle = { onEvent(WallpapersEvent.OnSectionClick(entry.section)) },
                        modifier = Modifier.animateItem(),
                    )
                    ListEntry.NoneOfMine -> NoneOfMineCard(
                        onClick = { onEvent(WallpapersEvent.OnNoneOfMineClick) },
                        modifier = Modifier.animateItem(),
                    )
                    is ListEntry.Card -> WallpaperListCard(
                        wallpaper = entry.item,
                        screenAspectRatio = screenAspectRatio,
                        // In the sections by source, the collection's title says it.
                        showsCollection = state.view.grouping != MainListGrouping.SOURCE,
                        isSelecting = state.isSelecting,
                        isSelected = entry.item.id in state.selection,
                        onEvent = onEvent,
                        // What fades is drawn through a layer that ends at the card's bounds: the active card's glow
                        // would be cut there, and what is left of it fill the round corners. It comes and goes at once.
                        modifier = (
                            if (entry.item.isActive) {
                                Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                            } else {
                                Modifier.animateItem()
                            }
                        ).suggestWhen(selectionSuggest) {
                            // While nothing is selected, which is what it leads to, and nothing asks the user.
                            entry.key == selectionSuggestKey && !state.isSelecting && !state.isAsking
                        },
                    )
                }
            }
        }
        val edit = state.selectionEdit
        val deletable = state.deletable
        ListToolbar(
            view = state.view,
            selection = if (state.isSelecting) {
                SelectionActions(
                    onEdit = edit?.let { { onEvent(WallpapersEvent.OnSelectionEditClick(it)) } },
                    onDelete = { onEvent(WallpapersEvent.OnSelectionDeleteClick(deletable)) }.takeIf { deletable.isNotEmpty() },
                    onSelectAll = { onEvent(WallpapersEvent.OnSelectAllClick) }.takeIf { !state.isAllSelected },
                    onClear = { onEvent(WallpapersEvent.OnSelectionClear) },
                )
            } else {
                null
            },
            onAddClick = { onEvent(WallpapersEvent.OnAddClick) },
            onSettingsClick = { onEvent(WallpapersEvent.OnSettingsClick) },
            onGroupingPick = { onEvent(WallpapersEvent.OnGroupingPick(it)) },
            onSortPick = { onEvent(WallpapersEvent.OnSortPick(it)) },
            onFilterPick = { onEvent(WallpapersEvent.OnFilterPick(it)) },
            showsScrollToTop = showsScrollToTop,
            onScrollToTop = { scope.launch { gridState.scrollToTop() } },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                // Over the system's navigation, and no wider than the screen within its margins: what doesn't
                // fit there scrolls.
                .padding(bottom = it.calculateBottomPadding())
                .padding(horizontal = ToolbarMargin)
                .padding(bottom = ToolbarMargin),
        )
        }
    }

    // Back lets the selection go first.
    BackHandler(enabled = state.isSelecting) { onEvent(WallpapersEvent.OnSelectionClear) }

    if (state.deleteCandidates.isNotEmpty()) {
        val ids = state.deleteCandidates
        val single = ids.singleOrNull()?.let { id -> state.items.firstOrNull { it.id == id } }
        DeleteWallpaperDialog(
            onConfirm = { onEvent(WallpapersEvent.OnDeleteConfirm(ids)) },
            onDismiss = { onEvent(WallpapersEvent.OnDeleteDismiss) },
            title = if (ids.size > 1) {
                pluralStringResource(R.plurals.delete_wallpapers_title, ids.size, ids.size)
            } else {
                stringResource(DesignR.string.delete_wallpaper_title)
            },
            text = when {
                ids.size > 1 -> stringResource(R.string.delete_wallpapers_text)
                // A group keeps no files: only it goes.
                single?.isGroup == true -> stringResource(R.string.delete_group_text)
                single?.catalogId != null -> stringResource(R.string.delete_catalog_text)
                else -> stringResource(DesignR.string.delete_wallpaper_text)
            },
        )
    }

    state.downloadNotice?.let { wallpaper ->
        DownloadNoticeDialog(
            bytes = wallpaper.videoBytes,
            onDownload = { dontShowAgain ->
                onEvent(WallpapersEvent.OnDownloadConfirm(wallpaper, dontShowAgain, screenAspectRatio))
            },
            onDismiss = { onEvent(WallpapersEvent.OnDownloadDismiss) },
        )
    }

    state.stopCandidate?.let { catalogId ->
        StopDownloadDialog(
            onStop = { onEvent(WallpapersEvent.OnStopDownloadConfirm(catalogId)) },
            onDismiss = { onEvent(WallpapersEvent.OnStopDownloadDismiss) },
        )
    }

    state.spaceShort?.let { space ->
        NotEnoughSpaceDialog(
            neededBytes = space.neededBytes,
            availableBytes = space.availableBytes,
            onDismiss = { onEvent(WallpapersEvent.OnSpaceShortDismiss) },
        )
    }

    if (state.isAddDialogShown) {
        AddWallpaperDialog(
            onMediaClick = {
                onEvent(WallpapersEvent.OnAddMediaClick)
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onSeriesClick = { onEvent(WallpapersEvent.OnAddSeriesClick) },
            onDismiss = { onEvent(WallpapersEvent.OnAddDismiss) },
        )
    }
}

/**
 * A card of the main list: a tap sets it, or downloads a catalog video that isn't here; while some are selected
 * ([isSelecting]) it puts the card in or out of the selection instead. Held, it is selected (the grid's
 * [selectionGestures]).
 */
@Composable
private fun WallpaperListCard(
    wallpaper: WallpaperItem,
    screenAspectRatio: Float,
    showsCollection: Boolean,
    isSelecting: Boolean,
    isSelected: Boolean,
    onEvent: (WallpapersEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    WallpaperCard(
        wallpaper = wallpaper,
        onClick = {
            onEvent(
                when {
                    !wallpaper.isDownloaded -> WallpapersEvent.OnCatalogClick(wallpaper, screenAspectRatio)
                    isSelecting -> WallpapersEvent.OnSelectionToggle(wallpaper.id)
                    else -> WallpapersEvent.OnWallpaperClick(wallpaper.id)
                }
            )
        },
        // A catalog video not here can't be selected.
        selected = isSelected.takeIf { wallpaper.isDownloaded },
        showsCollection = showsCollection,
        modifier = modifier
            .aspectRatio(1f)
            .fillMaxWidth(),
    )
}

/** The suggest of selecting wallpapers: its key in the memory of what was shown, never to be renamed. */
private const val SELECTION_SUGGEST = "list_selection"

/** Before the toolbar's own. */
private const val SELECTION_PRIORITY = 2

/** Why a catalog video's download gave up, for the user. */
@StringRes
private fun CatalogDownloadError.messageRes(): Int = when (this) {
    CatalogDownloadError.NOT_FOUND -> R.string.catalog_error_not_found
    CatalogDownloadError.SERVER -> R.string.catalog_error_server
    CatalogDownloadError.NO_SPACE -> R.string.catalog_error_no_space
    CatalogDownloadError.CORRUPTED -> R.string.catalog_error_corrupted
    CatalogDownloadError.OTHER -> R.string.catalog_error_other
}

/** The toolbar (64 dp) and its 16 dp margin, and the grid's own 8 dp gap above it. */
private val ListEndPadding = 64.dp + 16.dp + 8.dp

/** The grid's padding at its sides. */
private val ListPadding = 8.dp

/** The toolbar's distance from the screen's edges, Material's, and the room it takes at the bottom with it. */
private val ToolbarMargin = 16.dp
private val ToolbarRoom = 64.dp + ToolbarMargin

/** The blur at the top of the bar over a scrolled list, and how far the background dims it there. */
private val BarBlurRadius = 24.dp
private const val BarDimAlpha = 0.5f

@Preview
@Composable
private fun WallpapersScreenPreview() {
    WallpapersScreen(
        state = WallpapersState(
            entries = listOf(
                ListEntry.Header(ListSection.MINE, isCollapsed = false),
                ListEntry.Card(WallpaperItem(2, "", true)),
                ListEntry.Card(WallpaperItem(3, "", false, isOptimised = true)),
                ListEntry.Card(WallpaperItem(4, "", false, isGroup = true)),
                ListEntry.Header(ListSection.COLLECTION, isCollapsed = false),
                ListEntry.Card(WallpaperItem(1, null, false, BuiltInWallpaper.BLACK_HOLE)),
            ),
        ),
        eventFlow = emptyFlow(),
        onEvent = {},
    )
}
