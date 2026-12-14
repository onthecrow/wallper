package com.onthecrow.wallper.wallpapers.domain

import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper

/**
 * Downloads the video in the background and adds it as a wallpaper as it is: cropped to the middle in
 * [screenAspectRatio] (width / height), whole, without a tint. It doesn't become the active one. Does nothing
 * while it is downloading already.
 */
interface DownloadCatalogWallpaperUseCase {
    /** Returns whether it can start now: false while the phone is offline, and it starts once it is online. */
    operator fun invoke(wallpaper: CatalogWallpaper, screenAspectRatio: Float): Boolean
}
