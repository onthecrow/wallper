package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.model.ListEntry
import com.onthecrow.wallper.wallpapers.model.ListSection
import com.onthecrow.wallper.wallpapers.model.ListView
import com.onthecrow.wallper.wallpapers.model.SelectionEdit
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertSame

class WallpapersReducerTest {

    private val reducer = WallpapersReducer()

    @Test
    fun `wallpapers change replaces the list`() = runTest {
        val items = listOf(WallpaperItem(1, "a", true))

        val state = reducer.reduce(WallpapersState(), WallpapersEvent.OnWallpapersChanged(items.asEntries()))

        assertEquals(items, state.items)
    }

    @Test
    fun `whether Wallper is the wallpaper is unknown until checked`() = runTest {
        assertEquals(null, WallpapersState().isWallpaperSet)

        val state = reducer.reduce(WallpapersState(), WallpapersEvent.OnWallpaperChecked(isSet = true))

        assertEquals(true, state.isWallpaperSet)
    }

    @Test
    fun `load failure keeps the list and shows the error`() = runTest {
        val initial = WallpapersState(entries = listOf(WallpaperItem(1, "a", false)).asEntries())

        val state = reducer.reduce(initial, WallpapersEvent.OnWallpapersLoadFailed("boom"))

        assertEquals(initial.items, state.items)
        assertEquals("boom", state.error)
    }

    @Test
    fun `a rendered preview becomes the built-in's picture and survives list updates`() = runTest {
        val blackHole = WallpaperItem(1, null, false, BuiltInWallpaper.BLACK_HOLE)
        val media = WallpaperItem(2, "a", true)
        val listed = reducer.reduce(WallpapersState(), WallpapersEvent.OnWallpapersChanged(listOf(blackHole, media).asEntries()))

        val loaded = reducer.reduce(
            listed,
            WallpapersEvent.OnBuiltInPreviewLoaded(BuiltInWallpaper.BLACK_HOLE, "previews/black_hole.png"),
        )
        assertEquals(listOf(blackHole.copy(picturePath = "previews/black_hole.png"), media), loaded.items)

        // A new list from the database has no preview path of its own.
        val activated = listOf(blackHole.copy(isActive = true), media.copy(isActive = false))
        val updated = reducer.reduce(loaded, WallpapersEvent.OnWallpapersChanged(activated.asEntries()))
        assertEquals("previews/black_hole.png", updated.items.first().picturePath)
        assertEquals(listOf(true, false), updated.items.map { it.isActive })
    }

    @Test
    fun `a delete waits for its confirmation, and only a confirmed one lets the selection go`() = runTest {
        val selected = WallpapersState(selection = setOf(3, 4))
        val asked = reducer.reduce(selected, WallpapersEvent.OnSelectionDeleteClick(listOf(3, 4)))
        assertEquals(listOf(3, 4), asked.deleteCandidates)

        val confirmed = reducer.reduce(asked, WallpapersEvent.OnDeleteConfirm(listOf(3, 4)))
        assertEquals(emptyList(), confirmed.deleteCandidates)
        assertEquals(emptySet(), confirmed.selection)

        val dismissed = reducer.reduce(asked, WallpapersEvent.OnDeleteDismiss)
        assertEquals(emptyList(), dismissed.deleteCandidates)
        assertEquals(setOf(3, 4), dismissed.selection)
    }

    @Test
    fun `a card held is selected, and from then a tap puts one in or out`() = runTest {
        val held = reducer.reduce(five, WallpapersEvent.OnSelectionStart(2))
        assertEquals(setOf(2), held.selection)
        assertTrue(held.isSelecting)

        val lifted = reducer.reduce(held, WallpapersEvent.OnSelectionDragEnd)
        val two = reducer.reduce(lifted, WallpapersEvent.OnSelectionToggle(4))
        assertEquals(setOf(2, 4), two.selection)

        val one = reducer.reduce(two, WallpapersEvent.OnSelectionToggle(2))
        assertEquals(setOf(4), one.selection)
        // The last one out ends it.
        assertFalse(reducer.reduce(one, WallpapersEvent.OnSelectionToggle(4)).isSelecting)
    }

