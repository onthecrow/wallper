package com.onthecrow.wallper.editor.export

import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.editor.domain.model.ExportStatus
import kotlinx.coroutines.flow.Flow

/**
 * Crops and trims a video into a new file. Its tint, if any, isn't in the frames: the wallpaper is seen through
 * it each time it is shown, like an original. Completes after [ExportStatus.Success] or [ExportStatus.Error].
 */
internal interface VideoExporter {
    fun export(inputPath: String, outputPath: String, crop: CropRect, clip: ClipRange): Flow<ExportStatus>

    /** Whether an encoder here takes frames of [width] x [height]; an export that it doesn't falls back to less. */
    fun canEncode(width: Int, height: Int): Boolean = true
}
