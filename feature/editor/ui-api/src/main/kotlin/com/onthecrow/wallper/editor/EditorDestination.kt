package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.navigation.Destination
import kotlinx.serialization.Serializable

/**
 * The editor: picked media made into new wallpapers, or saved wallpapers edited again, one or several together,
 * each on the page of the feature it is of ([EditorPage]).
 */
sealed interface EditorDestination : Destination {

    /**
     * Freshly picked media at [uris], one or several: each becomes a wallpaper. [skipped] more were picked
     * with them that the editor can't open, which it says.
     *
     * With [forSeries] they are picked for the series being made on the screen under the editor: they are
     * wallpapers like any other, but none becomes the active one, and the series takes each as a member.
     */
    @Serializable
    data class New(val uris: List<String>, val skipped: Int = 0, val forSeries: Boolean = false) : EditorDestination {
        constructor(uri: String) : this(listOf(uri))
    }

    /**
     * Saved wallpapers [wallpaperIds], one or several edited together, in the order the editor lists them, each
     * saved over itself. Those of them that are series are [seriesIds], the built-in ones [builtIns], by their
     * keys; the rest are the user's media, of which only one that keeps its original can be edited.
     */
    @Serializable
    data class Edit(
        val wallpaperIds: List<Int>,
        val seriesIds: Set<Int> = emptySet(),
        val builtIns: Map<Int, String> = emptyMap(),
    ) : EditorDestination {
        constructor(wallpaperId: Int) : this(listOf(wallpaperId))

        /** The user's media among them. */
        val mediaIds: List<Int> get() = wallpaperIds.filter { it !in seriesIds && it !in builtIns }
    }

    companion object {
        /** The most media the editor opens at once: each is copied before it shows. */
        const val MAX_MEDIA = 100
    }
}
