package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.storage.MediaStorage
import com.onthecrow.wallper.editor.domain.PrepareMediaUseCase
import com.onthecrow.wallper.editor.domain.model.PreparedMedia
import com.onthecrow.wallper.editor.media.MediaInspector
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

internal class PrepareMediaUseCaseImpl @Inject constructor(
    private val mediaInspector: MediaInspector,
    private val mediaStorage: MediaStorage,
    private val dispatchersProvider: DispatchersProvider,
) : PrepareMediaUseCase {

    override suspend fun invoke(uri: String, slot: Int): Result<PreparedMedia> = withContext(dispatchersProvider.io) {
        runCatching {
            val type = if (mediaInspector.isVideo(uri)) MediaType.VIDEO else MediaType.IMAGE
            val thumbnail = mediaStorage.scratch(slot).thumbnail
            if (type == MediaType.VIDEO) {
                mediaInspector.writeVideoThumbnail(uri, thumbnail)
            }
            val path = checkNotNull(mediaStorage.copyToTemp(uri, slot)) { "Can't read $uri" }
            PreparedMedia(
                path = path,
                type = type,
                mediaInfo = mediaInspector.readMediaInfo(path, type),
                slot = slot,
                // A picture is its own; a video's first frame, where one could be written.
                thumbnailPath = if (type == MediaType.VIDEO) thumbnail.takeIf { it.length() > 0 }?.absolutePath else path,
            )
        }.onSuccess { media ->
            Timber.i("Media %d is a %s: %s", slot, media.type, media.mediaInfo)
        }.onFailure { error ->
            Timber.e(error, "The media can't be opened")
            // Whatever of it was written: it never reaches the editor.
            mediaStorage.clearTemp(slot)
        }
    }
}
