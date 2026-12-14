package com.onthecrow.wallper.wallpapers.catalog

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import androidx.work.await
import com.onthecrow.wallper.core.coroutines.ApplicationScopeProvider
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The catalog's downloads as WorkManager's work ([CatalogDownloadWorker]): one at a time per video, waiting for
 * the network, tried again after a while when the connection or the server fails.
 */
@Singleton
internal class CatalogDownloads @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val files: CatalogFiles,
    private val dispatchersProvider: DispatchersProvider,
    private val scopeProvider: ApplicationScopeProvider,
) {
    // Only once the list asks: WorkManager keeps its database in credential-encrypted storage.
    private val workManager by lazy { WorkManager.getInstance(context) }

    /**
     * Starts WorkManager, which starts only when asked: it then schedules again what a force stop of the app
     * cancelled (its `ForceStopRunnable`), and a download stopped so goes on. Off the main thread: it opens its
     * database.
     */
    fun resume() {
        scopeProvider.applicationScope.launch(dispatchersProvider.io) {
            // Getting it starts it.
            workManager
        }
    }

    /** Returns whether it can start now; offline it waits for a network ([isOnline]). */
    fun start(wallpaper: CatalogWallpaper, screenAspectRatio: Float): Boolean {
        // A finished attempt would read as this one's state until it starts.
        workManager.pruneWork()
        val request = OneTimeWorkRequestBuilder<CatalogDownloadWorker>()
            .setInputData(CatalogDownloadWorker.inputOf(wallpaper, screenAspectRatio))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .addTag(CatalogDownloadWorker.TAG)
            .addTag(CatalogDownloadWorker.idTag(wallpaper.id))
            .build()
        workManager.enqueueUniqueWork(CatalogDownloadWorker.workName(wallpaper.id), ExistingWorkPolicy.KEEP, request)
        return isOnline()
    }

    /**
     * A network that reaches the internet, as WorkManager's constraint waits for: connected and checked by the
     * system (a Wi-Fi behind a sign-in page isn't).
     */
    private fun isOnline(): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val capabilities = connectivity.activeNetwork?.let(connectivity::getNetworkCapabilities) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * The user's Stop: what came goes, once the work is cancelled (a file still open for writing would only be
     * unlinked). The job ends when it is gone.
     */
    fun cancel(id: String): Job {
        val operation = workManager.cancelUniqueWork(CatalogDownloadWorker.workName(id))
        return scopeProvider.applicationScope.launch(dispatchersProvider.io) {
            operation.await()
            files.downloadsOf(id).deleteRecursively()
        }
    }

    /** Each video's download by id, while there is one or until a failed one is started again. */
    fun observe(): Flow<Map<String, CatalogDownload>> =
        workManager.getWorkInfosByTagFlow(CatalogDownloadWorker.TAG).map { infos ->
            infos.groupBy { CatalogDownloadWorker.idOf(it.tags) }
                .mapNotNull { (id, works) -> id?.let { works.download()?.let { download -> id to download } } }
                .toMap()
        }

    /** The one under way, if any; else a failed one. A finished or cancelled one is nothing. */
    private fun List<WorkInfo>.download(): CatalogDownload? {
        firstOrNull { !it.state.isFinished }?.let { work ->
            return when (work.state) {
                WorkInfo.State.RUNNING -> CatalogDownload.Running(work.progress())
                else -> CatalogDownload.Waiting(null)
            }
        }
        val failed = firstOrNull { it.state == WorkInfo.State.FAILED } ?: return null
        val error = failed.outputData.getString(CatalogDownloadWorker.KEY_ERROR)
            ?.let { name -> CatalogDownloadError.entries.firstOrNull { it.name == name } }
            ?: CatalogDownloadError.OTHER
        return CatalogDownload.Failed(error)
    }

    private fun WorkInfo.progress(): Float? {
        val total = progress.getLong(CatalogDownloadWorker.KEY_TOTAL, 0)
        if (total <= 0) return null
        return (progress.getLong(CatalogDownloadWorker.KEY_BYTES, 0).toFloat() / total).coerceIn(0f, 1f)
    }

    private companion object {
        /**
         * The wait before another try grows by this much with each start of the work, the system's stops
         * included (WorkManager counts them all): 2.5 min after ten, where doubling made it an hour after nine
         * and kept a download that went on through a bad connection waiting with the network back. How long
         * there is no network is the constraint's to wait out, and how many tries [DownloadAttempts]'.
         */
        const val BACKOFF_SECONDS = 15L
    }
}
