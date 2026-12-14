package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper

/** What the list offers of [wallpapers]: all but those gone from the server, with their previews and downloads. */
internal fun catalogEntries(
    wallpapers: List<CatalogWallpaper>,
    previews: PreviewFiles,
    downloads: Map<String, CatalogDownload>,
): List<CatalogEntry> = wallpapers
    .filter { it.id !in previews.gone }
    .map { CatalogEntry(it, previews.here[it.id], downloads[it.id]) }

/** The videos whose unfinished downloads stay: those in the catalog, and any still downloading. */
internal fun downloadsKept(wallpapers: List<CatalogWallpaper>, downloads: Map<String, CatalogDownload>): Set<String> =
    wallpapers.mapTo(HashSet()) { it.id } +
        downloads.filterValues { it is CatalogDownload.Waiting || it is CatalogDownload.Running }.keys
