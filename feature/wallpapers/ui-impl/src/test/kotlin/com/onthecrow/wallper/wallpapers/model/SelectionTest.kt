package com.onthecrow.wallper.wallpapers.model

import com.onthecrow.wallper.core.model.BuiltInWallpaper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SelectionTest {

    private val order = listOf(7, 3, 9, 1, 4)

    @Test
    fun `a range is everything between its ends in the list's order, whichever comes first`() {
        assertEquals(setOf(3, 9, 1), selectionRange(order, from = 3, to = 1))
        assertEquals(setOf(3, 9, 1), selectionRange(order, from = 1, to = 3))
        assertEquals(setOf(9), selectionRange(order, from = 9, to = 9))
        assertEquals(order.toSet(), selectionRange(order, from = 7, to = 4))
    }

    @Test
    fun `an end that isn't in the list leaves the start alone, and a start that isn't leaves nothing`() {
        assertEquals(setOf(9), selectionRange(order, from = 9, to = 100))
        assertEquals(emptySet(), selectionRange(order, from = 100, to = 9))
    }

    @Test
    fun `one wallpaper alone opens what is its own`() {
        assertEquals(SelectionEdit.BuiltInSettings(BuiltInWallpaper.BLACK_HOLE), selectionEdit(listOf(blackHole)))
        assertEquals(SelectionEdit.BuiltInSettings(BuiltInWallpaper.STARRY_NIGHT), selectionEdit(listOf(painting)))
        assertEquals(SelectionEdit.Group(4), selectionEdit(listOf(series)))
        assertEquals(SelectionEdit.Editor(listOf(3)), selectionEdit(listOf(video)))
    }

    @Test
    fun `what can't be edited is left out`() {
        assertNull(selectionEdit(emptyList()))
        // An optimised video keeps no original.
        assertNull(selectionEdit(listOf(optimised)))
        assertEquals(SelectionEdit.Editor(listOf(3)), selectionEdit(listOf(video, optimised)))
        assertEquals(
            SelectionEdit.Editor(
                listOf(3, 4, 1, 2),
                seriesIds = setOf(4),
                builtIns = mapOf(1 to "black_hole", 2 to "starry_night"),
            ),
            selectionEdit(listOf(video, series, blackHole, optimised, painting)),
        )
    }

    private val blackHole = WallpaperItem(1, null, isActive = false, builtIn = BuiltInWallpaper.BLACK_HOLE)
    private val painting = WallpaperItem(2, null, isActive = false, builtIn = BuiltInWallpaper.STARRY_NIGHT)
    private val video = WallpaperItem(3, null, isActive = false)
    private val series = WallpaperItem(4, null, isActive = false, isGroup = true)
    private val optimised = WallpaperItem(5, null, isActive = false, isOptimised = true)
}
