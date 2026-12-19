package com.onthecrow.wallper.feedback

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.onthecrow.wallper.settings.domain.FeedbackAddress
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * The feedback form's address is Remote Config's `feedback_url`: what was activated last, or, with none yet (a
 * first start, a form opened before the catalog ever asked), what one fetch brings. Asked only when a message is
 * sent, from the settings, after the first unlock: Remote Config keeps its files in credential-encrypted
 * storage. Published empty, or not at all, the form can't send, which switches it off without a release. A build
 * without Firebase (no google-services.json) has none.
 */
internal class RemoteConfigFeedbackAddress @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : FeedbackAddress {

    override suspend fun url(): String? {
        if (FirebaseApp.getApps(context).isEmpty()) return null
        val config = FirebaseRemoteConfig.getInstance()
        fun current(): String? = config.getString(KEY).trim().takeIf { it.isNotEmpty() }
        return current() ?: suspendCancellableCoroutine { continuation ->
            config.fetchAndActivate().addOnCompleteListener { task ->
                if (!task.isSuccessful) Timber.w(task.exception, "Remote Config couldn't be fetched for the feedback's address")
                if (continuation.isActive) continuation.resume(current())
            }
        }
    }

    private companion object {
        const val KEY = "feedback_url"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class BuildTypeFeedbackModule {
    @Binds
    abstract fun bindFeedbackAddress(impl: RemoteConfigFeedbackAddress): FeedbackAddress
}
