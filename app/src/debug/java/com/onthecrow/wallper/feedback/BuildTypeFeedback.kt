package com.onthecrow.wallper.feedback

import android.content.Context
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.settings.domain.FeedbackAddress
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject

/**
 * A debug build has no Firebase: the feedback form's address is the one line of
 * `app/src/debug/assets/feedback-url.txt`, the value Remote Config holds. The file isn't in git (it is the
 * server's address); without it the form can't send.
 */
internal class AssetFeedbackAddress @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchersProvider: DispatchersProvider,
) : FeedbackAddress {

    override suspend fun url(): String? = withContext(dispatchersProvider.io) {
        try {
            context.assets.open(FILE).bufferedReader().use { it.readText() }.trim().takeIf { it.isNotEmpty() }
        } catch (error: IOException) {
            Timber.w("No %s in the debug assets: the feedback form has nowhere to send", FILE)
            null
        }
    }

    private companion object {
        const val FILE = "feedback-url.txt"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class BuildTypeFeedbackModule {
    @Binds
    abstract fun bindFeedbackAddress(impl: AssetFeedbackAddress): FeedbackAddress
}
