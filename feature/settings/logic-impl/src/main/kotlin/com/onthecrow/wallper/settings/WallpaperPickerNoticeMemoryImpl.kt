package com.onthecrow.wallper.settings

import android.content.Context
import androidx.core.content.edit
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.settings.domain.WallpaperPickerNoticeMemory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Device-protected, like the rest of the app's preferences; gone with the app, so once per install. */
internal class WallpaperPickerNoticeMemoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchersProvider: DispatchersProvider,
) : WallpaperPickerNoticeMemory {

    private val preferences by lazy {
        context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    override suspend fun isDue(picker: WallpaperPicker): Boolean = withContext(dispatchersProvider.io) {
        !preferences.getBoolean(keyOf(picker), false)
    }

    override fun markShown(picker: WallpaperPicker) = preferences.edit { putBoolean(keyOf(picker), true) }

    /** Stored keys: never rename them. */
    private fun keyOf(picker: WallpaperPicker): String = when (picker) {
        WallpaperPicker.PREVIEW -> "picker_notice_preview"
        WallpaperPicker.LIVE_WALLPAPERS -> "picker_notice_live_wallpapers"
    }

    private companion object {
        const val PREFS = "settings_notices"
    }
}
