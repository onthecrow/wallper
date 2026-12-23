package com.onthecrow.wallper.wallpapers.model

import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListGrouping
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import kotlin.test.Test
import kotlin.test.assertEquals

class ListEntriesTest {

    private val bySource = ListView(grouping = MainListGrouping.SOURCE)

    private val mine = WallpaperItem(1, "a", isActive = false)
    private val blackHole = WallpaperItem(2, null, isActive = false, builtIn = BuiltInWallpaper.BLACK_HOLE)
    private val download = WallpaperItem(3, "b", isActive = false, catalogId = "b")

    @Test
    fun `with no catalog to go by a download stays in the collection`() {
        val entries = listEntries(listOf(mine, download), catalog = null, bySource)

        assertEquals(
            listOf(header(ListSection.MINE), card(mine), header(ListSection.COLLECTION), card(download)),
            entries,
        )
    }

    @Test
    fun `a download its catalog no longer has is the user's own`() {
        val entries = listEntries(listOf(mine, download), catalog = listOf(entry("c")), bySource)

        assertEquals(listOf(3, 1), entries.cards().filter { it.isDownloaded }.map { it.id })
        assertEquals(header(ListSection.COLLECTION), entries[3])
    }

    @Test
    fun `in the collection what is on the phone comes first by when it came, then the offers in the catalog's order`() {
        val later = WallpaperItem(5, "d", isActive = false, catalogId = "d")
        val rows = listOf(mine, blackHole, download, later)
        val catalog = listOf(entry("a"), entry("b"), entry("c"), entry("d"))

        val newest = listEntries(rows, catalog, bySource)
        val oldest = listEntries(rows, catalog, bySource.copy(sort = MainListSort.OLDEST))

        // After «My wallpapers»' title, its card and the collection's title. Downloads keep their catalog keys.
        assertEquals(listOf("catalog:d", "catalog:b", "2", "catalog:a", "catalog:c"), newest.drop(3).map { it.key.toString() })
        assertEquals(listOf("2", "catalog:b", "catalog:d", "catalog:a", "catalog:c"), oldest.drop(3).map { it.key.toString() })
        assertEquals("b", newest.cards().single { it.id == 3 }.catalog?.id)
    }

    @Test
    fun `on this phone leaves the collection's offers out but those downloading, after what is here`() {
        val catalog = listOf(entry("a"), entry("b"), entry("c").copy(download = CatalogDownload.Running(0.5f)))

        val entries = listEntries(listOf(blackHole, download), catalog, bySource.copy(collectionFilter = CollectionFilter.ON_PHONE))

        // After «My wallpapers»' title, the card for none of the user's own and the collection's title.
        assertEquals(listOf("catalog:b", "2", "catalog:c"), entries.drop(3).map { it.key.toString() })
    }

    @Test
    fun `a folded collection keeps its title to unfold it by, even with nothing in it`() {
        val folded = bySource.copy(collapsed = setOf(ListSection.COLLECTION))

        assertEquals(
            listOf(header(ListSection.MINE), card(mine), header(ListSection.COLLECTION, isCollapsed = true)),
            listEntries(listOf(mine), catalog = null, folded),
        )
        // Unfolded with nothing in it, it has none.
        assertEquals(listOf(header(ListSection.MINE), card(mine)), listEntries(listOf(mine), catalog = null, bySource))
    }

    @Test
    fun `a folded section of the user's own has no card saying there are none`() {
        val folded = bySource.copy(collapsed = setOf(ListSection.MINE))

        assertEquals(
            listOf(header(ListSection.MINE, isCollapsed = true), header(ListSection.COLLECTION), card(blackHole)),
            listEntries(listOf(blackHole), catalog = null, folded),
        )
    }

