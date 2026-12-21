package com.onthecrow.wallper.wallpapers.model

import androidx.compose.runtime.Immutable
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListGrouping
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry

/**
 * The main list's sections, in their order: by whose a wallpaper is ([MainListGrouping.SOURCE]: [MINE],
 * [COLLECTION]) or by what it is ([MainListGrouping.TYPE]: the rest). The folded ones of the second kind are
 * stored by name (`AppSettings.collapsedTypeSections`): never rename one.
 */
internal enum class ListSection {
    /** What the user made: wallpapers from the gallery, series, downloads no longer in the catalog. */
    MINE,

    /** What Wallper gives: the built-ins, then the catalog's videos, downloaded or not. */
    COLLECTION,

    SERIES,

    /** The user's videos and the downloads: every video on the phone. */
    VIDEOS,
    PICTURES,

    /** The built-ins. */
    ANIMATIONS,

    /** The catalog's videos not on the phone: not wallpapers yet, so apart from [VIDEOS], which they would bury. */
    OFFERS;

    companion object {
        /** What is on the phone, by what it is. */
        val TYPES = listOf(SERIES, VIDEOS, PICTURES, ANIMATIONS)
    }
}

/** How the main list shows its wallpapers, as the user left it (the app's settings). */
@Immutable
internal data class ListView(
    /** In [ListSection]s of one kind or the other; or one list, nothing folded. */
    val grouping: MainListGrouping = MainListGrouping.SOURCE,
    val sort: MainListSort = MainListSort.NEWEST,
    val collectionFilter: CollectionFilter = CollectionFilter.ALL,
    val collapsed: Set<ListSection> = emptySet(),
) {
    /** The section the catalog's offers are in, folded, doesn't ask for the catalog: no previews, no Remote Config. */
    val wantsCatalog: Boolean
        get() = when (grouping) {
            MainListGrouping.SOURCE -> ListSection.COLLECTION !in collapsed
            MainListGrouping.TYPE -> ListSection.OFFERS !in collapsed
            MainListGrouping.NONE -> true
        }
}

internal fun AppSettings.listView() = ListView(
    grouping = mainListGrouping,
    sort = mainListSort,
    collectionFilter = collectionFilter,
    collapsed = setOfNotNull(
        ListSection.MINE.takeIf { myWallpapersCollapsed },
        ListSection.COLLECTION.takeIf { collectionCollapsed },
    ) + ListSection.entries.filter { it.name in collapsedTypeSections },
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
 * The main list: the user's own wallpapers ([ListSection.MINE]), then the collection ([ListSection.COLLECTION]: the
 * built-ins and the catalog's videos), each under its title. What is on the phone comes first in [ListView.sort] by
 * when it came (its id, which a row keeps through its edits: a built-in with the app, a download when it was done),
 * then the catalog's offers, the videos not downloaded, in its order ([onPhoneThenOffers]). A download whose video the
 * catalog no longer has is the user's like any other; with no catalog to go by ([catalog] null: not loaded, switched
 * off, or the collection folded) nothing is offered and every download stays in the collection. A folded section
 * keeps only the active wallpaper; [CollectionFilter.ON_PHONE] leaves out the offers not being downloaded. The
 * collection's title shows while it has anything, or while it is folded (to unfold it).
 *
 * By type ([MainListGrouping.TYPE]) what is on the phone is parted by what it is ([ListSection.TYPES], each in
 * [ListView.sort], a section with nothing left out), a download among the videos; then the offers under a title of
 * their own, shown as the collection's is. Not grouped, it is one list without titles: everything on the phone,
 * then the offers.
 *
 * [rows] are the wallpapers there are, those this device can draw.
 */
internal fun listEntries(rows: List<WallpaperItem>, catalog: List<CatalogEntry>?, view: ListView): List<ListEntry> {
    when (view.grouping) {
        MainListGrouping.NONE -> return onPhoneThenOffers(rows, catalog, view).map { ListEntry.Card(it) }
        MainListGrouping.TYPE -> return byType(rows, catalog, view)
        MainListGrouping.SOURCE -> Unit
    }
    val listed = catalog?.mapTo(HashSet()) { it.wallpaper.id }
    val inCollection = { row: WallpaperItem ->
        row.builtIn != null || (row.catalogId != null && (listed == null || row.catalogId in listed))
    }
    val mine = rows.filterNot(inCollection).inOrder(view.sort)
    val collection = onPhoneThenOffers(rows.filter(inCollection), catalog, view)
    return buildList {
        addSection(ListSection.MINE, mine, view)
        if (mine.isEmpty() && ListSection.MINE !in view.collapsed) add(ListEntry.NoneOfMine)
        if (collection.isNotEmpty() || ListSection.COLLECTION in view.collapsed) {
            addSection(ListSection.COLLECTION, collection, view)
        }
    }
}

private fun byType(rows: List<WallpaperItem>, catalog: List<CatalogEntry>?, view: ListView): List<ListEntry> {
    val (onPhone, offers) = onPhoneThenOffers(rows, catalog, view).partition { it.isDownloaded }
    val byType = onPhone.groupBy { it.typeSection }
    return buildList {
        ListSection.TYPES.forEach { section -> byType[section]?.let { addSection(section, it, view) } }
        if (offers.isNotEmpty() || ListSection.OFFERS in view.collapsed) addSection(ListSection.OFFERS, offers, view)
    }
}

/** The section of what [this], a wallpaper on the phone, is. */
private val WallpaperItem.typeSection: ListSection
    get() = when {
        isGroup -> ListSection.SERIES
        builtIn != null -> ListSection.ANIMATIONS
        isPicture -> ListSection.PICTURES
        else -> ListSection.VIDEOS
    }

/**
 * [onPhone] in [ListView.sort] by when each came, a download with its catalog video while the catalog has it (its card
 * says so, and keeps the offer's key), then the catalog's offers in its order: all of them, or with
 * [CollectionFilter.ON_PHONE] those being downloaded.
 */
private fun onPhoneThenOffers(
    onPhone: List<WallpaperItem>,
    catalog: List<CatalogEntry>?,
    view: ListView,
): List<WallpaperItem> {
    val entries = catalog.orEmpty().associateBy { it.wallpaper.id }
    val here = onPhone
        .map { row -> row.catalogId?.let(entries::get)?.let { row.copy(catalog = it.wallpaper) } ?: row }
        .inOrder(view.sort)
    val downloaded = onPhone.mapNotNullTo(HashSet()) { it.catalogId }
    val offers = catalog.orEmpty()
        .filter { it.wallpaper.id !in downloaded }
        .map { it.toItem() }
        .filter { view.collectionFilter == CollectionFilter.ALL || it.isDownloading }
    return here + offers
}

/** Folded, a section keeps the active wallpaper: the glow says what is on the phone's screen. */
private fun MutableList<ListEntry>.addSection(section: ListSection, items: List<WallpaperItem>, view: ListView) {
    val isCollapsed = section in view.collapsed
    add(ListEntry.Header(section, isCollapsed))
    items.filter { !isCollapsed || it.isActive }.mapTo(this) { ListEntry.Card(it) }
}
