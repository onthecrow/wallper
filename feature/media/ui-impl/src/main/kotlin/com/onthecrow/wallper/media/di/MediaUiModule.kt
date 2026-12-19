package com.onthecrow.wallper.media.di

import com.onthecrow.wallper.editor.EditorPageProvider
import com.onthecrow.wallper.media.MediaPageProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal interface MediaUiModule {

    @Binds
    @IntoSet
    fun bindMediaPages(provider: MediaPageProvider): EditorPageProvider
}
