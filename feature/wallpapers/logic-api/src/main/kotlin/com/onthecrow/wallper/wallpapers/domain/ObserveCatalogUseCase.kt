package com.onthecrow.wallper.wallpapers.domain

import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry
import kotlinx.coroutines.flow.Flow

/**
 * The catalog's videos this device can play, in the catalog's order, downloaded or not; their previews as they
 * arrive (each is downloaded once and kept) and their downloads. A video whose preview the server no longer has is
 * taken for gone from it and left out.
 *
 * Null while there is no catalog to go by: not loaded yet, or not one (a broken value is never taken for an empty
 * catalog, which would remove everything). Only a catalog removes: the previews and unfinished downloads of
 * videos no longer in it go.
 */
interface ObserveCatalogUseCase {
    operator fun invoke(): Flow<List<CatalogEntry>?>
}
