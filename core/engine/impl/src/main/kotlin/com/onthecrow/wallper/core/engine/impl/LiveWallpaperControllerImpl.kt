package com.onthecrow.wallper.core.engine.impl

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import com.onthecrow.wallper.core.engine.LiveWallpaperController
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.WallpaperPicker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

internal class LiveWallpaperControllerImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val builtIns: BuiltInWallpapers,
) : LiveWallpaperController {

    private val service = ComponentName(context, WallperWallpaperService::class.java)

    override fun wallpaperPickers(): List<WallpaperPicker> =
        WallpaperPicker.entries.filter { picker -> resolves(createPickerIntent(picker)) }

    override fun createPickerIntent(picker: WallpaperPicker): Intent = when (picker) {
        WallpaperPicker.PREVIEW -> Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, service)
        WallpaperPicker.LIVE_WALLPAPERS -> Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
    }

    /** Whether an activity takes [intent] as `startActivity` would; from Android 11 the manifest's `<queries>` lets us see it. */
    private fun resolves(intent: Intent): Boolean {
        val packageManager = context.packageManager
        val match = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return match != null
    }

    override fun isSupported(wallpaper: BuiltInWallpaper): Boolean = builtIns[wallpaper]?.isSupported() == true

    override fun isWallpaperSet(): Boolean = WallpaperManager.getInstance(context).wallpaperInfo?.component == service

    // Any new wallpaper brings its colours, a live one once its engine is up: the system's own signal
    // of a change, with no binding to our service to keep alive.
    override fun wallpaperChanges(): Flow<Unit> = callbackFlow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            awaitClose()
            return@callbackFlow
        }
        val watch = ColorsWatch(WallpaperManager.getInstance(context)) { trySend(Unit) }
        watch.add()
        awaitClose { watch.remove() }
    }
}

/**
 * The only thing that may hold a `WallpaperManager.OnColorsChangedListener` (API 27): Androids before
 * can't load the listener's class, and a lambda that captured it would be cast to it in a class R8
 * shares between lambdas from all over the app (see `ThermalStatusWatch`).
 */
@RequiresApi(Build.VERSION_CODES.O_MR1)
private class ColorsWatch(private val manager: WallpaperManager, onChange: () -> Unit) {

    private val listener = WallpaperManager.OnColorsChangedListener { _, _ -> onChange() }

    fun add() = manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))

    fun remove() = manager.removeOnColorsChangedListener(listener)
}
