package com.onthecrow.wallper.wallpapers

import android.content.Context
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.player.VideoDecoders
import com.onthecrow.wallper.wallpapers.catalog.CatalogDownloads
import com.onthecrow.wallper.wallpapers.catalog.CatalogFiles
import com.onthecrow.wallper.wallpapers.catalog.catalogEntries
import com.onthecrow.wallper.wallpapers.catalog.downloadsKept
import com.onthecrow.wallper.wallpapers.catalog.CatalogPreviews
import com.onthecrow.wallper.wallpapers.catalog.parseCatalog
import com.onthecrow.wallper.wallpapers.domain.CatalogSource
import com.onthecrow.wallper.wallpapers.domain.ObserveCatalogUseCase
import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

internal class ObserveCatalogUseCaseImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val catalogSource: CatalogSource,
    private val previews: CatalogPreviews,
    private val downloads: CatalogDownloads,
    private val files: CatalogFiles,
    private val dispatchersProvider: DispatchersProvider,
) : ObserveCatalogUseCase {

    /** The decoders' answers by format: asking them takes a while, and they don't change. */
    private val playable = ConcurrentHashMap<List<Any>, Boolean>()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun invoke(): Flow<List<CatalogEntry>?> = catalogSource.catalog()
        .map { text -> text?.let(::parseCatalog)?.filter { it.isPlayable() } }
        .distinctUntilChanged()
        .flatMapLatest { wallpapers ->
            if (wallpapers == null) {
                flowOf(null)
            } else {
                combine(previews.previews(wallpapers), downloads.observe()) { previewFiles, states ->
                    files.retainDownloads(downloadsKept(wallpapers, states))
                    catalogEntries(wallpapers, previewFiles, states)
                }
            }
        }
        .flowOn(dispatchersProvider.io)

    private fun CatalogWallpaper.isPlayable(): Boolean = playable.getOrPut(listOf(codecs, width, height, frameRate)) {
        VideoDecoders.canPlay(context, codecs, width, height, frameRate)
    }
}
