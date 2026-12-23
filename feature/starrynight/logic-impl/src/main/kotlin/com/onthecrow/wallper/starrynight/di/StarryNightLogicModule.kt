package com.onthecrow.wallper.starrynight.di

import com.onthecrow.wallper.core.engine.BuiltInWallpaperProvider
import com.onthecrow.wallper.starrynight.data.StarryNightSettingsStore
import com.onthecrow.wallper.starrynight.engine.LivePaintingPreviewFactory
import com.onthecrow.wallper.starrynight.engine.StarryNightWallpaperProvider
import com.onthecrow.wallper.starrynight.renderer.PaintingPreviewFactory
import com.onthecrow.wallper.starrynight.source.StarryNightSettingsSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal abstract class StarryNightLogicModule {

    @Binds
    @IntoSet
    abstract fun bindWallpaperProvider(impl: StarryNightWallpaperProvider): BuiltInWallpaperProvider

    @Binds
    abstract fun bindSettingsSource(impl: StarryNightSettingsStore): StarryNightSettingsSource

    @Binds
    abstract fun bindPreviewFactory(impl: LivePaintingPreviewFactory): PaintingPreviewFactory
}
