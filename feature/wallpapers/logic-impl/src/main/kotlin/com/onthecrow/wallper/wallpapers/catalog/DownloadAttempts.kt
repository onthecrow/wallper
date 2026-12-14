package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import java.io.File

/**
 * Whether a download that failed for a reason worth another try ([CatalogDownloadException.retry]) gets one.
 *
 * Only failed attempts that brought nothing count, in a row, kept in [file] beside the download across
 * WorkManager's runs ([CatalogFiles.attempts]). WorkManager's own count grows with every start, also after the
 * system stopped the work (the network gone, the time background work gets, the process killed): a download
 * that went on through a bad connection gave up on the way. An attempt that brought bytes is always tried
 * again: the file has an end.
 */
internal class DownloadAttempts(private val file: File) {

    /** Counts an attempt that failed with [error]; [progressed] if it brought bytes. Returns whether to try again. */
    fun triesAgain(error: CatalogDownloadError, progressed: Boolean): Boolean {
        val fruitless = if (progressed) 0 else count() + 1
        if (fruitless >= maxFruitless(error)) return false
        file.parentFile?.mkdirs()
        file.writeText(fruitless.toString())
        return true
    }

    /** The download ended, or gave up: a new start counts from nothing. */
    fun clear() {
        file.delete()
    }

    private fun count(): Int = runCatching { file.readText().trim().toInt() }.getOrDefault(0)

    internal companion object {
        /** The server keeps refusing: give up after a few tries. A connection that brings nothing, a few more. */
        fun maxFruitless(error: CatalogDownloadError) = if (error == CatalogDownloadError.SERVER) 5 else 10
    }
}
