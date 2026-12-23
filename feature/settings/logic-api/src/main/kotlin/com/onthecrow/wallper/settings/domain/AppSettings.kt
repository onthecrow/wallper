package com.onthecrow.wallper.settings.domain

import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.model.VideoPlayback
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * What the user may change about the app as a whole; the black hole has settings of its own.
 * Stored as JSON ([encode], [decode]) with only what differs from the defaults: a setting the user never
 * changed follows the defaults of the next version ([mainListGrouping] is stored always, see there). A field's name
 * is its stored key: never rename one.
 */
@Serializable
data class AppSettings(
    val videoPlayback: VideoPlayback = VideoPlayback.LOOP,
    /** Pause video wallpapers in Battery Saver and when the phone is hot; off unless the user turns it on. */
    val pauseVideoToSaveBattery: Boolean = false,
    /**
     * Move every wallpaper with the launcher's pages: original videos pan, the black hole turns. Off unless the
     * user turns it on: the wallpaper stays as it was cropped.
     */
    val scrollVideoWithPages: Boolean = false,
    /** Make a wallpaper the active one as soon as it is added. */
    val activateNewWallpapers: Boolean = true,
    /**
     * The main list's sections: none unless the user asks for them, one list of what is on the phone, then what can
     * be downloaded; or the user's own wallpapers and the collection; or by what each is.
     *
     * Always stored: up to 4.0 the default was [MainListGrouping.SOURCE], which was therefore stored as nothing, and
     * settings without a grouping are of that time ([decode]).
     */
    @EncodeDefault
    val mainListGrouping: MainListGrouping = MainListGrouping.NONE,
    /**
     * The main list by when each wallpaper was added, newest first unless the user turns it round: the user's own,
     * or everything on the phone while the list isn't grouped.
     */
    val mainListSort: MainListSort = MainListSort.NEWEST,
    val collectionFilter: CollectionFilter = CollectionFilter.ALL,
    /** The main list's sections folded away: each still shows the active wallpaper if it has it. */
    val myWallpapersCollapsed: Boolean = false,
    val collectionCollapsed: Boolean = false,
    /** The folded sections of the list grouped by type, by the names the main list gives them: never rename one. */
    val collapsedTypeSections: Set<String> = emptySet(),
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Material You: the phone's system colours, taken from its wallpaper or picked in its settings (Android 12+). */
    val dynamicColor: Boolean = true,
    /** Let Firebase collect usage statistics (Analytics) and crash reports (Crashlytics); only release builds have it. */
    val shareUsageAndCrashData: Boolean = true,
    /**
     * How a series changes its slides: on the GL thread its slides share, release builds included, unless a
     * debuggable build picks another way in its debug settings.
     */
    val seriesSwitch: SeriesSwitch = SeriesSwitch.SHARED_GL,
) {
    /** Only what differs from the defaults, and the grouping. */
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true // a setting a newer version stored and this one doesn't know
            coerceInputValues = true // an enum value this version doesn't know becomes the default
        }

        /** Malformed text gives the defaults. */
        fun decode(text: String): AppSettings = try {
            val stored = json.parseToJsonElement(text).jsonObject
            json.decodeFromJsonElement(serializer(), stored).migrated(stored)
        } catch (_: SerializationException) {
            AppSettings()
        } catch (_: IllegalArgumentException) {
            AppSettings()
        }

        /**
         * «Show built-in wallpapers» went when the main list got its sections: the collection folds away
         * instead, and shows the active wallpaper as the switch did. Off, it becomes a folded collection, until
         * the user unfolds it or changes anything else (then it is stored as that and the old key goes).
         * The list's old switch for its sections ([LEGACY_GROUPED]) is read the same way.
         */
        private fun AppSettings.migrated(stored: JsonObject): AppSettings {
            val hidBuiltIns = stored[LEGACY_SHOW_BUILT_INS]?.jsonPrimitive?.booleanOrNull == false
            val folded = if (hidBuiltIns && COLLECTION_COLLAPSED !in stored) copy(collectionCollapsed = true) else this
            if (GROUPING in stored) return folded
            // «Group into sections» was a switch before the list could be grouped by type: off, it is no grouping.
            val ungrouped = stored[LEGACY_GROUPED]?.jsonPrimitive?.booleanOrNull == false
            // Otherwise the list was in the sections that were the default then, maybe as the user had picked them:
            // it stays so. Who never changed a setting has nothing stored and gets today's default.
            return folded.copy(mainListGrouping = if (ungrouped) MainListGrouping.NONE else MainListGrouping.SOURCE)
        }

        private const val LEGACY_SHOW_BUILT_INS = "showBuiltInWallpapers"
        private const val COLLECTION_COLLAPSED = "collectionCollapsed"
        private const val LEGACY_GROUPED = "mainListGrouped"
        private const val GROUPING = "mainListGrouping"
    }
}

/** Stored by name: never rename one. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    /** Whether the app is dark in this mode while the system's theme is dark or not. */
    fun isDark(isSystemInDarkTheme: Boolean): Boolean = when (this) {
        SYSTEM -> isSystemInDarkTheme
        LIGHT -> false
        DARK -> true
    }
}
