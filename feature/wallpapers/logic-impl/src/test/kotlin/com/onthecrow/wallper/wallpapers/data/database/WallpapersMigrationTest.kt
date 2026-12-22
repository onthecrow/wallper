package com.onthecrow.wallper.wallpapers.data.database

import kotlin.test.assertTrue
import kotlin.test.assertFalse
import com.onthecrow.wallper.core.model.Tint
import android.content.ContextWrapper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.TransitionEffect
import com.onthecrow.wallper.wallpapers.domain.model.NewWallpaper
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.wallpapers.mapper.groupEntity
import com.onthecrow.wallper.wallpapers.mapper.toDomain
import com.onthecrow.wallper.wallpapers.mapper.toEntity
import com.onthecrow.wallper.wallpapers.mapper.toGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Migrations on the JVM: the old database is created from the exported schema, then opened by the app's
 * own [WallpapersDatabase.builder] on a bundled SQLite. On open Room runs the migrations, validates the
 * result against the current entities and calls the seeding callback, as on a device.
 *
 * `MigrationTestHelper` isn't used: on Android it needs an `Instrumentation` to read the schemas.
 */
class WallpapersMigrationTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context by lazy { DatabaseDirContext(folder.root) }

    @Test
    fun `migration 1 to 2 keeps the wallpapers and adds the built-ins`() = runTest {
        createDatabase(version = 1) { connection ->
            connection.execSQL(
                """
                INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active)
                VALUES (1, 'VIDEO', 'originals/a', 'originals/a_cropped.mp4', 'thumbnails/a',
                    10, 20, 110, 220, 500, 1500, 1920, 1080, 90, 3000, 1)
                """.trimIndent()
            )
        }

        val rows = withDatabase { it.wallpaperDao().observeAll().first() }

        val media = rows.single { it.builtIn == null }
        assertEquals(
            WallpaperEntity(
                id = 1,
                type = MediaType.VIDEO,
                originalPath = "originals/a",
                processedPath = "originals/a_cropped.mp4",
                thumbnailPath = "thumbnails/a",
                cropLeft = 10,
                cropTop = 20,
                cropRight = 110,
                cropBottom = 220,
                clipStartMs = 500,
                clipEndMs = 1500,
                mediaWidth = 1920,
                mediaHeight = 1080,
                mediaRotation = 90,
                mediaDurationMs = 3000,
                isActive = true,
            ),
            media,
        )
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 2 to 3 leaves one row per built-in`() = runTest {
        createDatabase(version = 2) { connection ->
            listOf(1, 2).forEach { id ->
                connection.execSQL(
                    """
                    INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                        crop_left, crop_top, crop_right, crop_bottom, clip_start_ms, clip_end_ms,
                        media_width, media_height, media_rotation, media_duration_ms, is_active, built_in)
                    VALUES ($id, 'IMAGE', '', NULL, '', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, ${if (id == 2) 1 else 0},
                        '${BuiltInWallpaper.BLACK_HOLE.key}')
                    """.trimIndent()
                )
            }
        }

        val rows = withDatabase { it.wallpaperDao().observeAll().first() }

        assertBuiltInsSeeded(rows)
        assertEquals(1, rows.single { it.builtIn == BuiltInWallpaper.BLACK_HOLE.key }.id)
    }

    @Test
    fun `migration 3 to 4 keeps the wallpapers and lets a processed video go without its original`() = runTest {
        createDatabase(version = 3) { connection ->
            connection.execSQL(
                """
                INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active, built_in)
                VALUES (1, 'VIDEO', 'originals/a', NULL, 'thumbnails/a',
                    10, 20, 110, 220, 500, 1500, 1920, 1080, 90, 3000, 1, NULL)
                """.trimIndent()
            )
        }
        val media = WallpaperEntity(
            id = 1,
            type = MediaType.VIDEO,
            originalPath = "originals/a",
            processedPath = null,
            thumbnailPath = "thumbnails/a",
            cropLeft = 10,
            cropTop = 20,
            cropRight = 110,
            cropBottom = 220,
            clipStartMs = 500,
            clipEndMs = 1500,
            mediaWidth = 1920,
            mediaHeight = 1080,
            mediaRotation = 90,
            mediaDurationMs = 3000,
            isActive = true,
        )

        val rows = withDatabase { database ->
            val dao = database.wallpaperDao()
            dao.insert(media.copy(id = 0, originalPath = null, processedPath = "originals/b.mp4", isActive = false))
            dao.observeAll().first()
        }

        assertEquals(media, rows.single { it.id == 1 })
        assertEquals(null, rows.single { it.processedPath == "originals/b.mp4" }.originalPath)
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 4 to 5 keeps the wallpapers unturned and stores a rotation`() = runTest {
        createDatabase(version = 4) { connection ->
            connection.execSQL(
                """
                INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active, built_in)
                VALUES (1, 'VIDEO', 'originals/a', NULL, 'thumbnails/a',
                    10, 20, 110, 220, 500, 1500, 1920, 1080, 90, 3000, 1, NULL)
                """.trimIndent()
            )
        }
        val media = WallpaperEntity(
            id = 1,
            type = MediaType.VIDEO,
            originalPath = "originals/a",
            processedPath = null,
            thumbnailPath = "thumbnails/a",
            cropLeft = 10,
            cropTop = 20,
            cropRight = 110,
            cropBottom = 220,
            clipStartMs = 500,
            clipEndMs = 1500,
            mediaWidth = 1920,
            mediaHeight = 1080,
            mediaRotation = 90,
            mediaDurationMs = 3000,
            isActive = true,
        )

        val rows = withDatabase { database ->
            val dao = database.wallpaperDao()
            dao.insert(media.copy(id = 0, originalPath = "originals/b", cropRotation = -12.5f, isActive = false))
            dao.observeAll().first()
        }

        assertEquals(media, rows.single { it.id == 1 })
        assertEquals(-12.5f, rows.single { it.originalPath == "originals/b" }.cropRotation)
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 5 to 6 keeps the wallpapers out of groups, and a group's items go with its rows`() = runTest {
        createDatabase(version = 5) { connection ->
            listOf(1, 2).forEach { id ->
                connection.execSQL(
                    """
                    INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                        crop_left, crop_top, crop_right, crop_bottom, crop_rotation, clip_start_ms, clip_end_ms,
                        media_width, media_height, media_rotation, media_duration_ms, is_active, built_in)
                    VALUES ($id, 'VIDEO', 'originals/$id', NULL, 'thumbnails/$id',
                        10, 20, 110, 220, 0, 500, 1500, 1920, 1080, 90, 3000, 0, NULL)
                    """.trimIndent()
                )
            }
        }

        val (before, after) = withDatabase { database ->
            val dao = database.wallpaperDao()
            val rows = dao.observeAll().first()
            val group = groupEntity(slideDuration = SlideDuration(30_000))
            val groupId = dao.insertGroup(group, listOf(2, 1)).toInt()
            val members = dao.getGroupMembers(groupId).map { it.id }
            // The foreign keys are on: deleting a member deletes its item.
            dao.delete(dao.get(2)!!)
            Pair(rows to members, dao.observeGroupItems().first())
        }

        val (rows, members) = before
        assertEquals(listOf(null, null), rows.filter { it.builtIn == null }.map { it.slideDurationMs })
        assertEquals(listOf(2, 1), members)
        assertEquals(listOf(1), after.map { it.wallpaperId })
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 6 to 7 keeps the wallpapers without a tint, and a new one keeps its own`() = runTest {
        createDatabase(version = 6) { connection ->
            connection.execSQL(
                """
                INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, crop_rotation, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active, built_in,
                    slide_duration_ms)
                VALUES (1, 'VIDEO', 'originals/a', NULL, 'thumbnails/a',
                    10, 20, 110, 220, -12.5, 500, 1500, 1920, 1080, 90, 3000, 1, NULL, NULL)
                """.trimIndent()
            )
        }
        val media = WallpaperEntity(
            id = 1,
            type = MediaType.VIDEO,
            originalPath = "originals/a",
            processedPath = null,
            thumbnailPath = "thumbnails/a",
            cropLeft = 10,
            cropTop = 20,
            cropRight = 110,
            cropBottom = 220,
            cropRotation = -12.5f,
            clipStartMs = 500,
            clipEndMs = 1500,
            mediaWidth = 1920,
            mediaHeight = 1080,
            mediaRotation = 90,
            mediaDurationMs = 3000,
            isActive = true,
        )
        // Alpha in the top byte makes the colour a negative Int: the column keeps all 32 bits.
        val tint = 0xCC3366FF.toInt()

        val rows = withDatabase { database ->
            val dao = database.wallpaperDao()
            dao.insert(media.copy(id = 0, originalPath = "originals/b", isActive = false, tint = tint))
            dao.observeAll().first()
        }

        assertEquals(media, rows.single { it.id == 1 })
        assertEquals(null, rows.single { it.id == 1 }.tint)
        assertEquals(tint, rows.single { it.originalPath == "originals/b" }.tint)
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 7 to 8 keeps the groups without a transition, and a new one keeps its own`() = runTest {
        createDatabase(version = 7) { connection ->
            connection.execSQL(
                """
                INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, crop_rotation, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active, built_in,
                    slide_duration_ms, tint)
                VALUES (1, 'VIDEO', NULL, NULL, '', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, NULL, 30000, NULL)
                """.trimIndent()
            )
        }
        val transition = SlideTransition(TransitionEffect.IRIS, durationMs = 1_700)

        val rows = withDatabase { database ->
            val dao = database.wallpaperDao()
            dao.insertGroup(groupEntity(slideDuration = SlideDuration(60_000), transition = transition), emptyList())
            dao.observeAll().first()
        }

        val old = rows.single { it.id == 1 }
        assertEquals(30_000L, old.slideDurationMs)
        assertEquals(SlideTransition.NONE, old.toGroup(emptyList()).transition)
        assertEquals(null, old.transition)
        assertEquals(null, old.transitionMs)
        val new = rows.single { it.slideDurationMs == 60_000L }
        assertEquals("iris", new.transition)
        assertEquals(transition, new.toGroup(emptyList()).transition)
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 8 to 9 derives the turned crops so far, and a new one keeps its own`() = runTest {
        createDatabase(version = 8) { connection ->
            connection.execSQL(
                """
                INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, crop_rotation, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active, built_in,
                    slide_duration_ms, tint, transition, transition_ms)
                VALUES (1, 'VIDEO', 'originals/a', NULL, 'thumbnails/a',
                    10, 20, 110, 220, -12.5, 500, 1500, 1920, 1080, 90, 3000, 1, NULL, NULL, NULL, NULL, NULL),
                    (2, 'VIDEO', NULL, 'processed/b', 'thumbnails/b',
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, NULL, NULL, NULL, NULL, NULL)
                """.trimIndent()
            )
        }
        val turned = CropRect(left = 0, top = 300, right = 1920, bottom = 780, rotation = 5f)

        val rows = withDatabase { database ->
            val dao = database.wallpaperDao()
            dao.insert(
                NewWallpaper.Media(
                    type = MediaType.VIDEO,
                    originalPath = "originals/c",
                    thumbnailPath = "thumbnails/c",
                    crop = CropRect(10, 20, 110, 220),
                    clip = ClipRange(0, 1000),
                    mediaInfo = MediaInfo(1920, 1080, 0, 1000),
                    turnedCrop = turned,
                ).toEntity()
            )
            dao.observeAll().first()
        }

        val media = assertIs<Wallpaper.Media>(rows.single { it.id == 1 }.toDomain())
        assertEquals(CropRect(10, 20, 110, 220, -12.5f), media.crop)
        assertNull(media.turnedCrop)
        val processed = assertIs<Wallpaper.ProcessedVideo>(rows.single { it.id == 2 }.toDomain())
        assertEquals(0, processed.frameWidth)
        assertNull(processed.crop)
        assertNull(processed.turnedCrop)
        val new = assertIs<Wallpaper.Media>(rows.single { it.originalPath == "originals/c" }.toDomain())
        assertEquals(turned, new.turnedCrop)
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 9 to 10 keeps the wallpapers the user's own, and a download keeps its catalog video`() = runTest {
        createDatabase(version = 9) { connection ->
            connection.execSQL(
                """
                INSERT INTO wallpapers (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, crop_rotation, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active, built_in,
                    slide_duration_ms, tint, transition, transition_ms, turned_crop_left, turned_crop_top,
                    turned_crop_right, turned_crop_bottom, turned_crop_rotation)
                VALUES (1, 'VIDEO', 'originals/a', NULL, 'thumbnails/a',
                    10, 20, 110, 220, 0, 500, 1500, 1920, 1080, 0, 3000, 1, NULL, NULL, NULL, NULL, NULL,
                    NULL, NULL, NULL, NULL, NULL)
                """.trimIndent()
            )
        }

        val rows = withDatabase { database ->
            val dao = database.wallpaperDao()
            dao.insert(
                NewWallpaper.Media(
                    type = MediaType.VIDEO,
                    originalPath = "originals/c",
                    thumbnailPath = "thumbnails/c",
                    crop = CropRect(0, 0, 1080, 1920),
                    clip = ClipRange(0, 0),
                    mediaInfo = MediaInfo(2160, 3840, 0, 12000),
                    catalogId = "1757428490",
                ).toEntity()
            )
            dao.observeAll().first()
        }

        assertNull(assertIs<Wallpaper.Media>(rows.single { it.id == 1 }.toDomain()).catalogId)
        val download = assertIs<Wallpaper.Media>(rows.single { it.originalPath == "originals/c" }.toDomain())
        assertEquals("1757428490", download.catalogId)
        // The user's first, the built-ins after them, the downloads last.
        assertEquals(listOf(null) + BuiltInWallpaper.entries.map { it.key } + null, rows.map { it.builtIn })
        assertEquals("1757428490", rows.last().remoteId)
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `migration 10 to 11 keeps the tints of processed videos in their frames, and the groups in their order`() = runTest {
        createDatabase(version = 10) { connection ->
            val columns = """
                (id, type, original_path, processed_path, thumbnail_path,
                    crop_left, crop_top, crop_right, crop_bottom, crop_rotation, clip_start_ms, clip_end_ms,
                    media_width, media_height, media_rotation, media_duration_ms, is_active, built_in,
                    slide_duration_ms, tint, transition, transition_ms, turned_crop_left, turned_crop_top,
                    turned_crop_right, turned_crop_bottom, turned_crop_rotation, remote_id)
            """.trimIndent()
            // An original with a tint, a processed video with one, a processed video without, a group.
            connection.execSQL(
                """
                INSERT INTO wallpapers $columns VALUES
                (1, 'VIDEO', 'originals/a', NULL, 'thumbnails/a', 10, 20, 110, 220, 0, 500, 1500, 1920, 1080, 0, 3000,
                    1, NULL, NULL, 1291845632, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL),
                (2, 'VIDEO', NULL, 'originals/b.mp4', 'thumbnails/b', 0, 0, 100, 200, 0, 0, 0, 200, 200, 0, 0,
                    0, NULL, NULL, 1291845632, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL),
                (3, 'VIDEO', NULL, 'originals/c.mp4', 'thumbnails/c', 0, 0, 100, 200, 0, 0, 0, 200, 200, 0, 0,
                    0, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL),
                (4, 'VIDEO', NULL, NULL, '', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    0, NULL, 60000, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL)
                """.trimIndent()
            )
            connection.execSQL("INSERT INTO wallpaper_group_items (group_id, wallpaper_id, position) VALUES (4, 1, 0), (4, 2, 1)")
        }

        val rows = withDatabase { database ->
            val dao = database.wallpaperDao()
            // What the editor saves from now on: the tint beside the export, not in it.
            dao.insert(NewWallpaper.ProcessedVideo("originals/d.mp4", "thumbnails/d", tint = Tint(0x4D000000)).toEntity())
            dao.insertGroup(groupEntity(slideDuration = SlideDuration(60_000), shuffle = true), listOf(1, 2))
            dao.observeAll().first()
        }
        fun row(id: Int) = rows.single { it.id == id }

        val original = assertIs<Wallpaper.Media>(row(1).toDomain())
        assertEquals(Tint(0x4D000000), original.tint)
        assertFalse(row(1).tintInFrames)
        val baked = assertIs<Wallpaper.ProcessedVideo>(row(2).toDomain())
        assertEquals(Tint(0x4D000000), baked.tint)
        assertTrue(baked.isTintInFrames)
        assertFalse(assertIs<Wallpaper.ProcessedVideo>(row(3).toDomain()).isTintInFrames)
        val drawn = assertIs<Wallpaper.ProcessedVideo>(rows.single { it.processedPath == "originals/d.mp4" }.toDomain())
        assertEquals(Tint(0x4D000000), drawn.tint)
        assertFalse(drawn.isTintInFrames)

        assertFalse(row(4).toGroup(emptyList()).shuffle)
        assertTrue(rows.last { it.slideDurationMs != null }.toGroup(emptyList()).shuffle)
        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `a fresh install gets the built-ins`() = runTest {
        val rows = withDatabase { it.wallpaperDao().observeAll().first() }

        assertBuiltInsSeeded(rows)
    }

    @Test
    fun `reopening does not duplicate or reset the built-ins`() = runTest {
        val blackHole = withDatabase { database ->
            val dao = database.wallpaperDao()
            dao.observeAll().first().single { it.builtIn == BuiltInWallpaper.BLACK_HOLE.key }
                .also { dao.activate(it.id) }
        }

        val rows = withDatabase { it.wallpaperDao().observeAll().first() }

        assertBuiltInsSeeded(rows)
        assertEquals(blackHole.copy(isActive = true), rows.single { it.id == blackHole.id })
    }

    private fun assertBuiltInsSeeded(rows: List<WallpaperEntity>) {
        val builtIns = rows.filter { it.builtIn != null }
        assertEquals(BuiltInWallpaper.entries.map { it.key }, builtIns.map { it.builtIn })
        builtIns.forEach { row ->
            assertEquals(MediaType.IMAGE, row.type)
            assertEquals("", row.originalPath)
            assertEquals(null, row.processedPath)
        }
    }

    private suspend fun <T> withDatabase(block: suspend (WallpapersDatabase) -> T): T {
        val database = WallpapersDatabase.builder(context).setDriver(BundledSQLiteDriver()).build()
        return try {
            block(database)
        } finally {
            database.close()
        }
    }

    /** Creates the database file the way Room [version] did: its tables and identity from the exported schema. */
    private fun createDatabase(version: Int, fill: (SQLiteConnection) -> Unit) {
        val schema = Json.parseToJsonElement(File(SCHEMAS_DIR, "$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        val path = context.getDatabasePath(WallpapersDatabase.NAME).path
        BundledSQLiteDriver().open(path).use { connection ->
            schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
                val table = entity.getValue("tableName").jsonPrimitive.content
                val statements = listOf(entity.getValue("createSql")) +
                    entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject.getValue("createSql") }
                statements.forEach { connection.execSQL(it.jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
            connection.execSQL("PRAGMA user_version = $version")
            fill(connection)
        }
    }

    /** Just enough of a `Context` for Room: the database directory, no system services. */
    private class DatabaseDirContext(private val dir: File) : ContextWrapper(null) {
        override fun getDatabasePath(name: String): File = File(dir, name)
        override fun getSystemService(name: String): Any? = null
    }

    private companion object {
        /** Gradle runs unit tests in the module directory. */
        val SCHEMAS_DIR = File("schemas/${WallpapersDatabase::class.qualifiedName}")
    }
}
