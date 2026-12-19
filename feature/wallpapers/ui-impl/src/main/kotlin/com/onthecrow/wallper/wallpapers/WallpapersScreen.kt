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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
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
import com.onthecrow.wallper.core.designsystem.component.FAB
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.wallpapers.model.ListEntry
import com.onthecrow.wallper.wallpapers.model.ListSection
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.wallpapers.ui.R
import com.onthecrow.wallper.wallpapers.view.AddWallpaperDialog
import com.onthecrow.wallper.wallpapers.view.ListSectionHeader
import com.onthecrow.wallper.wallpapers.view.ListViewMenu
import com.onthecrow.wallper.wallpapers.view.NoneOfMineCard
import com.onthecrow.wallper.wallpapers.view.WallpaperCard
import com.onthecrow.wallper.wallpapers.view.WallperTitle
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
    val hazeState = rememberHazeState()
    // The list goes on under the bar, which is clear: at the list's top the active card's glow reaches over it.
    // Scrolled, what goes under the bar is blurred and dimmed, the most at the top and not at all at its bottom
    // edge, fading in and out.
    val isScrolled by remember { derivedStateOf { gridState.canScrollBackward } }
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
                    actionIconContentColor = MaterialTheme.colorScheme.primary,
                ),
                actions = {
                    ListViewMenu(
                        view = state.view,
                        onGroupedChange = { onEvent(WallpapersEvent.OnGroupedChange(it)) },
                        onSortPick = { onEvent(WallpapersEvent.OnSortPick(it)) },
                        onFilterPick = { onEvent(WallpapersEvent.OnFilterPick(it)) },
                    )
                    IconButton(onClick = { onEvent(WallpapersEvent.OnSettingsClick) }) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_settings),
                            contentDescription = stringResource(id = R.string.settings),
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FAB(contentDescription = stringResource(R.string.add_wallpaper)) {
                onEvent(WallpapersEvent.OnAddClick)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) {
        // The grid goes on under the bar and the system's navigation, so that the active card's glow does too
        // instead of ending in a line at the grid's edge. It fills the screen even with a row or two: a lazy grid
        // is only as tall as its content otherwise, and clips the glow below the last row.
        LazyVerticalGrid(
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
            // At the end the last row stops above the «+», not under it.
            contentPadding = PaddingValues(
                start = 8.dp,
                top = it.calculateTopPadding() + 8.dp,
                end = 8.dp,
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
                        // In sections, the collection's title says it.
                        showsCollection = !state.view.grouped,
                        onEvent = onEvent,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    state.deleteCandidate?.let { id ->
        val item = state.items.firstOrNull { it.id == id }
        DeleteWallpaperDialog(
            onConfirm = { onEvent(WallpapersEvent.OnDeleteConfirm(id)) },
            onDismiss = { onEvent(WallpapersEvent.OnDeleteDismiss) },
            text = when {
                // A group keeps no files: only it goes.
                item?.isGroup == true -> stringResource(R.string.delete_group_text)
                item?.catalogId != null -> stringResource(R.string.delete_catalog_text)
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
            offersSeries = state.offersSeries,
            onMediaClick = {
                onEvent(WallpapersEvent.OnAddMediaClick)
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onSeriesClick = { onEvent(WallpapersEvent.OnAddSeriesClick) },
            onDismiss = { onEvent(WallpapersEvent.OnAddDismiss) },
        )
    }
}

/** A card of the main list: a tap sets it, or downloads a catalog video that isn't here. */
@Composable
private fun WallpaperListCard(
    wallpaper: WallpaperItem,
    screenAspectRatio: Float,
    showsCollection: Boolean,
    onEvent: (WallpapersEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    WallpaperCard(
        wallpaper = wallpaper,
        onClick = {
            onEvent(
                if (wallpaper.isDownloaded) {
                    WallpapersEvent.OnWallpaperClick(wallpaper.id)
                } else {
                    WallpapersEvent.OnCatalogClick(wallpaper, screenAspectRatio)
                }
            )
        },
        onEditClick = {
            val builtIn = wallpaper.builtIn
            onEvent(
                when {
                    builtIn != null -> WallpapersEvent.OnBuiltInSettingsClick(builtIn)
                    wallpaper.isGroup -> WallpapersEvent.OnGroupEditClick(wallpaper.id)
                    else -> WallpapersEvent.OnEditClick(wallpaper.id)
                }
            )
        },
        onDeleteClick = { onEvent(WallpapersEvent.OnDeleteClick(wallpaper.id)) },
        showsCollection = showsCollection,
        modifier = modifier
            .aspectRatio(1f)
            .fillMaxWidth(),
    )
}

/** Why a catalog video's download gave up, for the user. */
@StringRes
private fun CatalogDownloadError.messageRes(): Int = when (this) {
    CatalogDownloadError.NOT_FOUND -> R.string.catalog_error_not_found
    CatalogDownloadError.SERVER -> R.string.catalog_error_server
    CatalogDownloadError.NO_SPACE -> R.string.catalog_error_no_space
    CatalogDownloadError.CORRUPTED -> R.string.catalog_error_corrupted
    CatalogDownloadError.OTHER -> R.string.catalog_error_other
}

/** The «+» (56 dp) and its 16 dp margin, and the grid's own 8 dp gap above it. */
private val ListEndPadding = 56.dp + 16.dp + 8.dp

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
