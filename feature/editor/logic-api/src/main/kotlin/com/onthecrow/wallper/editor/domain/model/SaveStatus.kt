package com.onthecrow.wallper.editor.domain.model

/** How a save of several wallpapers goes; see `SaveWallpapersUseCase`. */
sealed interface SaveStatus {
    /** The export of draft [id] under way: the [index]th of [total] exports, from 1. */
    data class Exporting(val id: Int, val index: Int, val total: Int, val status: ExportStatus.InProgress) : SaveStatus

    /** Draft [id]'s export is in scratch storage: a save started again needn't make it again. */
    data class Exported(val id: Int) : SaveStatus

    /** Draft [id] is a wallpaper now, [wallpaperId]. */
    data class Saved(val id: Int, val wallpaperId: Int) : SaveStatus

    /** Draft [id] couldn't be exported or saved; the save stops there. */
    data class Failed(val id: Int, val error: Throwable) : SaveStatus

    /** Every draft is a wallpaper. */
    data object Done : SaveStatus
}
