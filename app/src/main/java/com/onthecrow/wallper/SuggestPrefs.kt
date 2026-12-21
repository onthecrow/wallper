package com.onthecrow.wallper

import android.content.Context
import androidx.core.content.edit
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Which suggests the user has seen: a flag by each one's key, in device-protected preferences like the rest of
 * the app's. Read only by the activity, once the suggests have something to show.
 */
internal class SuggestPrefs(context: Context) : SuggestMemory {

    private val preferences by lazy {
        context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    override suspend fun isShown(key: String): Boolean = withContext(Dispatchers.IO) { preferences.getBoolean(key, false) }

    override suspend fun markShown(key: String) = withContext(Dispatchers.IO) {
        preferences.edit { putBoolean(key, true) }
    }

    private companion object {
        const val PREFS = "suggests"
    }
}
