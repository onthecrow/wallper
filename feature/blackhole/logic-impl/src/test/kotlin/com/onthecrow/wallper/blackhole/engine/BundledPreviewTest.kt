package com.onthecrow.wallper.blackhole.engine

import java.io.File
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The list's picture of the black hole comes with the app for the default settings
 * ([BlackHolePreviews.BUNDLED_PREVIEW]). This says when what it was rendered from has changed: the shaders, the
 * code that draws them and fills their tables and textures, the default settings. Then the picture is to be made
 * again (CLAUDE.md, «Built-in wallpapers and the black hole») and [LOOK_CRC] set to the new value; if the change
 * left the look as it was, only [LOOK_CRC].
 */
class BundledPreviewTest {

    @Test
    fun `the bundled picture is of the black hole as it looks now`() {
        assertTrue(File("src/main/assets/${BlackHolePreviews.BUNDLED_PREVIEW}").isFile, "No bundled picture")
        val crc = CRC32()
        val sources = File("src/main/assets/blackhole").listFiles().orEmpty().sortedBy { it.name } +
            LOOK_SOURCES.map(::File)
        sources.forEach { file ->
            crc.update(file.name.toByteArray())
            crc.update(file.readBytes())
        }
        crc.update(BlackHolePreviews.DEFAULT_PARAMS.toString().toByteArray())
        assertEquals(
            LOOK_CRC,
            crc.value,
            "The black hole's look may have changed: make the list's picture again (CLAUDE.md), then set LOOK_CRC " +
                "to ${crc.value}",
        )
    }

    private companion object {
        /** What the shaders draw, besides the shaders: the passes, the baked textures, the scene, the tables. */
        val LOOK_SOURCES = listOf(
            "src/main/kotlin/com/onthecrow/wallper/blackhole/renderer/BlackHoleRenderer.kt",
            "src/main/kotlin/com/onthecrow/wallper/blackhole/renderer/Bakes.kt",
            "../logic-api/src/main/kotlin/com/onthecrow/wallper/blackhole/physics/BlackHoleScene.kt",
            "../logic-api/src/main/kotlin/com/onthecrow/wallper/blackhole/physics/Geometry.kt",
            "../logic-api/src/main/kotlin/com/onthecrow/wallper/blackhole/physics/LensMath.kt",
            "../logic-api/src/main/kotlin/com/onthecrow/wallper/blackhole/physics/StarMath.kt",
        )

        /** Of the sources the bundled picture was rendered from. */
        const val LOOK_CRC = 2551887770L
    }
}
