package com.onthecrow.wallper.starrynight.engine

import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.starrynight.data.StarryNightSettingsStore
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingSpeedups
import com.onthecrow.wallper.starrynight.scene.StarryNightFrame
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * The part of the painting a picture of the wallpaper shows, which has no launcher's pages: the one that stays in
 * place, or, when the wallpaper moves with the pages, the first one's: what the user put in the frame, either way.
 */
internal data class PreviewPlace(private val crop: PaintingCrop) {

    /** The user has chosen nothing about it. */
    val isDefault: Boolean get() = crop == PaintingCrop()

    /** @param tint none for the list, which shows every picture without its own. */
    fun put(frame: StarryNightFrame, speedups: PaintingSpeedups = PaintingSpeedups(), tint: Tint? = null) = frame.copy(
        settings = StarryNightSettings(firstPage = crop, speedups = speedups, tintArgb = tint?.argb),
        pageOffset = null,
    )

    companion object {
        fun of(settings: StarryNightSettings, movesWithPages: Boolean) =
            PreviewPlace(if (movesWithPages) settings.firstPage else settings.still ?: settings.firstPage)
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
