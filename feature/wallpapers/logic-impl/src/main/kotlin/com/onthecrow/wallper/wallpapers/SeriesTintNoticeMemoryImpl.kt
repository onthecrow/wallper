package com.onthecrow.wallper.wallpapers

import android.content.Context
import androidx.core.content.edit
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.wallpapers.domain.SeriesTintNoticeMemory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Device-protected, like the rest of the app's preferences. */
internal class SeriesTintNoticeMemoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchersProvider: DispatchersProvider,
) : SeriesTintNoticeMemory {

    private val preferences by lazy {
        context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    override suspend fun isDue(): Boolean = withContext(dispatchersProvider.io) {
        !preferences.getBoolean(KEY_DISMISSED, false)
    }

    override fun dismiss() = preferences.edit { putBoolean(KEY_DISMISSED, true) }

    private companion object {
        const val PREFS = "wallpapers"
        const val KEY_DISMISSED = "series_tint_notice_dismissed"
    }
}
