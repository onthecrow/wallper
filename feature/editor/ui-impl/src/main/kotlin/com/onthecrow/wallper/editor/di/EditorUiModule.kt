package com.onthecrow.wallper.editor.di

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.wallper.core.navigation.FeatureEntry
import com.onthecrow.wallper.core.navigation.featureEntry
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.editor.EditorHostScreen
import com.onthecrow.wallper.editor.EditorHostViewModel
import com.onthecrow.wallper.editor.EditorPageProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal object EditorUiModule {

    @Provides
    @IntoSet
    fun provideNewWallpaperEntry(providers: Set<@JvmSuppressWildcards EditorPageProvider>): FeatureEntry<*> {
        val pages = providers.inOrder()
        return featureEntry<EditorDestination.New> { destination, modifier -> EditorEntry(destination, pages, modifier) }
    }

    @Provides
    @IntoSet
    fun provideEditWallpaperEntry(providers: Set<@JvmSuppressWildcards EditorPageProvider>): FeatureEntry<*> {
        val pages = providers.inOrder()
        return featureEntry<EditorDestination.Edit> { destination, modifier -> EditorEntry(destination, pages, modifier) }
    }

    /** A set has no order of its own, and the pages are remembered by their place. */
    private fun Set<EditorPageProvider>.inOrder(): List<EditorPageProvider> = sortedBy { it::class.java.name }
}

@Composable
private fun EditorEntry(destination: EditorDestination, providers: List<EditorPageProvider>, modifier: Modifier) {
    val viewModel = hiltViewModel<EditorHostViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    EditorHostScreen(
        destination = destination,
        providers = providers,
        state = state,
        onEvent = viewModel::onEvent,
        modifier = modifier,
    )
}
