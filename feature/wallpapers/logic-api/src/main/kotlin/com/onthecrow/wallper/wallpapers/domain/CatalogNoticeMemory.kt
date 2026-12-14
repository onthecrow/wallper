package com.onthecrow.wallper.wallpapers.domain

/** Whether a catalog video still asks before it downloads: until the user says not to ask again. */
interface CatalogNoticeMemory {

    suspend fun isDue(): Boolean

    /** «Don't show again». */
    fun dismiss()
}
