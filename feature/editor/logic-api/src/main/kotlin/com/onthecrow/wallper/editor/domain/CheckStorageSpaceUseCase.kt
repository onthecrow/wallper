package com.onthecrow.wallper.editor.domain

import com.onthecrow.wallper.editor.domain.model.StorageSpace

/**
 * Whether the phone has room for the picked media at [uris]: the editor copies each of them, and a copy becomes
 * the wallpaper. Asked before they are opened, so that a pick that can't be kept is refused before any work.
 */
interface CheckStorageSpaceUseCase {
    suspend operator fun invoke(uris: List<String>): StorageSpace
}
