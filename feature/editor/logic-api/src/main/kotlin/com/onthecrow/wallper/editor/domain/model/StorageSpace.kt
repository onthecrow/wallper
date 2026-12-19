package com.onthecrow.wallper.editor.domain.model

/** The room picked media needs ([neededBytes], with some to spare for what the editor makes of it) and the room there is. */
data class StorageSpace(val neededBytes: Long, val availableBytes: Long) {
    val isEnough: Boolean get() = neededBytes <= availableBytes

    companion object {
        /** What the media takes and a quarter more, for optimised exports, and [MARGIN_BYTES]. */
        fun of(mediaBytes: Long, availableBytes: Long) =
            StorageSpace(neededBytes = mediaBytes + mediaBytes / 4 + MARGIN_BYTES, availableBytes = availableBytes)

        /** For thumbnails, the database and whatever else is written meanwhile. */
        const val MARGIN_BYTES = 50L * 1024 * 1024
    }
}
