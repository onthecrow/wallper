package com.onthecrow.wallper.editor.domain

/**
 * Deletes what [PrepareMediaUseCase] and the export left in scratch storage: all of it, for when an edit starts
 * and when the editor closes, or one media's, for when it leaves the editor. Blocking: it only deletes files.
 */
interface DiscardPreparedMediaUseCase {
    operator fun invoke()

    /** The scratch files of the media in [slot] only. */
    operator fun invoke(slot: Int)
}
