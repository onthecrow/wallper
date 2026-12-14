package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The server's answer while it is being read: its status, the length of its body (-1 if not said) and the body. */
internal class CatalogResponse(val code: Int, val contentLength: Long, val body: InputStream)

/** GETs for the catalog's files; a seam for the tests. */
internal interface CatalogHttp {

    /**
     * Asks for [url] from byte [from] on (a range when it isn't 0) and hands the answer to [read] while the
     * connection is open. A cancelled coroutine closes the connection: [read] then fails with an IOException.
     */
    suspend fun <T> get(url: String, from: Long = 0, read: (CatalogResponse) -> T): T
}

@Singleton
internal class OkHttpCatalogHttp @Inject constructor(
    private val dispatchersProvider: DispatchersProvider,
) : CatalogHttp {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun <T> get(url: String, from: Long, read: (CatalogResponse) -> T): T =
        withContext(dispatchersProvider.io) {
            val request = Request.Builder()
                .url(url)
                .apply { if (from > 0) header("Range", "bytes=$from-") }
                .build()
            val call = client.newCall(request)
            val cancellation = coroutineContext.job.invokeOnCompletion { call.cancel() }
            try {
                call.execute().use { response ->
                    read(CatalogResponse(response.code, response.body.contentLength(), response.body.byteStream()))
                }
            } finally {
                cancellation.dispose()
            }
        }
}
