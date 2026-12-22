package com.onthecrow.wallper.starrynight.engine

import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.starrynight.data.StarryNightSettingsStore
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * The part of the painting a picture of the wallpaper shows, which has no launcher's pages: the one that stays in
 * place, or, when the wallpaper moves with the pages, halfway over them.
 */
internal data class PreviewPlace(private val settings: StarryNightSettings, private val pageOffset: Float?) {

    /** The user has chosen nothing about it. */
    val isDefault: Boolean get() = settings == StarryNightSettings()

    fun put(frame: StarryNightFrame) = frame.copy(settings = settings, pageOffset = pageOffset)

    companion object {
        private const val HALFWAY = 0.5f

        /** Only what the picture shows of [settings] is in it: another place changes nothing. */
        fun of(settings: StarryNightSettings, movesWithPages: Boolean) = if (movesWithPages) {
            PreviewPlace(settings.copy(stillPlace = StarryNightSettings.DEFAULT_PLACE), HALFWAY)
        } else {
            PreviewPlace(StarryNightSettings(stillPlace = settings.stillPlace), pageOffset = null)
        }
    }
}

/** [PreviewPlace] as the settings change: the painting's own, and the app's «Move with home screen pages». */
internal class PreviewPlaces @Inject constructor(
    private val settingsStore: StarryNightSettingsStore,
    private val wallpaperSettings: WallpaperSettingsSource,
) {
    fun observe(): Flow<PreviewPlace> = combine(
        settingsStore.settings,
        wallpaperSettings.settings.map { it.scrollsWithPages },
        PreviewPlace::of,
    ).distinctUntilChanged()
}
