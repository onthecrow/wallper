package com.onthecrow.wallper.wallpapers.catalog

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.core.graphics.scale
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.reshaped
import com.onthecrow.wallper.core.storage.MediaStorage
import com.onthecrow.wallper.wallpapers.data.WallpapersRepository
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import com.onthecrow.wallper.wallpapers.domain.model.NewWallpaper
import com.onthecrow.wallper.wallpapers.mapper.toEntity
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Makes a checked download a wallpaper, as the editor would save it untouched: «Original», cropped to the middle in
 * the screen's proportions, whole, without a tint. Its thumbnail is a copy of the catalog's preview (its first
 * frame, or the first one past a fade from black): deleting the wallpaper deletes its thumbnail, and the preview
 * stays for the card that offers it again. Without the preview (the server didn't give it) the thumbnail is the
 * video's first frame: a wallpaper without one would be an empty card in the list for good.
 */
internal class CatalogWallpaperInstaller @Inject constructor(
    private val mediaStorage: MediaStorage,
    private val wallpapersRepository: WallpapersRepository,
    private val previews: CatalogPreviews,
) {
    /**
     * [file] goes either way: into the wallpaper's storage, or deleted if the wallpaper is there already. Once the
     * files start moving it runs to its end, stopped or not: halfway, it could leave a row whose files are gone, or
     * lose a download that was all there.
     */
    suspend fun install(wallpaper: CatalogWallpaper, file: File, screenAspectRatio: Float) {
        if (wallpapersRepository.getByRemoteId(wallpaper.id) != null) {
            file.delete()
            return
        }
        val mediaInfo = readMediaInfo(file)
        val firstFrame = File(file.parentFile, FIRST_FRAME)
        val thumbnail = previews.fetch(wallpaper) ?: firstFrame.takeIf { writeFirstFrame(file, it) }
        withContext(NonCancellable) {
            val persisted = mutableListOf<String>()
            try {
                val originalPath = mediaStorage.persistMedia(file).also(persisted::add)
                val thumbnailPath = thumbnail?.let { mediaStorage.persistThumbnail(it.path) }?.also(persisted::add).orEmpty()
                val new = NewWallpaper.Media(
                    type = MediaType.VIDEO,
                    originalPath = originalPath,
                    thumbnailPath = thumbnailPath,
                    crop = middleCrop(mediaInfo, screenAspectRatio),
                    clip = ClipRange(0, 0),
                    mediaInfo = mediaInfo,
                    catalogId = wallpaper.id,
                )
                wallpapersRepository.insert(new.toEntity())
            } catch (error: Throwable) {
                persisted.forEach(mediaStorage::delete)
                throw error
            } finally {
                firstFrame.delete()
            }
        }
    }

    private fun readMediaInfo(file: File): MediaInfo = withRetriever(file) { retriever ->
        fun int(key: Int) = retriever.extractMetadata(key)?.toIntOrNull()
        MediaInfo(
            width = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) ?: throw IOException("No video in $file"),
            height = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) ?: throw IOException("No video in $file"),
            rotation = int(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0,
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
        )
    }

    /** The video's first frame into [target], as tall as the catalog's previews at most; false if it can't be. */
    private fun writeFirstFrame(video: File, target: File): Boolean = try {
        withRetriever(video) { retriever ->
            val frame = retriever.getFrameAtTime(0) ?: throw IOException("No frame in $video")
            val scale = (FIRST_FRAME_MAX_SIDE.toFloat() / maxOf(frame.width, frame.height)).coerceAtMost(1f)
            val scaled = if (scale < 1f) {
                frame.scale((frame.width * scale).roundToInt(), (frame.height * scale).roundToInt())
            } else {
                frame
            }
            target.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, FIRST_FRAME_QUALITY, it) }
            if (scaled !== frame) scaled.recycle()
            frame.recycle()
            true
        }
    } catch (error: IOException) {
        Timber.e(error, "No thumbnail for the catalog video %s", video.name)
        false
    }

    private inline fun <T> withRetriever(file: File, read: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            return read(retriever)
        } catch (error: RuntimeException) {
            throw IOException("Can't read $file", error)
        } finally {
            retriever.release()
        }
    }

    private companion object {
        const val FIRST_FRAME = "first_frame.jpg"
        /** As the catalog's previews: 1200 px on their long side. */
        const val FIRST_FRAME_MAX_SIDE = 1200
        const val FIRST_FRAME_QUALITY = 90
    }
}

/** The largest crop in [screenAspectRatio] (width / height) in the middle of the frame as shown. */
internal fun middleCrop(mediaInfo: MediaInfo, screenAspectRatio: Float): CropRect {
    val width = mediaInfo.displayWidth
    val height = mediaInfo.displayHeight
    return CropRect(0, 0, width, height).reshaped(screenAspectRatio, width, height)
}
