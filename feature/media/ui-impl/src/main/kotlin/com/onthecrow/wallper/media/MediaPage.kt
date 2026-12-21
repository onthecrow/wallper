package com.onthecrow.wallper.media

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.wallper.core.designsystem.component.phoneframe.rememberScreenAspectRatio
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.editor.EditorEntry
import com.onthecrow.wallper.editor.EditorHost
import com.onthecrow.wallper.editor.EditorPage
import com.onthecrow.wallper.editor.EditorPageProvider
import com.onthecrow.wallper.media.crop.FramingStates
import com.onthecrow.wallper.media.crop.rememberFramingStates
import com.onthecrow.wallper.media.ui.R
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * The editor's page of the user's media: one page for all the media of a destination, picked from the gallery
 * or saved, since they are set («for all») and exported together.
 */
internal class MediaPageProvider @Inject constructor() : EditorPageProvider {

    @Composable
    override fun rememberPages(destination: EditorDestination, host: EditorHost): List<EditorPage> {
        // A destination is what it is for as long as its screen lives: the branch never changes.
        if (destination is EditorDestination.Edit && destination.mediaIds.isEmpty()) return emptyList()
        val page = rememberMediaPage(destination, host)
        return remember(page) { listOf(page) }
    }
}

@Composable
private fun rememberMediaPage(destination: EditorDestination, host: EditorHost): EditorPage {
    val viewModel = hiltViewModel<EditorViewModel, EditorViewModel.Factory>(
        key = "media",
        creationCallback = { factory -> factory.create(destination) },
    )
    val state = viewModel.state.collectAsStateWithLifecycle()
    // Here, not in the screen: a save needs every crop, whichever page is on screen.
    val framings = rememberFramingStates(rememberScreenAspectRatio())
    val snackbars = remember { SnackbarHostState() }
    val skippedMessage = stringResource(R.string.editor_skipped_files)
    val skipped = state.value.skipped
    LaunchedEffect(skipped) {
        if (skipped > 0) snackbars.showSnackbar(skippedMessage)
    }
    val pickMore = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(EditorDestination.MAX_MEDIA),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.onEvent(EditorEvent.OnMediaPicked(uris.map { it.toString() }))
    }
    val labels = MediaLabels(
        original = stringResource(R.string.editor_original),
        optimised = stringResource(R.string.editor_optimised),
    )
    return remember(viewModel, state, framings, host, labels) {
        MediaPage(
            viewModel = viewModel,
            state = state,
            framings = framings,
            host = host,
            snackbars = snackbars,
            labels = labels,
            // The saved wallpaper each media is, by its place among them.
            wallpaperIds = (destination as? EditorDestination.Edit)?.mediaIds.orEmpty(),
            // Only new wallpapers: a file added to saved ones being edited would be something else.
            onAddClick = {
                pickMore.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            }.takeIf { destination is EditorDestination.New },
        )
    }
}

private data class MediaLabels(val original: String, val optimised: String)

private class MediaPage(
    private val viewModel: EditorViewModel,
    private val state: State<EditorState>,
    private val framings: FramingStates,
    private val host: EditorHost,
    private val snackbars: SnackbarHostState,
    private val labels: MediaLabels,
    private val wallpaperIds: List<Int>,
    override val onAddClick: (() -> Unit)?,
) : EditorPage {

    override val entries: List<EditorEntry> by derivedStateOf {
        val state = state.value
        // Done, or broken: nothing of it is left in the editor.
        if (state.isClosed) return@derivedStateOf emptyList()
        state.items.map { item ->
            val media = item.media
            EditorEntry(
                key = key(item.id),
                wallpaperId = wallpaperIds.getOrNull(item.id),
                picturePath = media?.thumbnailPath,
                isReady = media != null,
                label = if (item.isOptimised && item.isVideo) labels.optimised else labels.original,
                isLabelOutlined = item.isOptimised && item.isVideo,
                isEdited = item.hasEdits || (media != null && framings.of(item.id, media).isChanged),
            )
        }
    }

    override val currentKey: String? get() = state.value.current?.let { key(it.id) }

    override val canSave: Boolean get() = state.value.canSave

    override fun show(key: String) {
        id(key)?.let { viewModel.onEvent(EditorEvent.OnItemClick(it)) }
    }

    override fun remove(key: String) {
        val id = id(key) ?: return
        framings.forget(id)
        viewModel.onEvent(EditorEvent.OnItemRemove(id))
    }

    /**
     * Every media that is ready, with its crops, or [only] that one; it ends when the page has nothing left (of
     * one alone: when that one is a wallpaper and the save is over), or the save stops.
     */
    override suspend fun save(only: String?): Boolean {
        val before = viewModel.state.value
        val onlyId = only?.let { id(it) ?: return false }
        val prepared = before.items.mapNotNull { item -> item.media?.let { item.id to it } }.toMap()
        viewModel.onEvent(EditorEvent.OnSaveClick(framings.framings(prepared), only = onlyId))
        val after = viewModel.state.first { it.isClosed || it.saveStops > before.saveStops || it.hasSaved(onlyId) }
        return after.isClosed || after.hasSaved(onlyId)
    }

    /** The save of the media [id] alone is over, and it left the editor as a wallpaper. */
    private fun EditorState.hasSaved(id: Int?): Boolean = id != null && save == null && items.none { it.id == id }

    @Composable
    override fun Content(modifier: Modifier) {
        EditorScreen(
            state = state.value,
            framings = framings,
            host = host,
            snackbars = snackbars,
            onEvent = viewModel::onEvent,
            modifier = modifier,
        )
    }

    private fun key(id: Int) = "media:$id"

    private fun id(key: String): Int? = key.removePrefix("media:").toIntOrNull()
}
