package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.storage.EditorScratch
import com.onthecrow.wallper.core.storage.MediaStorage
import java.io.File

/** Records what reaches permanent storage and what is deleted; the scratch files are never touched. */
internal class FakeMediaStorage : MediaStorage {

    val persisted = mutableListOf<String>()
    val deleted = mutableListOf<String>()
    var clears = 0
    val clearedSlots = mutableListOf<Int>()

    /** What [sizeOf] and [sizeOfContent] say, by path or uri; nothing else has a size. */
    val sizes = mutableMapOf<String, Long>()
    var available = Long.MAX_VALUE

    override fun scratch(slot: Int) = EditorScratch(
        media = File("editor/$slot/media"),
        thumbnail = File("editor/$slot/thumbnail"),
        processed = File("editor/$slot/processed.mp4"),
    )

    override fun copyToTemp(uri: String, slot: Int) = scratch(slot).media.path
    override fun persistTempMedia(slot: Int) = media(slot).also(persisted::add)
    override fun persistTempProcessed(slot: Int) = processed(slot).also(persisted::add)
    override fun persistTempThumbnail(slot: Int) = thumbnail(slot).also(persisted::add)
    override fun persistMedia(file: File) = MEDIA.also(persisted::add)
    override fun persistThumbnail(path: String) = THUMBNAIL.also(persisted::add)

    override fun clearTemp() {
        clears++
    }

    override fun clearTemp(slot: Int) {
        clearedSlots += slot
    }

    override fun delete(path: String) {
        // The export clears its scratch output first: that is not a permanent file going.
        if (!path.startsWith("editor/")) deleted += path
    }

    override fun sizeOf(path: String) = sizes[path] ?: 0L
    override fun sizeOfContent(uri: String) = sizes[uri] ?: 0L
    override fun availableBytes() = available

    companion object {
        const val MEDIA = "originals/media"
        const val PROCESSED = "originals/processed.mp4"
        const val THUMBNAIL = "thumbnails/thumbnail"

        /** Slot 0 gets the names above; the others their slot's. */
        fun media(slot: Int) = if (slot == 0) MEDIA else "originals/media$slot"
        fun processed(slot: Int) = if (slot == 0) PROCESSED else "originals/processed$slot.mp4"
        fun thumbnail(slot: Int) = if (slot == 0) THUMBNAIL else "thumbnails/thumbnail$slot"
    }
}
