package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import java.io.File

/**
 * Where the catalog keeps its files, in device-protected storage like everything else of the wallpapers: each
 * preview, downloaded once ([previews]), and the downloads under way ([downloads]). A download is moved into the
 * wallpapers' storage once it is checked.
 */
internal class CatalogFiles(root: File) {
    val previews = File(root, "previews")
    val downloads = File(root, "downloads")

    fun preview(wallpaper: CatalogWallpaper) = File(previews, wallpaper.previewUrl.fileName)

    /**
     * The download of [wallpaper]'s video so far, among the downloads of its id ([downloadsOf]). Its name changes
     * with the file, so a new version never goes on from an old one.
     */
    fun download(wallpaper: CatalogWallpaper) = File(downloadsOf(wallpaper.id), wallpaper.videoUrl.fileName + PART)

    /** Failed attempts in a row that brought nothing ([DownloadAttempts]), beside the download of [id]. */
    fun attempts(id: String) = File(downloadsOf(id), "attempts")

    /** Everything downloaded so far of the video [id]: a cancelled download deletes it. */
    fun downloadsOf(id: String) = File(downloads, id)

    /** Downloads under way of any video but [ids] go: what was left of videos no longer in the catalog. */
    fun retainDownloads(ids: Set<String>) {
        downloads.listFiles()?.filter { it.name !in ids }?.forEach(File::deleteRecursively)
    }

    companion object {
        /** A download's file until it is checked ([download]). */
        const val PART = ".part"
    }
}
