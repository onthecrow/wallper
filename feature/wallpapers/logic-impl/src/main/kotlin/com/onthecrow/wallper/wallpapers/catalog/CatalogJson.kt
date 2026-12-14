package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * The catalog as Remote Config (or a debug build's file) holds it: the server's address and, for each video, the
 * names of its files there. A name is the file's content hashed: the server lets them be kept forever.
 *
 * ```
 * {"baseUrl": "https://…/", "wallpapers": [{"id": "1757428490", "video": "1757428490-142baf7a2f.mp4",
 *   "bytes": 32834749, "sha256": "…", "preview": "1757428490-ecc6f2cfd9.webp", "width": 3840, "height": 2160,
 *   "fps": 29.97, "codecs": "avc1.640033"}]}
 * ```
 */
@Serializable
internal data class CatalogJson(val baseUrl: String, val wallpapers: List<Item>) {

    @Serializable
    data class Item(
        val id: String,
        val video: String,
        val bytes: Long,
        val sha256: String,
        val preview: String,
        val width: Int,
        val height: Int,
        val fps: Float,
        val codecs: String,
    )
}

private val json = Json { ignoreUnknownKeys = true }

private val SHA256 = Regex("[0-9a-f]{64}")

/**
 * The videos [text] describes, in its order. A video that doesn't make sense, or whose id came before, is left
 * out; null for text that isn't a catalog (it is logged: a broken Remote Config value would show nothing).
 */
internal fun parseCatalog(text: String): List<CatalogWallpaper>? {
    val catalog = try {
        json.decodeFromString<CatalogJson>(text)
    } catch (error: SerializationException) {
        Timber.e(error, "The catalog isn't one")
        return null
    } catch (error: IllegalArgumentException) {
        Timber.e(error, "The catalog isn't one")
        return null
    }
    if (!catalog.baseUrl.startsWith("https://")) {
        Timber.e("The catalog's address isn't https: %s", catalog.baseUrl)
        return null
    }
    val base = catalog.baseUrl.trimEnd('/') + "/"
    val ids = mutableSetOf<String>()
    return catalog.wallpapers.mapNotNull { item ->
        val valid = item.id.isFileName() && item.video.isFileName() && item.preview.isFileName() &&
            item.bytes > 0 && SHA256.matches(item.sha256) && item.width > 0 && item.height > 0 && item.fps > 0f &&
            item.codecs.isNotBlank()
        if (!valid || !ids.add(item.id)) {
            Timber.w("Catalog video %s left out", item.id)
            return@mapNotNull null
        }
        CatalogWallpaper(
            id = item.id,
            videoUrl = base + item.video,
            videoBytes = item.bytes,
            videoSha256 = item.sha256,
            previewUrl = base + item.preview,
            width = item.width,
            height = item.height,
            frameRate = item.fps,
            codecs = item.codecs,
        )
    }
}

/** A plain name: it becomes a file's name on the phone too. */
private fun String.isFileName(): Boolean =
    isNotBlank() && all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' } && !startsWith(".")

/** The name of the file [url] points at: its last segment. */
internal val String.fileName: String get() = substringAfterLast('/')
