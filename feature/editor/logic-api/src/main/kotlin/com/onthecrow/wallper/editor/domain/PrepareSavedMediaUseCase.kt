package com.onthecrow.wallper.editor.domain

import com.onthecrow.wallper.editor.domain.model.PreparedMedia

/**
 * Opens the original of saved wallpaper [wallpaperId] for editing, with its crop and trim. The original is
 * edited where it is, without a copy. Fails for a wallpaper that keeps no original. The editor may have several
 * open at once: [slot] is where this one's export goes, should it be optimised.
 */
interface PrepareSavedMediaUseCase {
    suspend operator fun invoke(wallpaperId: Int, slot: Int = 0): Result<PreparedMedia>
}