    @Test
    fun `ungrouped, everything on the phone is one list by when it was added, then the offers, nothing folded`() {
        val rows = listOf(mine, blackHole, download)
        val catalog = listOf(entry("a"), entry("b"))
        val flat = ListView(grouping = MainListGrouping.NONE, collapsed = ListSection.entries.toSet())

        val newest = listEntries(rows, catalog, flat)
        val oldest = listEntries(rows, catalog, flat.copy(sort = MainListSort.OLDEST))

        // The download (3) keeps its catalog key, so that its card stays when it came.
        assertEquals(listOf("catalog:b", "2", "1", "catalog:a"), newest.map { it.key.toString() })
        assertEquals(listOf("1", "2", "catalog:b", "catalog:a"), oldest.map { it.key.toString() })
        // Its card says it is the collection's: no section does.
        assertEquals("b", newest.cards().first().catalog?.id)
    }

    @Test
    fun `ungrouped, on this phone leaves out the offers not downloading, and none of the user's own has no card`() {
        val catalog = listOf(entry("a"), entry("c").copy(download = CatalogDownload.Running(0.5f)))

        val entries = listEntries(listOf(blackHole), catalog, ListView(grouping = MainListGrouping.NONE, collectionFilter = CollectionFilter.ON_PHONE))

        assertEquals(listOf("2", "catalog:c"), entries.map { it.key.toString() })
    }

    @Test
    fun `by type what is on the phone is parted by what it is, a download among the videos, then the offers`() {
        val series = WallpaperItem(6, null, isActive = false, isGroup = true)
        val picture = WallpaperItem(7, "p", isActive = false, isPicture = true)
        val video = WallpaperItem(8, "v", isActive = false)
        val rows = listOf(mine, blackHole, download, series, picture, video)
        val byType = ListView(grouping = MainListGrouping.TYPE)

        val entries = listEntries(rows, listOf(entry("a"), entry("b")), byType)

        assertEquals(
            listOf(
                "header:SERIES", "6",
                // Newest first: the user's videos and the download together.
                "header:VIDEOS", "8", "catalog:b", "1",
                "header:PICTURES", "7",
                "header:ANIMATIONS", "2",
                "header:OFFERS", "catalog:a",
            ),
            entries.map { it.key.toString() },
        )
        // A kind there is none of has no title, nor a card for none of the user's own.
        assertEquals(
            listOf("header:ANIMATIONS", "2"),
            listEntries(listOf(blackHole), catalog = null, byType).map { it.key.toString() },
        )
    }

    @Test
    fun `by type a folded section keeps the active wallpaper, and the offers' folded title stays to unfold it`() {
        val active = WallpaperItem(8, "v", isActive = true)
        val folded = ListView(grouping = MainListGrouping.TYPE, collapsed = setOf(ListSection.VIDEOS, ListSection.OFFERS))

        assertEquals(
            listOf(header(ListSection.VIDEOS, isCollapsed = true), card(active), header(ListSection.OFFERS, isCollapsed = true)),
            listEntries(listOf(mine, active), catalog = null, folded),
        )
        // Folded, the offers don't ask for the catalog; the collection's own fold says nothing here.
        assertEquals(false, folded.wantsCatalog)
        assertEquals(true, ListView(grouping = MainListGrouping.TYPE, collapsed = setOf(ListSection.COLLECTION)).wantsCatalog)
    }

    private fun header(section: ListSection, isCollapsed: Boolean = false) = ListEntry.Header(section, isCollapsed)

    private fun card(item: WallpaperItem) = ListEntry.Card(item)

    private fun entry(id: String) = CatalogEntry(
        wallpaper = CatalogWallpaper(
            id = id,
            videoUrl = "https://example.test/$id.mp4",
            videoBytes = 1000,
            videoSha256 = "0".repeat(64),
            previewUrl = "https://example.test/$id.webp",
            width = 1080,
            height = 1920,
            frameRate = 30f,
            codecs = "avc1.640029",
        ),
        previewPath = "preview-$id",
        download = null,
    )
}
