package com.onthecrow.wallper.settings.domain

import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.model.VideoPlayback
import kotlin.test.Test
import kotlin.test.assertEquals

class AppSettingsTest {

    @Test
    fun `of the defaults only the list's grouping is stored`() {
        assertEquals("""{"mainListGrouping":"NONE"}""", AppSettings().encode())
        assertEquals(AppSettings(), AppSettings.decode(AppSettings().encode()))
    }

    @Test
    fun `the list stays in the sections that were the default when the settings were stored`() {
        // As 3.1 and 4.0 stored a grouping by source, picked or never touched.
        for (stored in listOf("{}", """{"theme":"DARK"}""", """{"collectionCollapsed":true}""")) {
            val settings = AppSettings.decode(stored)
            assertEquals(MainListGrouping.SOURCE, settings.mainListGrouping, stored)
            // Also once another setting is changed.
            assertEquals(MainListGrouping.SOURCE, AppSettings.decode(settings.copy(dynamicColor = false).encode()).mainListGrouping)
        }
        assertEquals(MainListGrouping.TYPE, AppSettings.decode("""{"mainListGrouping":"TYPE"}""").mainListGrouping)
        assertEquals(MainListGrouping.NONE, AppSettings.decode("""{"mainListGrouping":"NONE"}""").mainListGrouping)
    }

    @Test
    fun `every grouping picked is read back`() {
        for (grouping in MainListGrouping.entries) {
            assertEquals(grouping, AppSettings.decode(AppSettings(mainListGrouping = grouping).encode()).mainListGrouping)
        }
    }

    @Test
    fun `changed settings round-trip`() {
        val settings = AppSettings(
            videoPlayback = VideoPlayback.ONCE,
            pauseVideoToSaveBattery = true,
            scrollVideoWithPages = true,
            theme = ThemeMode.DARK,
            dynamicColor = false,
            seriesSwitch = SeriesSwitch.WARM_ENGINES,
        )

        assertEquals(settings, AppSettings.decode(settings.encode()))
    }

    @Test
    fun `what this version doesn't know is skipped`() {
        val settings = AppSettings.decode(
            """{"theme":"SEPIA","seriesSwitch":"DISSOLVE","fromTheFuture":1,"activateNewWallpapers":false,"mainListGrouping":"COLOUR"}""",
        )

        assertEquals(AppSettings(activateNewWallpapers = false), settings)
    }

    @Test
    fun `the main list's view round-trips`() {
        val settings = AppSettings(
            mainListGrouping = MainListGrouping.TYPE,
            collapsedTypeSections = setOf("VIDEOS"),
            mainListSort = MainListSort.OLDEST,
            collectionFilter = CollectionFilter.ON_PHONE,
            myWallpapersCollapsed = true,
            collectionCollapsed = true,
        )

        assertEquals(settings, AppSettings.decode(settings.encode()))
    }

    @Test
    fun `built-ins hidden by the old switch become a folded collection`() {
        val sections = AppSettings(mainListGrouping = MainListGrouping.SOURCE)
        assertEquals(sections.copy(collectionCollapsed = true), AppSettings.decode("""{"showBuiltInWallpapers":false}"""))
        assertEquals(sections, AppSettings.decode("""{"showBuiltInWallpapers":true}"""))
    }

    @Test
    fun `once the collection is stored as unfolded the old switch counts no more`() {
        val unfolded = AppSettings.decode("""{"showBuiltInWallpapers":false}""").copy(collectionCollapsed = false, dynamicColor = false)
        val stored = unfolded.encode()

        assertEquals(unfolded, AppSettings.decode(stored))
        assertEquals(false, "showBuiltInWallpapers" in stored)
    }

    @Test
    fun `malformed text gives the defaults`() {
        assertEquals(AppSettings(), AppSettings.decode("{not json"))
        assertEquals(AppSettings(), AppSettings.decode("[1, 2]"))
    }

    @Test
    fun `the old switch for the list's sections, off, is no grouping until a grouping is stored`() {
        assertEquals(MainListGrouping.NONE, AppSettings.decode("""{"mainListGrouped":false}""").mainListGrouping)
        assertEquals(MainListGrouping.SOURCE, AppSettings.decode("""{"mainListGrouped":true}""").mainListGrouping)
        assertEquals(
            MainListGrouping.TYPE,
            AppSettings.decode("""{"mainListGrouped":false,"mainListGrouping":"TYPE"}""").mainListGrouping,
        )
        // Stored again, it is the new key.
        assertEquals(MainListGrouping.NONE, AppSettings.decode(AppSettings.decode("""{"mainListGrouped":false}""").encode()).mainListGrouping)
    }
}
