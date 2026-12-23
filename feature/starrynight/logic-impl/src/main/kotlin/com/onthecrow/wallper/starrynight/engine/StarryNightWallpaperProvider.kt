package com.onthecrow.wallper.starrynight.engine

import android.app.ActivityManager
import android.app.WallpaperColors
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import androidx.core.content.getSystemService
import com.onthecrow.wallper.core.engine.BuiltInScene
import com.onthecrow.wallper.core.engine.BuiltInWallpaperProvider
import com.onthecrow.wallper.core.engine.EngineHost
import com.onthecrow.wallper.core.engine.SlideStart
import com.onthecrow.wallper.core.engine.WallpaperEngine
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.starrynight.data.PaintingLoader
import com.onthecrow.wallper.starrynight.data.StarryNightSettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** «The Starry Night» for the service, the list and the system picker. */
internal class StarryNightWallpaperProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsStore: StarryNightSettingsStore,
    private val wallpaperSettings: WallpaperSettingsSource,
    private val previewPlaces: PreviewPlaces,
    private val loader: PaintingLoader,
    private val listPreviews: StarryNightPreviews,
) : BuiltInWallpaperProvider {

    override val wallpaper = BuiltInWallpaper.STARRY_NIGHT

    /** The renderer needs OpenGL ES 3.0. */
    override fun isSupported(): Boolean {
        val version = context.getSystemService<ActivityManager>()?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
        return version >= GLES_3_0
    }

    override fun createEngine(
        context: Context,
        surfaceHolder: () -> SurfaceHolder,
        isPreview: Boolean,
        host: EngineHost,
    ): WallpaperEngine = StarryNightWallpaperEngine(context, surfaceHolder, host, settingsStore, wallpaperSettings.settings, loader)

    override val glesVersion = 3

    override fun createSlide(
        context: Context,
        surfaceHolder: () -> SurfaceHolder,
        isPreview: Boolean,
        host: EngineHost,
        slide: SlideStart,
    ): WallpaperEngine = StarryNightWallpaperEngine(context, surfaceHolder, host, settingsStore, wallpaperSettings.settings, loader, slide)

    override fun createScene(context: Context, onChanged: () -> Unit): BuiltInScene =
        StarryNightPreviewScene(context, loader, previewPlaces.observe(), settingsStore.settings, onChanged)

    /** The user's tint is in the colours. */
    override fun colorChanges(): Flow<Unit> = settingsStore.settings.map { it.tintArgb }.distinctUntilChanged().map {}

    /** The night's blue, the light swirls and the stars' yellow, as the user's tint leaves them. */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    override fun colors(): WallpaperColors {
        val tint = settingsStore.settings.value.tint
        fun seen(red: Float, green: Float, blue: Float) = Color.valueOf(
            red * (tint?.redFactor ?: 1f), green * (tint?.greenFactor ?: 1f), blue * (tint?.blueFactor ?: 1f),
        )
        val night = seen(0.16f, 0.27f, 0.51f)
        val swirls = seen(0.50f, 0.64f, 0.70f)
        val stars = seen(0.87f, 0.72f, 0.28f)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            WallpaperColors(night, swirls, stars, WallpaperColors.HINT_SUPPORTS_DARK_THEME)
        } else {
            WallpaperColors(night, swirls, stars)
        }
    }

    override fun previews(): Flow<String> = listPreviews.previews()

    private companion object {
        const val GLES_3_0 = 0x30000
    }
}
