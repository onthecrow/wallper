package com.onthecrow.wallper.starrynight.data

import android.content.Context
import androidx.core.content.edit
import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import com.onthecrow.wallper.starrynight.source.StarryNightSettingsSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [StarryNightSettings] as one JSON string in device-protected SharedPreferences: the wallpaper reads them in
 * direct boot. One instance per process and the only writer, so the settings screen and the wallpaper see the
 * same flow.
 */
@Singleton
internal class StarryNightSettingsStore @Inject constructor(@ApplicationContext context: Context) : StarryNightSettingsSource {

    private val preferences = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(
        preferences.getString(KEY_SETTINGS, null)?.let(StarryNightSettings::decode) ?: StarryNightSettings(),
    )
    override val settings: StateFlow<StarryNightSettings> = _settings.asStateFlow()

    override fun update(settings: StarryNightSettings) {
        _settings.value = settings
        preferences.edit { putString(KEY_SETTINGS, settings.encode()) }
    }

    private companion object {
        const val FILE = "starry_night_settings"
        const val KEY_SETTINGS = "settings_v1"
    }
}
