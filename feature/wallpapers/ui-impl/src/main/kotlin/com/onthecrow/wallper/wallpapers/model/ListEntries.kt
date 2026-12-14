package com.onthecrow.wallper.wallpapers.model

import androidx.compose.runtime.Immutable
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry

/** The main list's sections, in their order. */
internal enum class ListSection {
    /** What the user made: wallpapers from the gallery, series, downloads no longer in the catalog. */
    MINE,

    /** What Wallper gives: the built-ins, then the catalog's videos, downloaded or not. */
    COLLECTION,
}

/** How the main list shows its wallpapers, as the user left it (the app's settings). */
@Immutable
internal data class ListView(
    /** In [ListSection]s; otherwise one list, nothing folded. */
    val grouped: Boolean = true,
    val sort: MainListSort = MainListSort.NEWEST,
    val collectionFilter: CollectionFilter = CollectionFilter.ALL,
    val collapsed: Set<ListSection> = emptySet(),
) {
    /** A folded collection doesn't ask for the catalog: no previews, no Remote Config. */
    val wantsCatalog: Boolean get() = !grouped || ListSection.COLLECTION !in collapsed
}

internal fun AppSettings.listView() = ListView(
    grouped = mainListGrouped,
    sort = mainListSort,
    collectionFilter = collectionFilter,
    collapsed = setOfNotNull(
        ListSection.MINE.takeIf { myWallpapersCollapsed },
        ListSection.COLLECTION.takeIf { collectionCollapsed },
    ),
)

/** A row of the main list's grid: a section's title across it, a card, or what stands for none of the user's. */
@Immutable
internal sealed interface ListEntry {
    /** The grid's key: never one of a card's ([WallpaperItem.key], an id or `catalog:…`). */
    val key: Any

    data class Header(val section: ListSection, val isCollapsed: Boolean) : ListEntry {
        override val key: Any get() = "header:$section"
    }

    data class Card(val item: WallpaperItem) : ListEntry {
        override val key: Any get() = item.key
    }

    /** The user has made none yet: it says how, across the grid. */
    data object NoneOfMine : ListEntry {
        override val key: Any get() = "none:mine"
    }
}

/** The cards among [this], in order. */
internal fun List<ListEntry>.cards(): List<WallpaperItem> = mapNotNull { (it as? ListEntry.Card)?.item }

/** [withPreviews] for each card. */
internal fun List<ListEntry>.withCardPreviews(
    previews: Map<BuiltInWallpaper, String?>,
    seriesPictures: Map<Int, String>,
): List<ListEntry> = map { entry ->
    if (entry is ListEntry.Card) ListEntry.Card(entry.item.withPreviews(previews, seriesPictures)) else entry
}

/**
 * The main list: the user's own wallpapers ([ListSection.MINE], in [ListView.sort] by when each was added: its
 * id, which a row keeps through its edits), then the collection ([ListSection.COLLECTION]: the built-ins, then
 * the catalog in its order, each video its download if it is here and an offer to download it if not), each under
 * its title. A download whose video the catalog no longer has is the user's like any other; with no catalog to go
 * by ([catalog] null: not loaded, or the collection folded) nothing is offered and every download stays in the
 * collection. A folded section keeps only the active wallpaper; [CollectionFilter.ON_PHONE] leaves out the offers
 * not being downloaded. The collection's title shows while it has anything, or while it is folded (to unfold it).
 * Not [ListView.grouped], it is one list without titles ([flatEntries]).
 *
 * [rows] are the wallpapers there are, those this device can draw.
 */
internal fun listEntries(rows: List<WallpaperItem>, catalog: List<CatalogEntry>?, view: ListView): List<ListEntry> {
    val listed = catalog?.mapTo(HashSet()) { it.wallpaper.id }
    val inCollection = { row: WallpaperItem ->
        row.builtIn != null || (row.catalogId != null && (listed == null || row.catalogId in listed))
    }
    val mine = rows.filterNot(inCollection).inOrder(view.sort)
    if (!view.grouped) return flatEntries(rows, catalog, view)
    val downloads = rows.filter { it.catalogId != null }.associateBy { it.catalogId }
    val collection = rows.filter { it.builtIn != null } + if (catalog == null) {
        rows.filter { it.catalogId != null }
    } else {
        catalog.map { entry -> downloads[entry.wallpaper.id]?.copy(catalog = entry.wallpaper) ?: entry.toItem() }
    }
    val shownCollection = when (view.collectionFilter) {
        CollectionFilter.ALL -> collection
        CollectionFilter.ON_PHONE -> collection.filter { it.isDownloaded || it.isDownloading }
    }
    return buildList {
        addSection(ListSection.MINE, mine, view)
        if (mine.isEmpty() && ListSection.MINE !in view.collapsed) add(ListEntry.NoneOfMine)
        if (collection.isNotEmpty() || ListSection.COLLECTION in view.collapsed) {
            addSection(ListSection.COLLECTION, shownCollection, view)
        }
    }
}

/**
 * The main list in one: everything on the phone in [ListView.sort] by when it was added (the built-ins with the
 * app, a download when it came), then the catalog's offers in its order ([CollectionFilter.ON_PHONE]: only those
 * downloading). No card for none of the user's own: without «My wallpapers» there is nothing for it to stand in.
 */
private fun flatEntries(rows: List<WallpaperItem>, catalog: List<CatalogEntry>?, view: ListView): List<ListEntry> {
    val entries = catalog.orEmpty().associateBy { it.wallpaper.id }
    val onPhone = rows
        .map { row -> row.catalogId?.let(entries::get)?.let { row.copy(catalog = it.wallpaper) } ?: row }
        .inOrder(view.sort)
    val downloaded = rows.mapNotNullTo(HashSet()) { it.catalogId }
    val offers = catalog.orEmpty()
        .filter { it.wallpaper.id !in downloaded }
        .map { it.toItem() }
        .filter { view.collectionFilter == CollectionFilter.ALL || it.isDownloading }
    return (onPhone + offers).map { ListEntry.Card(it) }
}

/** Folded, a section keeps the active wallpaper: the glow says what is on the phone's screen. */
private fun MutableList<ListEntry>.addSection(section: ListSection, items: List<WallpaperItem>, view: ListView) {
    val isCollapsed = section in view.collapsed
    add(ListEntry.Header(section, isCollapsed))
    items.filter { !isCollapsed || it.isActive }.mapTo(this) { ListEntry.Card(it) }
}

/** Wallpapers in [sort]: by when each was added, its id, which a row keeps through its edits. */
internal fun List<WallpaperItem>.inOrder(sort: MainListSort): List<WallpaperItem> = when (sort) {
    MainListSort.NEWEST -> sortedByDescending { it.id }
    MainListSort.OLDEST -> sortedBy { it.id }
}