    @Test
    fun `a finger dragged on takes everything from the card it held to the one it is over, and gives back what it leaves`() = runTest {
        val held = reducer.reduce(five, WallpapersEvent.OnSelectionStart(2))

        val down = reducer.reduce(held, WallpapersEvent.OnSelectionDrag(5))
        assertEquals(setOf(2, 3, 4, 5), down.selection)

        val back = reducer.reduce(down, WallpapersEvent.OnSelectionDrag(3))
        assertEquals(setOf(2, 3), back.selection)

        val up = reducer.reduce(back, WallpapersEvent.OnSelectionDrag(1))
        assertEquals(setOf(1, 2), up.selection)
    }

    @Test
    fun `a second drag adds to what was selected, and a drag that isn't on does nothing`() = runTest {
        val first = reducer.reduce(reducer.reduce(five, WallpapersEvent.OnSelectionStart(1)), WallpapersEvent.OnSelectionDragEnd)

        val second = reducer.reduce(reducer.reduce(first, WallpapersEvent.OnSelectionStart(4)), WallpapersEvent.OnSelectionDrag(5))
        assertEquals(setOf(1, 4, 5), second.selection)
        // Back over its start: what the first drag selected stays.
        assertEquals(setOf(1, 4), reducer.reduce(second, WallpapersEvent.OnSelectionDrag(4)).selection)

        assertSame(first, reducer.reduce(first, WallpapersEvent.OnSelectionDrag(3)))
    }

    @Test
    fun `a catalog video not here can't be selected, and all is all that can`() = runTest {
        val offer = WallpaperItem(WallpaperItem.NOT_DOWNLOADED, null, false, catalogId = "a")
        val state = WallpapersState(entries = (five.items + offer).asEntries())

        assertSame(state, reducer.reduce(state, WallpapersEvent.OnSelectionStart(WallpaperItem.NOT_DOWNLOADED)))
        assertSame(state, reducer.reduce(state, WallpapersEvent.OnSelectionToggle(WallpaperItem.NOT_DOWNLOADED)))

        val all = reducer.reduce(state, WallpapersEvent.OnSelectAllClick)
        assertEquals(setOf(1, 2, 3, 4, 5), all.selection)
        assertTrue(all.isAllSelected)
        assertEquals(emptySet(), reducer.reduce(all, WallpapersEvent.OnSelectionClear).selection)
    }

    @Test
    fun `what leaves the list is no longer selected`() = runTest {
        val state = five.copy(selection = setOf(1, 2), deleteCandidates = listOf(1, 2))

        val updated = reducer.reduce(state, WallpapersEvent.OnWallpapersChanged(five.items.drop(1).asEntries()))

        assertEquals(setOf(2), updated.selection)
        assertEquals(listOf(2), updated.deleteCandidates)
    }

    @Test
    fun `one selected opens what is its own, several the editor with those it can open`() = runTest {
        val media = WallpaperItem(1, "", false)
        val picture = WallpaperItem(2, "", false)
        val optimised = WallpaperItem(3, "", false, isOptimised = true)
        val series = WallpaperItem(4, "", false, isGroup = true)
        val builtIn = WallpaperItem(5, "", false, builtIn = BuiltInWallpaper.BLACK_HOLE)
        val state = WallpapersState(entries = listOf(media, picture, optimised, series, builtIn).asEntries())

        assertEquals(SelectionEdit.Editor(listOf(1)), state.copy(selection = setOf(1)).selectionEdit)
        assertEquals(null, state.copy(selection = setOf(3)).selectionEdit)
        assertEquals(SelectionEdit.Group(4), state.copy(selection = setOf(4)).selectionEdit)
        assertEquals(SelectionEdit.BuiltInSettings(BuiltInWallpaper.BLACK_HOLE), state.copy(selection = setOf(5)).selectionEdit)
        // In the list's order, whatever order they were selected in.
        assertEquals(
            SelectionEdit.Editor(listOf(1, 2, 4, 5), seriesIds = setOf(4), builtIns = mapOf(5 to BuiltInWallpaper.BLACK_HOLE.key)),
            state.copy(selection = setOf(5, 4, 3, 2, 1)).selectionEdit,
        )
        // An optimised video has nothing to edit: what is left alone opens what is its own.
        assertEquals(SelectionEdit.Group(4), state.copy(selection = setOf(3, 4)).selectionEdit)
        assertEquals(SelectionEdit.Editor(listOf(1, 2)), state.copy(selection = setOf(1, 2)).selectionEdit)
        // The built-ins stay.
        assertEquals(listOf(1, 2, 3, 4), state.copy(selection = setOf(1, 2, 3, 4, 5)).deletable)

        // An edit keeps it: back from the editor the list is as it was left.
        assertEquals(setOf(1), reducer.reduce(state.copy(selection = setOf(1)), WallpapersEvent.OnSelectionEditClick(SelectionEdit.Editor(listOf(1)))).selection)
    }

