package com.onthecrow.wallper.wallpapers.catalog

import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** How much a download may still write: a seam for the tests. */
internal fun interface CatalogSpace {
    /** Bytes that can be had on the volume of [dir], counting the cached data the system would clear for them. */
    fun allocatableBytes(dir: File): Long
}

internal class StorageCatalogSpace @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CatalogSpace {

    override fun allocatableBytes(dir: File): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val storage = context.getSystemService(StorageManager::class.java)
                return storage.getAllocatableBytes(storage.getUuidForPath(dir))
            } catch (_: IOException) {
                // As before Android 8: what is free now.
            }
        }
        @Suppress("UsableSpace")
        return dir.usableSpace
    }
}
