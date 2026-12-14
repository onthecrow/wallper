package com.onthecrow.wallper.wallpapers.domain

/** Stops the download of the catalog video [id], and what it downloaded goes. */
interface CancelCatalogDownloadUseCase {
    operator fun invoke(id: String)
}