    @Test
    fun `the plus asks what to add, and any answer closes the question`() = runTest {
        val asked = reducer.reduce(WallpapersState(), WallpapersEvent.OnAddClick)
        assertEquals(true, asked.isAddDialogShown)
        // The card that stands for none of the user's own asks the same.
        assertEquals(true, reducer.reduce(WallpapersState(), WallpapersEvent.OnNoneOfMineClick).isAddDialogShown)

        listOf(WallpapersEvent.OnAddDismiss, WallpapersEvent.OnAddMediaClick, WallpapersEvent.OnAddSeriesClick).forEach {
            assertEquals(false, reducer.reduce(asked, it).isAddDialogShown)
        }
    }

    @Test
    fun `a series' picture waits for its cover's previews, and its made picture survives list updates`() = runTest {
        val group = WallpaperItem(
            5, null, false, isGroup = true,
            cover = listOf(WallpaperItem(1, null, false, BuiltInWallpaper.BLACK_HOLE), WallpaperItem(2, "a", false)),
        )
        val listed = reducer.reduce(WallpapersState(), WallpapersEvent.OnWallpapersChanged(listOf(group).asEntries()))
        assertEquals(emptyMap(), listed.seriesCovers())

        val loaded = reducer.reduce(listed, WallpapersEvent.OnBuiltInPreviewLoaded(BuiltInWallpaper.BLACK_HOLE, "previews/bh.png"))
        assertEquals(mapOf(5 to listOf<String?>("previews/bh.png", "a")), loaded.seriesCovers())

        val made = reducer.reduce(loaded, WallpapersEvent.OnSeriesPictureMade(5, "series/5.webp"))
        assertEquals("series/5.webp", made.items.single().picturePath)

        val updated = reducer.reduce(made, WallpapersEvent.OnWallpapersChanged(listOf(group.copy(isActive = true)).asEntries()))
        assertEquals("series/5.webp", updated.items.single().picturePath)
        assertEquals(made.seriesCovers(), updated.seriesCovers())
    }

    @Test
    fun `a built-in that can't be rendered leaves its part of a series empty`() = runTest {
        val group = WallpaperItem(5, null, false, isGroup = true, cover = listOf(WallpaperItem(1, null, false, BuiltInWallpaper.BLACK_HOLE)))
        val listed = reducer.reduce(WallpapersState(), WallpapersEvent.OnWallpapersChanged(listOf(group).asEntries()))

        val loaded = reducer.reduce(listed, WallpapersEvent.OnBuiltInPreviewLoaded(BuiltInWallpaper.BLACK_HOLE, null))

        assertEquals(mapOf(5 to listOf<String?>(null)), loaded.seriesCovers())
    }

    @Test
    fun `user actions do not touch the state`() = runTest {
        val initial = WallpapersState()

        assertSame(initial, reducer.reduce(initial, WallpapersEvent.OnWallpaperClick(1)))
        assertSame(initial, reducer.reduce(initial, WallpapersEvent.OnMediaPicked(listOf("content://x"))))
        // The view goes to the settings, and comes back with the next list.
        assertSame(initial, reducer.reduce(initial, WallpapersEvent.OnSectionClick(ListSection.COLLECTION)))
        assertSame(initial, reducer.reduce(initial, WallpapersEvent.OnSortPick(MainListSort.OLDEST)))
        assertSame(initial, reducer.reduce(initial, WallpapersEvent.OnFilterPick(CollectionFilter.ON_PHONE)))
    }

    @Test
    fun `the list comes with the view it was made for`() = runTest {
        val view = ListView(sort = MainListSort.OLDEST, collapsed = setOf(ListSection.MINE))
        val entries = listOf(ListEntry.Header(ListSection.MINE, isCollapsed = true))

        val state = reducer.reduce(WallpapersState(), WallpapersEvent.OnWallpapersChanged(entries, view))

        assertEquals(entries, state.entries)
        assertEquals(view, state.view)
    }

    private fun List<WallpaperItem>.asEntries(): List<ListEntry> = map { ListEntry.Card(it) }

    /** Five of the user's wallpapers, in the list's order. */
    private val five = WallpapersState(entries = (1..5).map { WallpaperItem(it, "", false) }.asEntries())
}
