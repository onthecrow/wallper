package com.onthecrow.wallper.catalog

import android.content.Context
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.wallpapers.domain.CatalogSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject

/**
 * A debug build has no Firebase: its catalog is `app/src/debug/assets/catalog.json`, the value Remote Config holds.
 * The file isn't in git (the server's address is in it); without it the catalog is empty.
 */
internal class AssetCatalogSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchersProvider: DispatchersProvider,
) : CatalogSource {

    override fun catalog(): Flow<String?> = flow {
        val text = try {
            context.assets.open(FILE).bufferedReader().use { it.readText() }
        } catch (error: IOException) {
            Timber.w("No %s in the debug assets: the catalog is empty", FILE)
            null
        }
        emit(text)
    }.flowOn(dispatchersProvider.io)

    private companion object {
        const val FILE = "catalog.json"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class BuildTypeCatalogModule {
    @Binds
    abstract fun bindCatalogSource(impl: AssetCatalogSource): CatalogSource
}
