package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.mapper.toSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SeriesTintSpecTest {

    private val own = Tint(0x8000FF00.toInt())
    private val series = Tint(0x4D000000)

    private val original = Wallpaper.Media(
        id = 1,
        type = MediaType.IMAGE,
        originalPath = "originals/a",
        thumbnailPath = "",
        crop = CropRect(0, 0, 10, 20),
        clip = ClipRange(0, 0),
        mediaInfo = MediaInfo(10, 20, 0, 0),
        isActive = false,
        tint = own,
    )
    private val optimised = Wallpaper.ProcessedVideo(id = 2, path = "originals/b.mp4", thumbnailPath = "thumbnails/b", isActive = false, tint = own)
    private val oldExport = optimised.copy(id = 3, isTintInFrames = true)
    private val blackHole = Wallpaper.BuiltIn(id = 4, wallpaper = BuiltInWallpaper.BLACK_HOLE, isActive = false)
    private val members = listOf(original, optimised, oldExport, blackHole)

    private fun slides(tint: Tint?) =
        assertIs<WallpaperSpec.Series>(Wallpaper.Group(9, members, SlideDuration(60_000), isActive = true, tint = tint).toSpec()).slides

    @Test
    fun `without a tint of its own a series shows each member through the member's`() {
        val slides = slides(tint = null)

        assertEquals(own, assertIs<WallpaperSpec.Media>(slides[0]).tint)
        assertEquals(own, assertIs<WallpaperSpec.ProcessedVideo>(slides[1]).tint)
        assertTrue(assertIs<WallpaperSpec.ProcessedVideo>(slides[2]).isTintInFrames)
    }

    @Test
    fun `a series' tint takes the place of each member's, and built-ins stay as they are`() {
        val slides = slides(tint = series)

        assertEquals(series, assertIs<WallpaperSpec.Media>(slides[0]).tint)
        assertEquals(series, assertIs<WallpaperSpec.ProcessedVideo>(slides[1]).tint)
        assertEquals(WallpaperSpec.BuiltIn(BuiltInWallpaper.BLACK_HOLE), slides[3])
        // The members themselves keep their own.
        assertEquals(own, assertIs<WallpaperSpec.Media>(original.toSpec()).tint)
    }

    @Test
    fun `an old export can't give up the tint in its frames, so the series' comes over it`() {
        val slide = assertIs<WallpaperSpec.ProcessedVideo>(slides(tint = series)[2])

        assertEquals(series, slide.tint)
        // Drawn, not taken for the one in the frames.
        assertFalse(slide.isTintInFrames)
    }
}
