package com.onthecrow.wallper.editor.domain

import kotlinx.coroutines.flow.Flow

/**
 * The wallpapers the editor saves for the series being made under it: the series' screen opens the editor
 * with picked media (`EditorDestination.New(forSeries = true)`) and takes each new wallpaper as a member as
 * it is saved. Navigation carries no results, so the editor says it here. Nothing is kept for a listener
 * that comes later: the series' screen is there the whole time.
 */
interface SeriesAdditions {
    /** The id of each wallpaper as it is saved. */
    val added: Flow<Int>

    fun publish(wallpaperId: Int)
}
