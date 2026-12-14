package com.onthecrow.wallper.wallpapers.domain.model

/**
 * A video of the app's catalog. It stays on the server until the user downloads it; then it is an ordinary
 * [Wallpaper.Media] whose [Wallpaper.Media.catalogId] is [id].
 */
data class CatalogWallpaper(
    /** Stays the same across versions of the catalog: a downloaded wallpaper keeps it. */
    val id: String,
    val videoUrl: String,
    val videoBytes: Long,
    /** Of the video file, in lower-case hex: a download is checked against it. */
    val videoSha256: String,
    val previewUrl: String,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    /** The codec with its profile and level, as RFC 6381 writes them: `avc1.640033`. */
    val codecs: String,
)
