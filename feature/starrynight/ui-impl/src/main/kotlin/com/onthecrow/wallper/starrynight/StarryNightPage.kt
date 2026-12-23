package com.onthecrow.wallper.starrynight

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.wallper.core.engine.BuiltInPreviews
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.editor.EditorEntry
import com.onthecrow.wallper.editor.EditorHost
import com.onthecrow.wallper.editor.EditorPage
import com.onthecrow.wallper.editor.EditorPageProvider
import com.onthecrow.wallper.starrynight.renderer.PaintingPreviewFactory
import com.onthecrow.wallper.starrynight.ui.R
import com.onthecrow.wallper.starrynight.view.LocalPaintingPreviews
import javax.inject.Inject

/** The painting's settings as a page of the editor, for the painting among the wallpapers it has open. */
internal class StarryNightPageProvider @Inject constructor(
    private val paintings: PaintingPreviewFactory,
    private val previews: BuiltInPreviews,
) : EditorPageProvider {

    @Composable
    override fun rememberPages(destination: EditorDestination, host: EditorHost): List<EditorPage> {
        // A destination is what it is for as long as its screen lives: the branch never changes.
        val wallpaperId = (destination as? EditorDestination.Edit)?.builtIns
            ?.entries?.firstOrNull { it.value == BuiltInWallpaper.STARRY_NIGHT.key }?.key
            ?: return emptyList()
        val viewModel = hiltViewModel<StarryNightSettingsViewModel>(key = KEY)
        val state = viewModel.state.collectAsStateWithLifecycle()
        // The list's picture is of the stored settings: the draft shows on the page itself.
        val picture = remember { previews.previews(BuiltInWallpaper.STARRY_NIGHT) }.collectAsStateWithLifecycle(initialValue = null)
        val isRemoved = rememberSaveable { mutableStateOf(false) }
        val label = stringResource(R.string.starry_night_kind)
        val page = remember(viewModel, host, label) {
            StarryNightPage(wallpaperId, viewModel, state, picture, isRemoved, label, host, paintings)
        }
        return remember(page) { listOf(page) }
    }
}

private class StarryNightPage(
    private val wallpaperId: Int,
    private val viewModel: StarryNightSettingsViewModel,
    private val state: State<StarryNightSettingsState>,
    private val picture: State<String?>,
    isRemoved: MutableState<Boolean>,
    private val label: String,
    private val host: EditorHost,
    private val paintings: PaintingPreviewFactory,
) : EditorPage {

    private var isRemoved by isRemoved

    override val entries: List<EditorEntry> by derivedStateOf {
        if (this.isRemoved) {
            emptyList()
        } else {
            listOf(
                EditorEntry(
                    key = KEY,
                    wallpaperId = wallpaperId,
                    picturePath = picture.value,
                    label = label,
                    isEdited = state.value.hasChanges,
                ),
            )
        }
    }

    override val canSave: Boolean get() = true

    override fun remove(key: String) {
        isRemoved = true
    }

    /** The draft becomes the wallpaper's. */
    override suspend fun save(only: String?): Boolean {
        viewModel.onEvent(StarryNightSettingsEvent.OnStore(viewModel.state.value.settings))
        return true
    }

    @Composable
    override fun Content(modifier: Modifier) {
        CompositionLocalProvider(LocalPaintingPreviews provides paintings) {
            StarryNightSettingsScreen(state = state.value, onEvent = viewModel::onEvent, modifier = modifier, host = host)
        }
    }
}

/** Of its ViewModel and of its entry in the editor. */
private const val KEY = "starry night"
