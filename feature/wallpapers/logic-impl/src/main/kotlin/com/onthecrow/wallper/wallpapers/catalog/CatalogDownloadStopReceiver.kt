package com.onthecrow.wallper.wallpapers.catalog

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The Stop of a download's notification. It stops the download as the list's Stop does ([CatalogDownloads.cancel]):
 * what came goes. WorkManager's own cancel would keep it, like a stop by the system, for as long as the video is in
 * the catalog.
 */
@AndroidEntryPoint
internal class CatalogDownloadStopReceiver : BroadcastReceiver() {

    @Inject
    internal lateinit var downloads: CatalogDownloads

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart ?: return
        // The process may go once the foreground service has: it stays until what came is deleted.
        val result = goAsync()
        downloads.cancel(id).invokeOnCompletion { result.finish() }
    }

    companion object {
        /** Stops the download of the catalog video [id]. */
        fun pendingIntent(context: Context, id: String): PendingIntent {
            // One per video: intents that differ only in their extras would be the same PendingIntent.
            val intent = Intent(context, CatalogDownloadStopReceiver::class.java).setData(Uri.fromParts(SCHEME, id, null))
            return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private const val SCHEME = "catalog"
    }
}
