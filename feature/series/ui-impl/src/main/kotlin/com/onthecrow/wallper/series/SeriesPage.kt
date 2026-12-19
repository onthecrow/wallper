package com.onthecrow.wallper.series

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.wallper.core.engine.SeriesPreviews
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.editor.EditorEntry
import com.onthecrow.wallper.editor.EditorHost
import com.onthecrow.wallper.editor.EditorPage
import com.onthecrow.wallper.editor.EditorPageProvider
import com.onthecrow.wallper.series.preview.LocalSeriesPreviews
import com.onthecrow.wallper.series.ui.R
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** The series' screen as a page of the editor: one for each series among the wallpapers it has open. */
internal class SeriesPageProvider @Inject constructor(
    private val seriesPreviews: SeriesPreviews,
) : EditorPageProvider {

    @Composable
    override fun rememberPages(destination: EditorDestination, host: EditorHost): List<EditorPage> {
        // A destination is what it is for as long as its screen lives: the same series, in the same order.
        val ids = (destination as? EditorDestination.Edit)?.let { edit -> edit.wallpaperIds.filter { it in edit.seriesIds } }
        if (ids.isNullOrEmpty()) return emptyList()
        return ids.map { id -> key(id) { rememberSeriesPage(id, host) } }
    }

    @Composable
    private fun rememberSeriesPage(groupId: Int, host: EditorHost): EditorPage {
        val viewModel = hiltViewModel<GroupEditorViewModel, GroupEditorViewModel.Factory>(
            key = "series:$groupId",
            creationCallback = { factory -> factory.create(WallpaperGroupDestination(groupId)) },
        )
        val state = viewModel.state.collectAsStateWithLifecycle()
        val isRemoved = rememberSaveable { mutableStateOf(false) }
        val label = stringResource(R.string.series_kind)
        return remember(viewModel, host, label) { SeriesPage(groupId, viewModel, state, isRemoved, label, host, seriesPreviews) }
    }
}

private class SeriesPage(
    private val groupId: Int,
    private val viewModel: GroupEditorViewModel,
    private val state: State<GroupEditorState>,
    isRemoved: MutableState<Boolean>,
    private val label: String,
    private val host: EditorHost,
    private val seriesPreviews: SeriesPreviews,
) : EditorPage {

    private var isRemoved by isRemoved
    private val key = "series:$groupId"

    override val entries: List<EditorEntry> by derivedStateOf {
        if (this.isRemoved) {
            emptyList()
        } else {
            val state = state.value
            listOf(
                EditorEntry(
                    key = key,
                    wallpaperId = groupId,
                    // Its first member's picture: the series' own is made of its saved members.
                    picturePath = state.memberItems.firstNotNullOfOrNull { it.picturePath },
                    isReady = state.isLoaded,
                    label = label,
                ),
            )
        }
    }

    /** Read, and with members enough to be a series. */
    override val canSave: Boolean get() = state.value.canSave

    override fun remove(key: String) {
        isRemoved = true
    }

    /** As its own Save, but the screen stays: the editor closes when all is saved. */
    override suspend fun save(): Boolean {
        val before = viewModel.state.value
        viewModel.onEvent(GroupEditorEvent.OnHostSave)
        return viewModel.state.first { it.savedRuns > before.savedRuns || it.failedRuns > before.failedRuns }
            .savedRuns > before.savedRuns
    }

    @Composable
    override fun Content(modifier: Modifier) {
        CompositionLocalProvider(LocalSeriesPreviews provides seriesPreviews) {
            GroupEditorScreen(
                state = state.value,
                eventFlow = viewModel.eventFlow,
                onEvent = viewModel::onEvent,
                modifier = modifier,
                host = host,
            )
        }
    }
}
