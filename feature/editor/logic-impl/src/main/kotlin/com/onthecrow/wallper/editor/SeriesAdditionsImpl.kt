package com.onthecrow.wallper.editor

import com.onthecrow.wallper.editor.domain.SeriesAdditions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class SeriesAdditionsImpl @Inject constructor() : SeriesAdditions {

    /** Room for a whole editor's wallpapers saved at once: none is dropped while the listener is busy. */
    private val ids = MutableSharedFlow<Int>(extraBufferCapacity = BUFFER)

    override val added: Flow<Int> = ids

    override fun publish(wallpaperId: Int) {
        ids.tryEmit(wallpaperId)
    }

    private companion object {
        const val BUFFER = 256
    }
}
