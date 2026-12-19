package com.onthecrow.wallper.wallpapers.di

import com.onthecrow.wallper.wallpapers.CancelCatalogDownloadUseCaseImpl
import com.onthecrow.wallper.wallpapers.ResumeCatalogDownloadsUseCaseImpl
import com.onthecrow.wallper.wallpapers.SeriesTintNoticeMemoryImpl
import com.onthecrow.wallper.wallpapers.domain.SeriesTintNoticeMemory
import com.onthecrow.wallper.wallpapers.CatalogNoticeMemoryImpl
import com.onthecrow.wallper.wallpapers.DownloadCatalogWallpaperUseCaseImpl
import com.onthecrow.wallper.wallpapers.ObserveCatalogUseCaseImpl
import com.onthecrow.wallper.wallpapers.catalog.CatalogFiles
import com.onthecrow.wallper.wallpapers.catalog.CatalogHttp
import com.onthecrow.wallper.wallpapers.catalog.CatalogSpace
import com.onthecrow.wallper.wallpapers.catalog.OkHttpCatalogHttp
import com.onthecrow.wallper.wallpapers.catalog.StorageCatalogSpace
import com.onthecrow.wallper.wallpapers.domain.CancelCatalogDownloadUseCase
import com.onthecrow.wallper.wallpapers.domain.ResumeCatalogDownloadsUseCase
import com.onthecrow.wallper.wallpapers.domain.CatalogNoticeMemory
import com.onthecrow.wallper.wallpapers.domain.DownloadCatalogWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveCatalogUseCase
import android.content.Context
import com.onthecrow.wallper.core.engine.ActiveWallpaperSource
import com.onthecrow.wallper.core.engine.WallpaperSpecSource
import com.onthecrow.wallper.wallpapers.ActivateWallpaperUseCaseImpl
import com.onthecrow.wallper.wallpapers.ActiveWallpaperSourceImpl
import com.onthecrow.wallper.wallpapers.WallpaperSpecSourceImpl
import com.onthecrow.wallper.wallpapers.AddWallpaperUseCaseImpl
import com.onthecrow.wallper.wallpapers.DeleteWallpaperUseCaseImpl
import com.onthecrow.wallper.wallpapers.GetWallpaperUseCaseImpl
import com.onthecrow.wallper.wallpapers.MakeSeriesPictureUseCaseImpl
import com.onthecrow.wallper.wallpapers.ObserveWallpaperStorageUseCaseImpl
import com.onthecrow.wallper.wallpapers.ObserveWallpapersUseCaseImpl
import com.onthecrow.wallper.wallpapers.SaveWallpaperGroupUseCaseImpl
import com.onthecrow.wallper.wallpapers.SwipeHintMemoryImpl
import com.onthecrow.wallper.wallpapers.UpdateWallpaperUseCaseImpl
import com.onthecrow.wallper.wallpapers.ExtractorVideoFrameSizes
import com.onthecrow.wallper.wallpapers.VideoFrameSizes
import com.onthecrow.wallper.wallpapers.data.database.WallpaperDao
import com.onthecrow.wallper.wallpapers.data.database.WallpapersDatabase
import com.onthecrow.wallper.wallpapers.series.SeriesPictures
import com.onthecrow.wallper.wallpapers.domain.ActivateWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.AddWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.DeleteWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.GetWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.MakeSeriesPictureUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpaperStorageUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpapersUseCase
import com.onthecrow.wallper.wallpapers.domain.SaveWallpaperGroupUseCase
import com.onthecrow.wallper.wallpapers.domain.SwipeHintMemory
import com.onthecrow.wallper.wallpapers.domain.UpdateWallpaperUseCase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WallpapersLogicModule {

    @Binds
    abstract fun bindVideoFrameSizes(impl: ExtractorVideoFrameSizes): VideoFrameSizes

    @Binds
    abstract fun bindObserveWallpapers(impl: ObserveWallpapersUseCaseImpl): ObserveWallpapersUseCase

    @Binds
    abstract fun bindActivateWallpaper(impl: ActivateWallpaperUseCaseImpl): ActivateWallpaperUseCase

    @Binds
    abstract fun bindDeleteWallpaper(impl: DeleteWallpaperUseCaseImpl): DeleteWallpaperUseCase

    @Binds
    abstract fun bindGetWallpaper(impl: GetWallpaperUseCaseImpl): GetWallpaperUseCase

    @Binds
    abstract fun bindAddWallpaper(impl: AddWallpaperUseCaseImpl): AddWallpaperUseCase

    @Binds
    abstract fun bindUpdateWallpaper(impl: UpdateWallpaperUseCaseImpl): UpdateWallpaperUseCase

    @Binds
    abstract fun bindObserveWallpaperStorage(impl: ObserveWallpaperStorageUseCaseImpl): ObserveWallpaperStorageUseCase

    @Binds
    abstract fun bindSaveWallpaperGroup(impl: SaveWallpaperGroupUseCaseImpl): SaveWallpaperGroupUseCase

    @Binds
    abstract fun bindActiveWallpaperSource(impl: ActiveWallpaperSourceImpl): ActiveWallpaperSource

    @Binds
    abstract fun bindWallpaperSpecSource(impl: WallpaperSpecSourceImpl): WallpaperSpecSource

    @Binds
    abstract fun bindMakeSeriesPicture(impl: MakeSeriesPictureUseCaseImpl): MakeSeriesPictureUseCase

    @Binds
    abstract fun bindSwipeHintMemory(impl: SwipeHintMemoryImpl): SwipeHintMemory

    @Binds
    abstract fun bindObserveCatalog(impl: ObserveCatalogUseCaseImpl): ObserveCatalogUseCase

    @Binds
    abstract fun bindDownloadCatalogWallpaper(impl: DownloadCatalogWallpaperUseCaseImpl): DownloadCatalogWallpaperUseCase

    @Binds
    abstract fun bindCancelCatalogDownload(impl: CancelCatalogDownloadUseCaseImpl): CancelCatalogDownloadUseCase

    @Binds
    abstract fun bindResumeCatalogDownloads(impl: ResumeCatalogDownloadsUseCaseImpl): ResumeCatalogDownloadsUseCase

    @Binds
    abstract fun bindSeriesTintNoticeMemory(impl: SeriesTintNoticeMemoryImpl): SeriesTintNoticeMemory

    @Binds
    abstract fun bindCatalogNoticeMemory(impl: CatalogNoticeMemoryImpl): CatalogNoticeMemory

    @Binds
    abstract fun bindCatalogHttp(impl: OkHttpCatalogHttp): CatalogHttp

    @Binds
    abstract fun bindCatalogSpace(impl: StorageCatalogSpace): CatalogSpace

    companion object {

        /** In device-protected storage: the wallpaper service reads it in direct boot. */
        @Provides
        @Singleton
        fun provideDatabase(@ApplicationContext context: Context): WallpapersDatabase =
            WallpapersDatabase.builder(context.createDeviceProtectedStorageContext()).build()

        @Provides
        fun provideWallpaperDao(database: WallpapersDatabase): WallpaperDao = database.wallpaperDao()

        /** Beside the black hole's previews, in device-protected storage like everything the list shows. */
        @Provides
        @Singleton
        fun provideSeriesPictures(@ApplicationContext context: Context): SeriesPictures =
            SeriesPictures(File(context.createDeviceProtectedStorageContext().filesDir, "previews/series"))

        /** Device-protected like the wallpapers' files: a download is moved among them, within one volume. */
        @Provides
        @Singleton
        fun provideCatalogFiles(@ApplicationContext context: Context): CatalogFiles =
            CatalogFiles(File(context.createDeviceProtectedStorageContext().filesDir, "catalog"))
    }
}
