package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject

/**
 * Why a download stopped. [retry]: worth trying again later (the connection, the server's limit); otherwise
 * the download gives up with [error].
 */
internal class CatalogDownloadException(
    val error: CatalogDownloadError,
    val retry: Boolean,
    cause: Throwable? = null,
) : Exception(error.name, cause)

/**
 * Downloads a catalog video into a file of its own in one stream, going on from what an earlier attempt left
 * (a range), and checks it against the catalog: its size and SHA-256. A file that isn't the one is deleted.
 */
internal class CatalogVideoDownload @Inject constructor(
    private val http: CatalogHttp,
    private val space: CatalogSpace,
) {

    /**
     * Downloads [wallpaper] into [target] and returns it, checked. [onProgress] gets the bytes there so far.
     * Throws [CatalogDownloadException]; [target] stays for the next attempt unless it is wrong.
     */
    suspend fun download(wallpaper: CatalogWallpaper, target: File, onProgress: (Long) -> Unit): File {
        target.parentFile?.mkdirs()
        // What an older version of this video left: it can't go on into this one.
        target.parentFile?.listFiles()?.filter { it != target && it.name.endsWith(CatalogFiles.PART) }
            ?.forEach(File::delete)
        val total = wallpaper.videoBytes
        if (target.length() > total) target.delete()
        if (target.length() < total) {
            checkSpace(target, total - target.length())
            fetch(wallpaper, target, onProgress)
        }
        onProgress(target.length())
        when {
            // The connection ended early: the next attempt goes on from here.
            target.length() < total -> throw CatalogDownloadException(CatalogDownloadError.OTHER, retry = true)
            target.length() > total || sha256(target) != wallpaper.videoSha256 -> {
                target.delete()
                throw CatalogDownloadException(CatalogDownloadError.CORRUPTED, retry = false)
            }
        }
        return target
    }

    private suspend fun fetch(wallpaper: CatalogWallpaper, target: File, onProgress: (Long) -> Unit) {
        val from = target.length()
        val job = currentCoroutineContext().job
        try {
            http.get(wallpaper.videoUrl, from) { response ->
                val append = when (response.code) {
                    206 -> true
                    // The whole file: the server ignored the range.
                    200 -> false
                    // The range is past the end: what is here can't be this file.
                    416 -> {
                        target.delete()
                        throw CatalogDownloadException(CatalogDownloadError.OTHER, retry = true)
                    }
                    404, 410 -> throw CatalogDownloadException(CatalogDownloadError.NOT_FOUND, retry = false)
                    // The Worker's daily limit, or the server is down.
                    408, 429, in 500..599 -> throw CatalogDownloadException(CatalogDownloadError.SERVER, retry = true)
                    else -> throw CatalogDownloadException(CatalogDownloadError.OTHER, retry = false)
                }
                var written = if (append) from else 0L
                FileOutputStream(target, append).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        job.ensureActive()
                        val read = response.body.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        onProgress(written)
                    }
                }
            }
        } catch (error: CatalogDownloadException) {
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            // A full disk shows as a failed write; anything else is the connection's.
            val noSpace = target.parentFile?.let { space.allocatableBytes(it) < MIN_FREE_BYTES } == true
            throw CatalogDownloadException(
                if (noSpace) CatalogDownloadError.NO_SPACE else CatalogDownloadError.OTHER,
                retry = !noSpace,
                cause = error,
            )
        }
    }

    private fun checkSpace(target: File, missing: Long) {
        val free = target.parentFile?.let(space::allocatableBytes) ?: return
        // Room for the rest and some to spare: the phone shouldn't be left full.
        if (free < missing + MIN_FREE_BYTES) throw CatalogDownloadException(CatalogDownloadError.NO_SPACE, retry = false)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
        const val MIN_FREE_BYTES = 100L * 1024 * 1024
    }
}
