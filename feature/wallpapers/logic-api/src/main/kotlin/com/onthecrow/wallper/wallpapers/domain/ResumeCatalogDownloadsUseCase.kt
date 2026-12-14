package com.onthecrow.wallper.wallpapers.domain

/**
 * Has the catalog's downloads go on after a force stop of the app, which cancels its scheduled work until the
 * app runs again. The list calls it when it opens, whether it shows the catalog or not.
 */
interface ResumeCatalogDownloadsUseCase {
    operator fun invoke()
}
