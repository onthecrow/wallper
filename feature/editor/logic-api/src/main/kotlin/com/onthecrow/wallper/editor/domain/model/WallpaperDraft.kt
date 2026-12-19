package com.onthecrow.wallper.editor.domain.model

import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.core.model.Tint

/**
 * What the editor made of one [media], to be saved: its crops, the part of a video it keeps, whether only an
 * export is kept ([process], for a video) and its tint. [id] tells the drafts of one save apart.
 */
data class WallpaperDraft(
    val id: Int,
    val media: PreparedMedia,
    val framing: Framing,
    val clip: ClipRange,
    val process: Boolean,
    val tint: Tint?,
)
