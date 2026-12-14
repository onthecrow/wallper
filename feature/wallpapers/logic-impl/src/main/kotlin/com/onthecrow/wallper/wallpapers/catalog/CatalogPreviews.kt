package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The catalog's previews by video id: those [here], and those the server no longer has ([gone], a 404): a video
 * whose preview is gone is taken for gone from the server too, and isn't offered.
 */
internal data class PreviewFiles(
    val here: Map<String, String> = emptyMap(),
    val gone: Set<String> = emptySet(),
)

/**
 * The catalog's previews as files of their own: each is downloaded once and kept for as long as it is in the
 * catalog, as its name changes with the picture. The server is asked for one only while its file isn't here, so
 * every start after the first costs no request; not the image loader's cache, which the system empties when it
 * needs room.
 */
@Singleton
internal class CatalogPreviews @Inject constructor(
    private val files: CatalogFiles,
    private val http: CatalogHttp,
) {
    /** One download at a time, also across collectors. */
    private val downloading = Mutex()

    /** Previews the server said it hasn't, by file name: not asked for again while the app runs. */
    private val missing = ConcurrentHashMap.newKeySet<String>()

    /**
     * The previews of [wallpapers], the whole catalog as it is now: those here at once, then each one as it
     * arrives, downloaded one at a time in the catalog's order. Those that fail (no network yet, a server error)
     * are tried again a few times while this is collected ([RETRY_DELAYS_MS]), then at the next start. Files of
     * previews no longer in the catalog go, all of them for an empty catalog.
     */
    fun previews(wallpapers: List<CatalogWallpaper>): Flow<PreviewFiles> = flow {
        files.previews.mkdirs()
        removeOthers(wallpapers)
        val here = wallpapers.mapNotNull { wallpaper ->
            files.preview(wallpaper).takeIf(File::exists)?.let { wallpaper.id to it.path }
        }.toMap(LinkedHashMap())
        val gone = wallpapers.filter { files.preview(it).name in missing }.mapTo(mutableSetOf()) { it.id }
        emit(PreviewFiles(here.toMap(), gone.toSet()))
        for (retryDelay in listOf(0L) + RETRY_DELAYS_MS) {
            val missing = wallpapers.filter { it.id !in here && it.id !in gone }
            if (missing.isEmpty()) break
            delay(retryDelay)
            for (wallpaper in missing) {
                when (val result = download(wallpaper)) {
                    is Download.Here -> here[wallpaper.id] = result.file.path
                    Download.Gone -> gone += wallpaper.id
                    Download.Failed -> continue
                }
                emit(PreviewFiles(here.toMap(), gone.toSet()))
            }
        }
    }

    /** The preview of [wallpaper], downloaded now if it isn't here; null if it can't be. */
    suspend fun fetch(wallpaper: CatalogWallpaper): File? = (download(wallpaper) as? Download.Here)?.file

    private suspend fun download(wallpaper: CatalogWallpaper): Download = downloading.withLock {
        val file = files.preview(wallpaper)
        if (file.exists()) return@withLock Download.Here(file)
        if (file.name in missing) return@withLock Download.Gone
        val part = File(file.path + ".part")
        try {
            val found = http.get(wallpaper.previewUrl) { response ->
                when (response.code) {
                    200 -> {
                        part.outputStream().use { response.body.copyTo(it) }
                        true
                    }
                    404, 410 -> false
                    else -> throw IOException("HTTP ${response.code}")
                }
            }
            when {
                !found -> {
                    Timber.w("Preview of %s is gone from the server", wallpaper.id)
                    missing += file.name
                    Download.Gone
                }
                part.renameTo(file) -> Download.Here(file)
                else -> throw IOException("Can't keep $file")
            }
        } catch (error: CancellationException) {
            part.delete()
            throw error
        } catch (error: IOException) {
            Timber.w(error, "Preview of %s not downloaded", wallpaper.id)
            part.delete()
            Download.Failed
        }
    }

    private fun removeOthers(wallpapers: List<CatalogWallpaper>) {
        val kept = wallpapers.mapTo(HashSet()) { files.preview(it).name }
        files.previews.listFiles()?.filter { it.name !in kept }?.forEach(File::delete)
    }

    private companion object {
        /** Pauses before the passes that try the failed previews again. */
        val RETRY_DELAYS_MS = listOf(5_000L, 30_000L, 120_000L)
    }

    private sealed interface Download {
        data class Here(val file: File) : Download
        data object Gone : Download
        data object Failed : Download
    }
}
