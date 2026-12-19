package com.onthecrow.wallper.settings.di

import android.content.Context
import android.content.pm.ApplicationInfo
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.settings.AppSettingsStore
import com.onthecrow.wallper.settings.AboutApp
import com.onthecrow.wallper.settings.CreateReportUseCaseImpl
import com.onthecrow.wallper.settings.FeedbackHttp
import com.onthecrow.wallper.settings.OkHttpFeedbackHttp
import com.onthecrow.wallper.settings.SendFeedbackUseCaseImpl
import com.onthecrow.wallper.settings.aboutApp
import com.onthecrow.wallper.settings.WallpaperPickerNoticeMemoryImpl
import com.onthecrow.wallper.settings.WallpaperSettingsSourceImpl
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.settings.domain.CreateReportUseCase
import com.onthecrow.wallper.settings.domain.DebugBuild
import com.onthecrow.wallper.settings.domain.SendFeedbackUseCase
import com.onthecrow.wallper.settings.domain.WallpaperPickerNoticeMemory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SettingsLogicModule {

    @Binds
    abstract fun bindAppSettingsSource(impl: AppSettingsStore): AppSettingsSource

    @Binds
    abstract fun bindWallpaperSettingsSource(impl: WallpaperSettingsSourceImpl): WallpaperSettingsSource

    @Binds
    abstract fun bindCreateReport(impl: CreateReportUseCaseImpl): CreateReportUseCase

    @Binds
    abstract fun bindSendFeedback(impl: SendFeedbackUseCaseImpl): SendFeedbackUseCase

    @Binds
    abstract fun bindFeedbackHttp(impl: OkHttpFeedbackHttp): FeedbackHttp

    @Binds
    abstract fun bindWallpaperPickerNoticeMemory(impl: WallpaperPickerNoticeMemoryImpl): WallpaperPickerNoticeMemory

    companion object {
        @Provides
        fun provideAboutApp(@ApplicationContext context: Context): AboutApp = AboutApp { aboutApp(context) }

        @Provides
        fun provideDebugBuild(@ApplicationContext context: Context): DebugBuild = DebugBuild {
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        }
    }
}
