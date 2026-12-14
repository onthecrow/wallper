package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.wallpapers.catalog.CatalogDownloads
import com.onthecrow.wallper.wallpapers.domain.CancelCatalogDownloadUseCase
import com.onthecrow.wallper.wallpapers.domain.DownloadCatalogWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.ResumeCatalogDownloadsUseCase
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import javax.inject.Inject

internal class DownloadCatalogWallpaperUseCaseImpl @Inject constructor(
    private val downloads: CatalogDownloads,
) : DownloadCatalogWallpaperUseCase {
    override fun invoke(wallpaper: CatalogWallpaper, screenAspectRatio: Float) =
        downloads.start(wallpaper, screenAspectRatio)
}

internal class CancelCatalogDownloadUseCaseImpl @Inject constructor(
    private val downloads: CatalogDownloads,
) : CancelCatalogDownloadUseCase {
    override fun invoke(id: String) {
        downloads.cancel(id)
    }
}

internal class ResumeCatalogDownloadsUseCaseImpl @Inject constructor(
    private val downloads: CatalogDownloads,
) : ResumeCatalogDownloadsUseCase {
    override fun invoke() = downloads.resume()
}
