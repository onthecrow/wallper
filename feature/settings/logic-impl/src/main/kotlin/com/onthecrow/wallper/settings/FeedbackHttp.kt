package com.onthecrow.wallper.settings

import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The feedback form's one request; a seam for the tests. */
internal interface FeedbackHttp {
    /** POSTs [json] to [url] and returns the server's status. Fails with an IOException when it can't be reached. */
    suspend fun post(url: String, json: String): Int
}

@Singleton
internal class OkHttpFeedbackHttp @Inject constructor(
    private val dispatchersProvider: DispatchersProvider,
) : FeedbackHttp {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            // The server answers only once it has passed the message on.
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun post(url: String, json: String): Int = withContext(dispatchersProvider.io) {
        val request = Request.Builder().url(url).post(json.toRequestBody(JSON)).build()
        val call = client.newCall(request)
        val cancellation = coroutineContext.job.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { it.code }
        } finally {
            cancellation.dispose()
        }
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
