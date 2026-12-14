package com.onthecrow.wallper.wallpapers.domain.model

/** How a catalog video's download goes; none while it isn't downloading. */
sealed interface CatalogDownload {
    /** Downloaded so far, from 0 to 1; null while not known. */
    val progress: Float?

    /** Waiting to start or to go on: for the network, or before it tries again. */
    data class Waiting(override val progress: Float?) : CatalogDownload

    data class Running(override val progress: Float?) : CatalogDownload

    /** It gave up, for [error]: the video is to be downloaded again. */
    data class Failed(val error: CatalogDownloadError) : CatalogDownload {
        override val progress: Float? get() = null
    }
}

/** Why a download gave up. A lost connection isn't one: the download waits for the network. */
enum class CatalogDownloadError {
    /** The server has no such file: the catalog is ahead of the files or behind them. */
    NOT_FOUND,

    /** The server kept refusing: its daily limit, or it is down. */
    SERVER,

    /** Not enough room on the phone. */
    NO_SPACE,

    /** What came isn't the file the catalog describes. */
    CORRUPTED,
    OTHER,
}

/** A catalog video as the list shows it: its preview once it is here, and its download while there is one. */
data class CatalogEntry(
    val wallpaper: CatalogWallpaper,
    val previewPath: String?,
    val download: CatalogDownload?,
)
