package com.onthecrow.wallper.wallpapers.catalog

import android.content.Context
import android.graphics.Bitmap
import androidx.hilt.work.HiltWorker
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Downloads one catalog video and adds it as a wallpaper ([CatalogWallpaperInstaller]).
 *
 * While the app is on the screen it is plain background work: the card shows its progress, a notification would
 * only say the same. Once the app leaves the screen it becomes a foreground service with a notification, so that
 * the system lets it finish; Android 12+ allows that start because the app has only just left the screen. It
 * can't go back: the notification stays until the download ends. Started again by WorkManager after the app was
 * gone, it may not be allowed one: then it goes on as plain work, and an attempt cut short goes on from where it
 * stopped next time.
 */
@HiltWorker
internal class CatalogDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val download: CatalogVideoDownload,
    private val installer: CatalogWallpaperInstaller,
    private val files: CatalogFiles,
    private val notifications: CatalogDownloadNotifications,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val wallpaper = inputData.toCatalogWallpaper() ?: return failure(CatalogDownloadError.OTHER)
        val screenAspectRatio = inputData.getFloat(KEY_SCREEN_ASPECT_RATIO, DEFAULT_SCREEN_ASPECT_RATIO)
        val target = files.download(wallpaper)
        val attempts = DownloadAttempts(files.attempts(wallpaper.id))
        val bytesBefore = target.length()
        Timber.i("Catalog video %s: start %d, %d of %d bytes are here", wallpaper.id, runAttemptCount + 1, bytesBefore, wallpaper.videoBytes)
        val bytes = MutableStateFlow(bytesBefore)
        // For the notifications only, which show it while the app is away.
        val picture = lazy { notifications.pictureOf(files.preview(wallpaper)) }
        notifications.dismissResult(wallpaper.id)
        return try {
            coroutineScope {
                val progress = launch { publishProgress(bytes, wallpaper.videoBytes) }
                val foreground = launch { goForegroundOnceHidden(wallpaper.id, bytes, wallpaper.videoBytes, picture) }
                val file = download.download(wallpaper, target) { bytes.value = it }
                progress.cancel()
                foreground.cancel()
                installer.install(wallpaper, file, screenAspectRatio)
                // Its folder, empty now.
                files.downloadsOf(wallpaper.id).deleteRecursively()
            }
            Timber.i("Catalog video %s is downloaded", wallpaper.id)
            if (!isAppOnScreen()) notifications.showDownloaded(wallpaper.id, picture.value)
            Result.success()
        } catch (error: CatalogDownloadException) {
            if (error.retry && attempts.triesAgain(error.error, progressed = target.length() > bytesBefore)) {
                Timber.w(error, "Catalog video %s: %s with %d bytes here, to be tried again", wallpaper.id, error.error, target.length())
                Result.retry()
            } else {
                // What came stays: the user's next start goes on from it.
                attempts.clear()
                Timber.e(error, "Catalog video %s not downloaded: %s", wallpaper.id, error.error)
                gaveUp(wallpaper.id, error.error, picture)
            }
        } catch (error: CancellationException) {
            // Stopped by the system, what came stays to go on from; the user's Stop, in the list or the notification,
            // deletes it (CatalogDownloads.cancel).
            Timber.i("Catalog video %s: stopped with %d bytes here", wallpaper.id, target.length())
            throw error
        } catch (error: Exception) {
            Timber.e(error, "Catalog video %s not installed", wallpaper.id)
            target.delete()
            attempts.clear()
            gaveUp(wallpaper.id, CatalogDownloadError.OTHER, picture)
        }
    }

    /** On the app's screen the list says why (a snackbar); away from it, a notification does. */
    private fun gaveUp(id: String, error: CatalogDownloadError, picture: Lazy<Bitmap?>): Result {
        if (!isAppOnScreen()) notifications.showFailed(id, error, picture.value)
        return failure(error)
    }

    private fun isAppOnScreen() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    /** The bytes so far for the list's card, twice a second at most: each one is a write to WorkManager's database. */
    @OptIn(FlowPreview::class)
    private suspend fun publishProgress(bytes: MutableStateFlow<Long>, total: Long) {
        bytes.sample(PROGRESS_MILLIS).collect { setProgress(progressData(it, total)) }
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private suspend fun goForegroundOnceHidden(
        catalogId: String,
        bytes: MutableStateFlow<Long>,
        total: Long,
        picture: Lazy<Bitmap?>,
    ) {
        ProcessLifecycleOwner.get().lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.STARTED) }
        val notificationId = id.hashCode()
        try {
            setForeground(notifications.foregroundInfo(catalogId, notificationId, bytes.value, total, picture.value))
        } catch (error: IllegalStateException) {
            // Not allowed from the background: it goes on as plain work.
            Timber.w(error, "Catalog download stays in the background")
            return
        }
        bytes.sample(NOTIFICATION_MILLIS).collect {
            setForeground(notifications.foregroundInfo(catalogId, notificationId, it, total, picture.value))
        }
    }

    private fun failure(error: CatalogDownloadError) = Result.failure(workDataOf(KEY_ERROR to error.name))

    companion object {
        const val TAG = "catalog_download"
        const val KEY_BYTES = "bytes"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"
        private const val KEY_ID = "id"
        private const val KEY_VIDEO_URL = "video_url"
        private const val KEY_VIDEO_BYTES = "video_bytes"
        private const val KEY_VIDEO_SHA256 = "video_sha256"
        private const val KEY_PREVIEW_URL = "preview_url"
        private const val KEY_WIDTH = "width"
        private const val KEY_HEIGHT = "height"
        private const val KEY_FRAME_RATE = "frame_rate"
        private const val KEY_CODECS = "codecs"
        private const val KEY_SCREEN_ASPECT_RATIO = "screen_aspect_ratio"
        private const val DEFAULT_SCREEN_ASPECT_RATIO = 9f / 20f
        private const val PROGRESS_MILLIS = 500L
        private const val NOTIFICATION_MILLIS = 1_000L

        /** The unique work of [id]'s download: one at a time. */
        fun workName(id: String) = "catalog_download:$id"

        /** The tag that says which video a work downloads. */
        fun idTag(id: String) = "catalog:$id"

        fun idOf(tags: Set<String>): String? = tags.firstOrNull { it.startsWith("catalog:") }?.removePrefix("catalog:")

        /** Everything the work needs, so that it can run again after the app was gone: the catalog may have changed. */
        fun inputOf(wallpaper: CatalogWallpaper, screenAspectRatio: Float): Data = workDataOf(
            KEY_ID to wallpaper.id,
            KEY_VIDEO_URL to wallpaper.videoUrl,
            KEY_VIDEO_BYTES to wallpaper.videoBytes,
            KEY_VIDEO_SHA256 to wallpaper.videoSha256,
            KEY_PREVIEW_URL to wallpaper.previewUrl,
            KEY_WIDTH to wallpaper.width,
            KEY_HEIGHT to wallpaper.height,
            KEY_FRAME_RATE to wallpaper.frameRate,
            KEY_CODECS to wallpaper.codecs,
            KEY_SCREEN_ASPECT_RATIO to screenAspectRatio,
        )

        fun progressData(bytes: Long, total: Long): Data = workDataOf(KEY_BYTES to bytes, KEY_TOTAL to total)

        private fun Data.toCatalogWallpaper(): CatalogWallpaper? = CatalogWallpaper(
            id = getString(KEY_ID) ?: return null,
            videoUrl = getString(KEY_VIDEO_URL) ?: return null,
            videoBytes = getLong(KEY_VIDEO_BYTES, 0).takeIf { it > 0 } ?: return null,
            videoSha256 = getString(KEY_VIDEO_SHA256) ?: return null,
            previewUrl = getString(KEY_PREVIEW_URL) ?: return null,
            width = getInt(KEY_WIDTH, 0),
            height = getInt(KEY_HEIGHT, 0),
            frameRate = getFloat(KEY_FRAME_RATE, 0f),
            codecs = getString(KEY_CODECS).orEmpty(),
        )
    }
}
