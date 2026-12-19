package com.onthecrow.wallper.core.storage

import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class MediaStorageImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : MediaStorage {

    // All device-protected, like the database: the wallpaper reads the media and the thumbnail (its
    // colours) before the first unlock. External storage isn't there yet then, and may be missing at all.
    private val deviceProtectedContext = context.createDeviceProtectedStorageContext()
    private val tempDir = File(deviceProtectedContext.filesDir, "editor")
    private val thumbnailsDir = File(deviceProtectedContext.filesDir, "thumbnails")
    private val originalsDir = deviceProtectedContext.filesDir

    override fun scratch(slot: Int): EditorScratch {
        val dir = File(tempDir, slot.toString())
        return EditorScratch(media = File(dir, "media"), thumbnail = File(dir, "thumbnail"), processed = File(dir, "processed.mp4"))
    }

    override fun copyToTemp(uri: String, slot: Int): String? = runCatching {
        val target = scratch(slot).media
        target.parentFile?.mkdirs()
        checkNotNull(context.contentResolver.openInputStream(uri.toUri())) { "Can't open $uri" }.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target.absolutePath
    }.onFailure(Timber::e).getOrNull()

    override fun persistTempMedia(slot: Int): String =
        scratch(slot).media.moveTo(File(originalsDir, randomName())).absolutePath
            .also { Timber.d("Tmp file saved: $it") }

    override fun persistTempProcessed(slot: Int): String =
        scratch(slot).processed.moveTo(File(originalsDir, "${randomName()}.mp4")).absolutePath

    override fun persistTempThumbnail(slot: Int): String? = runCatching {
        thumbnailsDir.mkdirs()
        scratch(slot).thumbnail.copyTo(File(thumbnailsDir, randomName()), overwrite = true).absolutePath
    }.onFailure(Timber::e).getOrNull()

    override fun persistMedia(file: File): String {
        return file.moveTo(File(originalsDir, "${randomName()}.mp4")).absolutePath
    }

    override fun persistThumbnail(path: String): String {
        thumbnailsDir.mkdirs()
        return File(path).copyTo(File(thumbnailsDir, randomName()), overwrite = true).absolutePath
    }

    override fun clearTemp() {
        if (!tempDir.deleteRecursively()) Timber.e("Can't delete all of $tempDir")
    }

    override fun clearTemp(slot: Int) {
        val dir = File(tempDir, slot.toString())
        if (dir.exists() && !dir.deleteRecursively()) Timber.e("Can't delete all of $dir")
    }

    override fun sizeOfContent(uri: String): Long = runCatching {
        context.contentResolver.openAssetFileDescriptor(uri.toUri(), "r")?.use { it.length }?.coerceAtLeast(0) ?: 0L
    }.getOrDefault(0L)

    override fun availableBytes(): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // What the system would free for the app too (other apps' caches), not only what is free now.
            runCatching {
                val storage = context.getSystemService(StorageManager::class.java)
                return storage.getAllocatableBytes(storage.getUuidForPath(originalsDir))
            }.onFailure(Timber::w)
        }
        return originalsDir.usableSpace
    }

    override fun delete(path: String) {
        runCatching {
            File(path).run { if (exists()) delete() }
        }.onFailure(Timber::e)
    }

    override fun sizeOf(path: String): Long = File(path).length()

    /** A rename where it can be one; otherwise a copy, and the source goes. */
    private fun File.moveTo(target: File): File {
        if (!renameTo(target)) {
            copyTo(target, overwrite = true)
            delete()
        }
        return target
    }

    private fun randomName() = UUID.randomUUID().toString()
}
