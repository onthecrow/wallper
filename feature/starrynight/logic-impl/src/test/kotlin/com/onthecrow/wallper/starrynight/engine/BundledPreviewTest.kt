package com.onthecrow.wallper.starrynight.engine

import java.io.File
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The list's picture comes with the app ([StarryNightPreviews.BUNDLED_PREVIEW]). This says when what it was drawn
 * from has changed: the painting's data, the shaders, the renderer, the part of the painting it shows. Then the
 * picture is to be made again (CLAUDE.md, «The Starry Night») and [LOOK_CRC] set to the new value; if the change
 * left the look as it was, only [LOOK_CRC].
 */
class BundledPreviewTest {

    @Test
    fun `the bundled picture is of the painting as it looks now`() {
        assertTrue(File("src/main/assets/${StarryNightPreviews.BUNDLED_PREVIEW}").isFile, "No bundled picture")
        val crc = CRC32()
        val sources = File("src/main/assets/starry-night").listFiles().orEmpty().sortedBy { it.name } +
            LOOK_SOURCES.map { File("../$it.kt") }
        sources.forEach { file ->
            crc.update(file.name.toByteArray())
            crc.update(file.readBytes())
        }
        assertEquals(
            LOOK_CRC,
            crc.value,
            "The painting's look may have changed: make the list's picture again (CLAUDE.md), then set LOOK_CRC " +
                "to ${crc.value}",
        )
    }

    private companion object {
        const val SOURCES = "src/main/kotlin/com/onthecrow/wallper/starrynight"
        val LOOK_SOURCES = listOf(
            "logic-impl/$SOURCES/renderer/StarryNightRenderer",
            "logic-impl/$SOURCES/renderer/PaintingOnGpu",
            "logic-impl/$SOURCES/scene/PaintedScreen",
            "logic-impl/$SOURCES/scene/StarryNightFrame",
            "logic-api/$SOURCES/scene/PaintingCrop",
            "logic-api/$SOURCES/scene/PaintingFit",
            "logic-api/$SOURCES/scene/PaintingSpeedups",
            "logic-api/$SOURCES/scene/PaintingView",
            "logic-api/$SOURCES/scene/StarryNightSettings",
        )

        /** Of what the bundled picture was drawn from. */
        const val LOOK_CRC = 2830430644L
    }
}
