package com.onthecrow.wallper.starrynight.di

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onthecrow.wallper.core.navigation.FeatureEntry
import com.onthecrow.wallper.core.navigation.featureEntry
import com.onthecrow.wallper.editor.EditorPageProvider
import com.onthecrow.wallper.starrynight.StarryNightPageProvider
import com.onthecrow.wallper.starrynight.StarryNightSettingsDestination
import com.onthecrow.wallper.starrynight.StarryNightSettingsScreen
import com.onthecrow.wallper.starrynight.StarryNightSettingsViewModel
import com.onthecrow.wallper.starrynight.renderer.PaintingPreviewFactory
import com.onthecrow.wallper.starrynight.view.LocalPaintingPreviews
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal object StarryNightUiModule {

    @Provides
    @IntoSet
    fun provideStarryNightSettingsEntry(paintings: PaintingPreviewFactory): FeatureEntry<*> =
        featureEntry<StarryNightSettingsDestination> { _, modifier ->
            val viewModel = hiltViewModel<StarryNightSettingsViewModel>()
            val state by viewModel.state.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalPaintingPreviews provides paintings) {
                StarryNightSettingsScreen(state = state, onEvent = viewModel::onEvent, modifier = modifier)
            }
        }

    @Provides
    @IntoSet
    fun provideStarryNightPages(provider: StarryNightPageProvider): EditorPageProvider = provider
}
