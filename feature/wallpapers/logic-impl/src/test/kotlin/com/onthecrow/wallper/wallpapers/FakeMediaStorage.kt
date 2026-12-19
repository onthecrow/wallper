package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.core.storage.EditorScratch
import com.onthecrow.wallper.core.storage.MediaStorage
import java.io.File

internal class FakeMediaStorage : MediaStorage {

    val deletedPaths = mutableListOf<String>()
    val persistedPaths = mutableListOf<String>()

    override fun scratch(slot: Int) =
        EditorScratch(File("editor/$slot/media"), File("editor/$slot/thumbnail"), File("editor/$slot/processed.mp4"))

    override fun copyToTemp(uri: String, slot: Int): String = scratch(slot).media.path
    override fun persistTempMedia(slot: Int): String = "originals/media"
    override fun persistTempProcessed(slot: Int): String = "originals/processed.mp4"
    override fun persistTempThumbnail(slot: Int): String = "thumbnails/thumbnail"
    override fun persistMedia(file: File): String = "originals/${file.name}".also(persistedPaths::add)
    override fun persistThumbnail(path: String): String = "thumbnails/${File(path).name}".also(persistedPaths::add)
    override fun clearTemp() = Unit
    override fun clearTemp(slot: Int) = Unit
    override fun sizeOfContent(uri: String): Long = 0L
    override fun availableBytes(): Long = Long.MAX_VALUE

    override fun delete(path: String) {
        deletedPaths += path
    }

    /** Ten bytes a character of its path, so sizes differ. */
    override fun sizeOf(path: String): Long = path.length * 10L
}
