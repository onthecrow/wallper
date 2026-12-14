package com.onthecrow.wallper.wallpapers.catalog

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.logic.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * The notifications of a download while the app isn't on the screen: the foreground service's, with its progress
 * and a Stop ([CatalogDownloadStopReceiver]), then whether it was downloaded or why not. On the app's screen the
 * list says the same: its card, a snackbar. Each shows the wallpaper's preview, as wallpapers have no names. Quiet:
 * no sound, no badge.
 */
internal class CatalogDownloadNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** The catalog's [preview] small enough for a notification's picture; null while there is none. */
    fun pictureOf(preview: File): Bitmap? {
        if (!preview.exists()) return null
        val options = BitmapFactory.Options().apply { inSampleSize = PICTURE_SAMPLE_SIZE }
        return BitmapFactory.decodeFile(preview.path, options)
    }

    /** For the download of the catalog video [id], [bytes] of [total] so far. */
    fun foregroundInfo(id: String, notificationId: Int, bytes: Long, total: Long, picture: Bitmap?): ForegroundInfo {
        val percent = if (total > 0) (bytes * 100 / total).toInt().coerceIn(0, 100) else 0
        val notification = builder(picture)
            .setContentTitle(context.getString(R.string.catalog_download_title))
            .setProgress(100, percent, total <= 0)
            .setOngoing(true)
            .addAction(0, context.getString(R.string.catalog_download_stop), CatalogDownloadStopReceiver.pendingIntent(context, id))
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    /** The video [id] is a wallpaper now. */
    fun showDownloaded(id: String, picture: Bitmap?) = notifyResult(
        id,
        builder(picture)
            .setContentTitle(context.getString(R.string.catalog_downloaded_title))
            .setContentText(context.getString(R.string.catalog_downloaded_text)),
    )

    /** The download of the video [id] gave up, for [error]. */
    fun showFailed(id: String, error: CatalogDownloadError, picture: Bitmap?) = notifyResult(
        id,
        builder(picture)
            .setContentTitle(context.getString(R.string.catalog_download_failed_title))
            .setContentText(context.getString(error.messageRes())),
    )

    /** What an earlier download of [id] ended with: a new one is under way. */
    fun dismissResult(id: String) = NotificationManagerCompat.from(context).cancel(resultId(id))

    private fun notifyResult(id: String, builder: NotificationCompat.Builder) {
        // Without the permission (Android 13+) the user said no: the list tells it next time.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context).notify(resultId(id), builder.setAutoCancel(true).build())
    }

    private fun builder(picture: Bitmap?): NotificationCompat.Builder {
        createChannel()
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_catalog_download_notification)
            .setLargeIcon(picture)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openApp())
    }

    private fun openApp(): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Made, or its name and description brought up to date: the system keeps what it had otherwise. */
    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.catalog_downloads_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.catalog_downloads_channel_description)
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun resultId(id: String) = "catalog_result:$id".hashCode()

    @StringRes
    private fun CatalogDownloadError.messageRes(): Int = when (this) {
        CatalogDownloadError.NOT_FOUND -> R.string.catalog_failed_not_found
        CatalogDownloadError.SERVER -> R.string.catalog_failed_server
        CatalogDownloadError.NO_SPACE -> R.string.catalog_failed_no_space
        CatalogDownloadError.CORRUPTED -> R.string.catalog_failed_corrupted
        CatalogDownloadError.OTHER -> R.string.catalog_failed_other
    }

    private companion object {
        const val CHANNEL_ID = "catalog_downloads"
        /** The previews are 1200 px tall: a quarter is plenty for a notification. */
        const val PICTURE_SAMPLE_SIZE = 4
    }
}
