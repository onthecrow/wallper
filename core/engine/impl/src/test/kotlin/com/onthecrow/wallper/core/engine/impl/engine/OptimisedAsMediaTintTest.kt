package com.onthecrow.wallper.core.engine.impl.engine

import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.model.Tint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OptimisedAsMediaTintTest {

    private val tint = Tint(0x4D000000)

    @Test
    fun `an optimised video is seen through its tint, like an original`() {
        val video = WallpaperSpec.ProcessedVideo("video.mp4", thumbnailPath = "", tint = tint)

        assertEquals(tint, video.asMedia().tint)
    }

    @Test
    fun `an old export with the tint in its frames isn't tinted again`() {
        val video = WallpaperSpec.ProcessedVideo("video.mp4", thumbnailPath = "", tint = tint, isTintInFrames = true)

        assertNull(video.asMedia().tint)
    }
}
