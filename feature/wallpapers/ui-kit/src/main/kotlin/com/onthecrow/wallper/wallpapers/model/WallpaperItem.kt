package com.onthecrow.wallper.wallpapers.model

import androidx.compose.runtime.Immutable
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper

/**
 * A card of the list. Immutable, so that Compose compares cards by value: every change to the list (a catalog
 * preview that arrived, a download's progress) makes all its items anew, and a card that compared by identity
 * would be composed again each time, while the list scrolls too.
 */
@Immutable
data class WallpaperItem(
    /** The row's; [NOT_DOWNLOADED] for a catalog video that isn't here yet. */
    val id: Int,
    /** Null while there is nothing to show: a built-in's preview or a series' picture is still being made. */
    val picturePath: String?,
    val isActive: Boolean,
    /** Set for the wallpapers that ship with the app: they have settings instead of media, and stay. */
    val builtIn: BuiltInWallpaper? = null,
    /** The user's picture: neither a video, a series nor a built-in. */
    val isPicture: Boolean = false,
    /** The user's video kept only as an optimised export: it can't be edited, only deleted. */
    val isOptimised: Boolean = false,
    /** A group (a series): its picture is made of its [cover]'s. */
    val isGroup: Boolean = false,
    /** A group's first members, whose pictures make its picture (`MakeSeriesPictureUseCase`). */
    val cover: List<WallpaperItem> = emptyList(),
    /** A video of the app's catalog, downloaded ([isDownloaded]) or not. */
    val catalogId: String? = null,
    /**
     * The catalog's entry while the video is in the catalog: what a download needs, and what its «Collection» label
     * says. A download no longer in the catalog (or while there is none to go by) is the user's like any other.
     */
    val catalog: CatalogWallpaper? = null,
    /** A catalog video's download while it goes, or after it failed. */
    val download: CatalogDownload? = null,
) {
    /** A catalog video not here yet is only a picture and a download icon: no actions, no glow. */
    val isDownloaded: Boolean get() = id != NOT_DOWNLOADED

    val isDownloading: Boolean get() = download is CatalogDownload.Waiting || download is CatalogDownload.Running

    /** It has a pencil: everything but an optimised video, which keeps no original to edit. */
    val isEditable: Boolean get() = isDownloaded && !isOptimised

    /** The list's key: a catalog video keeps its card when its download becomes a row. */
    val key: Any get() = catalogId?.let { "catalog:$it" } ?: id

    /** The built-ins whose rendered previews this item's picture shows. */
    val previewsShown: List<BuiltInWallpaper> get() = listOfNotNull(builtIn) + cover.mapNotNull { it.builtIn }

    /** Its picture is made in the background: until it is there, the card shows the placeholder's colour. */
    val isPictureMade: Boolean get() = builtIn != null || isGroup || !isDownloaded

    companion object {
        const val NOT_DOWNLOADED = -1
    }
}

/** A catalog video not downloaded yet: its preview once it is here, and its download. */
fun CatalogEntry.toItem() = WallpaperItem(
    id = WallpaperItem.NOT_DOWNLOADED,
    picturePath = previewPath,
    isActive = false,
    catalogId = wallpaper.id,
    catalog = wallpaper,
    download = download,
)

/**
 * A built-in's picture is its preview once it is rendered ([previews]: null for one this device can't render),
 * and so it is in a group's cover. A group's picture is the one made of its cover, from [seriesPictures].
 */
fun WallpaperItem.withPreviews(
    previews: Map<BuiltInWallpaper, String?>,
    seriesPictures: Map<Int, String> = emptyMap(),
): WallpaperItem = when {
    builtIn != null -> copy(picturePath = previews[builtIn])
    isGroup -> copy(picturePath = seriesPictures[id], cover = cover.withPreviews(previews))
    else -> this
}

fun List<WallpaperItem>.withPreviews(
    previews: Map<BuiltInWallpaper, String?>,
    seriesPictures: Map<Int, String> = emptyMap(),
): List<WallpaperItem> = map { it.withPreviews(previews, seriesPictures) }

/** Wallpapers in [sort]: by when each was added, its id, which a row keeps through its edits. */
fun List<WallpaperItem>.inOrder(sort: MainListSort): List<WallpaperItem> = when (sort) {
    MainListSort.NEWEST -> sortedByDescending { it.id }
    MainListSort.OLDEST -> sortedBy { it.id }
}
