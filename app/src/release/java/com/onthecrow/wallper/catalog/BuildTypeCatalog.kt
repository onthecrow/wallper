package com.onthecrow.wallper.catalog

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import com.onthecrow.wallper.wallpapers.domain.CatalogSource
import com.onthecrow.wallper.wallpapers.domain.catalogSwitchedOn
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import timber.log.Timber
import javax.inject.Inject

/**
 * The catalog is Remote Config's `wallpaper_catalog`: what was activated last time at once, then every change as
 * Remote Config pushes it (its real-time updates, while the list is collected). Nothing is polled: on connecting,
 * the SDK compares the server's version with its own and fetches a newer one itself, so a catalog published while
 * the app was away comes at the next start. Should real-time updates fail, one fetch stands in. Remote Config is
 * touched only once the list asks: it keeps its files in credential-encrypted storage, and the app starts in
 * direct boot for the wallpaper. A build without Firebase (no google-services.json) has no catalog.
 *
 * `catalog_enabled` switches it off ([catalogSwitchedOn]): published false, for everyone or for some users through a
 * condition (a percentile, an app version), the catalog is null at once, live as the switch comes. Nothing then asks
 * the server for anything: no previews, no new downloads.
 */
internal class RemoteConfigCatalogSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CatalogSource {

    override fun catalog(): Flow<String?> = callbackFlow {
        if (FirebaseApp.getApps(context).isEmpty()) {
            send(null)
            awaitClose()
            return@callbackFlow
        }
        val config = FirebaseRemoteConfig.getInstance()
        fun current(): String? =
            config.getString(KEY).takeIf { it.isNotBlank() && catalogSwitchedOn(config.getString(SWITCH_KEY)) }
        send(current())
        val updates = config.addOnConfigUpdateListener(object : ConfigUpdateListener {
            override fun onUpdate(update: ConfigUpdate) {
                if (KEY !in update.updatedKeys && SWITCH_KEY !in update.updatedKeys) return
                config.activate().addOnCompleteListener { trySend(current()) }
            }

            override fun onError(error: FirebaseRemoteConfigException) {
                Timber.w(error, "Remote Config's updates failed: one fetch instead")
                config.fetchAndActivate().addOnCompleteListener { trySend(current()) }
            }
        })
        awaitClose { updates.remove() }
    }.distinctUntilChanged()

    private companion object {
        const val KEY = "wallpaper_catalog"
        const val SWITCH_KEY = "catalog_enabled"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class BuildTypeCatalogModule {
    @Binds
    abstract fun bindCatalogSource(impl: RemoteConfigCatalogSource): CatalogSource
}
