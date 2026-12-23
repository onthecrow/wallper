package com.onthecrow.wallper.blackhole.data

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.core.content.edit
import com.onthecrow.wallper.blackhole.physics.BlackHoleSettings
import com.onthecrow.wallper.blackhole.source.BlackHoleSettingsSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

/**
 * [BlackHoleSettings] as one JSON string in device-protected SharedPreferences: the wallpaper reads them
 * in direct boot. One instance per process and the only writer, so the settings screen and the wallpaper
 * see the same flow.
 *
 * Only a debuggable build has the screen to change them: elsewhere the black hole always looks as it does by
 * default, whatever an earlier version with that screen has stored, which stays where it is.
 */
@Singleton
internal class BlackHoleSettingsStore @Inject constructor(@ApplicationContext context: Context) : BlackHoleSettingsSource {

    private val preferences = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private val _settings = MutableStateFlow(if (isDebuggable) read() else BlackHoleSettings())
    override val settings: StateFlow<BlackHoleSettings> = _settings.asStateFlow()

    override fun update(transform: (BlackHoleSettings) -> BlackHoleSettings) {
        if (!isDebuggable) return
        val next = _settings.updateAndGet(transform)
        val text = next.encode()
        Timber.i("The black hole's settings are now %s", text)
        preferences.edit { putString(KEY_SETTINGS, text) }
    }

    private fun read(): BlackHoleSettings {
        preferences.getString(KEY_SETTINGS, null)?.let { stored ->
            // What can't be read is the defaults: then the log has what was there.
            return BlackHoleSettings.decode(stored).also { Timber.i("The black hole's settings: %s, stored as %s", it.encode(), stored) }
        }
        val legacy = preferences.all
        if (legacy.isEmpty()) return BlackHoleSettings()
        // The first versions stored one key per setting: move them to JSON once.
        val settings = BlackHoleSettings.fromLegacyPreferences(legacy)
        preferences.edit {
            clear()
            putString(KEY_SETTINGS, settings.encode())
        }
        return settings
    }

    private companion object {
        const val FILE = "black_hole_settings"

        /** Bump the version (and read the older key once) if the JSON stops being compatible. */
        const val KEY_SETTINGS = "settings_v1"
    }
}
