package com.onthecrow.wallper.editor.domain

import com.onthecrow.wallper.editor.domain.model.PreparedMedia

/**
 * Copies the picked media into scratch storage, makes its thumbnail and reads its size and rotation. The editor
 * may have several open at once, each in a [slot] of its own; it clears the scratch storage itself before the
 * first ([DiscardPreparedMediaUseCase]).
 */
interface PrepareMediaUseCase {
    suspend operator fun invoke(uri: String, slot: Int): Result<PreparedMedia>
}
