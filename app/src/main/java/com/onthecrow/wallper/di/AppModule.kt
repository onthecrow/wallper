package com.onthecrow.wallper.di

import android.app.Application
import com.onthecrow.wallper.WallperApplication
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.navigation.impl.StartDestination
import com.onthecrow.wallper.settings.domain.AppLog
import com.onthecrow.wallper.wallpapers.WallpapersDestination
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @StartDestination
    fun provideStartDestination(): Destination = WallpapersDestination

    @Provides
    fun provideAppLog(application: Application): AppLog = AppLog((application as WallperApplication).logFile::tail)
}
