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
import timber.log.Timber

/**
 * [StarryNightSettings] as one JSON string in device-protected SharedPreferences: the wallpaper reads them in
 * direct boot. One instance per process and the only writer, so the settings screen and the wallpaper see the
 * same flow.
 */
@Singleton
internal class StarryNightSettingsStore @Inject constructor(@ApplicationContext context: Context) : StarryNightSettingsSource {

    private val preferences = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    override val settings: StateFlow<StarryNightSettings> = _settings.asStateFlow()

    override fun update(settings: StarryNightSettings) {
        _settings.value = settings
        val text = settings.encode()
        Timber.i("The Starry Night's settings are now %s", text)
        preferences.edit { putString(KEY_SETTINGS, text) }
    }

    /** What can't be read is the defaults: then the log has what was there. */
    private fun read(): StarryNightSettings {
        val stored = preferences.getString(KEY_SETTINGS, null) ?: return StarryNightSettings()
        return StarryNightSettings.decode(stored).also { Timber.i("The Starry Night's settings: %s, stored as %s", it.encode(), stored) }
    }

    private companion object {
        const val FILE = "starry_night_settings"
        const val KEY_SETTINGS = "settings_v1"
    }
}
