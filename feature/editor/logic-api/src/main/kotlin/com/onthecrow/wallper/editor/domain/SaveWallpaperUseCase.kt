package com.onthecrow.wallper.editor.domain

import com.onthecrow.wallper.editor.domain.model.SaveStatus
import com.onthecrow.wallper.editor.domain.model.WallpaperDraft
import kotlinx.coroutines.flow.Flow

/**
 * Saves what the editor made of its media ([WallpaperDraft]): new wallpapers, or the new version of the one it
 * edits. The last new one becomes the active wallpaper if the user wants it so
 * (`AppSettings.activateNewWallpapers`), unless they are made for a series ([activate] false): the series is
 * what the user is making, and it becomes the active one when it is saved.
 *
 * Without [WallpaperDraft.process] the original is kept and the wallpaper crops and trims it while it plays.
 * With it a video is exported cropped and trimmed, and only the export is kept: the wallpaper can't be edited
 * again. The framing has a crop for each way the screen can be turned; an export holds both, or, where no
 * encoder takes that size, the crop alone. A tint is saved beside either and drawn each time the wallpaper is
 * shown: an export's frames are left without it.
 *
 * It goes in two steps, so that a save that is stopped leaves nothing. First every export is made, one at a
 * time, into scratch storage: until the last is done, cancelling the flow saves no wallpaper at all. Then the
 * drafts become wallpapers one after another, their files moved to permanent storage only then, and that runs
 * to its end whatever happens to the flow. The flow ends with [SaveStatus.Done], or with [SaveStatus.Failed]
 * at the first draft that can't be exported or saved: drafts reported [SaveStatus.Saved] before it are
 * wallpapers, the others aren't. The scratch files stay until [DiscardPreparedMediaUseCase].
 *
 * @param exported the drafts whose exports an earlier, failed run of the same save left in scratch storage
 *   ([SaveStatus.Exported]): they aren't made again.
 */
interface SaveWallpaperUseCase {
    operator fun invoke(
        drafts: List<WallpaperDraft>,
        exported: Set<Int> = emptySet(),
        activate: Boolean = true,
    ): Flow<SaveStatus>
}
