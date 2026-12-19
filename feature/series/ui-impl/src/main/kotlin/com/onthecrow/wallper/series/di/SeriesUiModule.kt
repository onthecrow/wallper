package com.onthecrow.wallper.series.di

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.wallper.core.engine.SeriesPreviews
import com.onthecrow.wallper.core.navigation.FeatureEntry
import com.onthecrow.wallper.core.navigation.featureEntry
import com.onthecrow.wallper.series.GroupEditorScreen
import com.onthecrow.wallper.series.GroupEditorViewModel
import com.onthecrow.wallper.series.WallpaperGroupDestination
import com.onthecrow.wallper.series.preview.LocalSeriesPreviews
import com.onthecrow.wallper.editor.EditorPageProvider
import com.onthecrow.wallper.series.SeriesPageProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal object SeriesUiModule {

    @Provides
    @IntoSet
    fun provideWallpaperGroupEntry(seriesPreviews: SeriesPreviews): FeatureEntry<*> =
        featureEntry<WallpaperGroupDestination> { destination, modifier ->
            val viewModel = hiltViewModel<GroupEditorViewModel, GroupEditorViewModel.Factory>(
                creationCallback = { factory -> factory.create(destination) },
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalSeriesPreviews provides seriesPreviews) {
                GroupEditorScreen(
                    state = state,
                    eventFlow = viewModel.eventFlow,
                    onEvent = viewModel::onEvent,
                    modifier = modifier,
                )
            }
        }

    @Provides
    @IntoSet
    fun provideSeriesPages(provider: SeriesPageProvider): EditorPageProvider = provider
}
