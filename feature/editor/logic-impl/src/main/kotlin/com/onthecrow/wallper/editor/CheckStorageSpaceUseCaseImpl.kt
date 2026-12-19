package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.storage.MediaStorage
import com.onthecrow.wallper.editor.domain.CheckStorageSpaceUseCase
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class CheckStorageSpaceUseCaseImpl @Inject constructor(
    private val mediaStorage: MediaStorage,
    private val dispatchersProvider: DispatchersProvider,
) : CheckStorageSpaceUseCase {

    /** A media whose size can't be known counts for nothing: it is let in, and a save that runs out of room says so. */
    override suspend fun invoke(uris: List<String>): StorageSpace = withContext(dispatchersProvider.io) {
        StorageSpace.of(mediaBytes = uris.sumOf(mediaStorage::sizeOfContent), availableBytes = mediaStorage.availableBytes())
    }
}
