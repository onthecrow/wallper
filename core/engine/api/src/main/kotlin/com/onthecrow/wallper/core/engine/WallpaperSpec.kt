package com.onthecrow.wallper.core.engine

import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.Tint

/** Everything the live wallpaper needs to render the active wallpaper. All paths are in device-protected storage. */
sealed interface WallpaperSpec {

    /**
     * The user's media as it was picked, cropped on the GPU and trimmed while it plays: [crop] for the screen
     * the way it was made, [turnedCrop] for the screen turned, null to derive it ([Framing]).
     */
    data class Media(
        val type: MediaType,
        val sourcePath: String,
        val thumbnailPath: String,
        val crop: CropRect,
        val clip: ClipRange,
        val mediaInfo: MediaInfo,
        /** What the renderer shows every frame through; null for none. */
        val tint: Tint? = null,
        val turnedCrop: CropRect? = null,
        /** Whether its window moves with the launcher's pages; an optimised video's doesn't. */
        val pansWithPages: Boolean = true,
    ) : WallpaperSpec {
        val framing: Framing get() = Framing(crop, turnedCrop)
    }

    /**
     * A video the editor already cropped and trimmed: played as is, through GL, seen through its [tint] like
     * an original. An export from before 3.2 has the tint in its frames already ([isTintInFrames]): there it
     * is never drawn, and is here for the system's colours, which come from the thumbnail, the frame before
     * it.
     *
     * The export is [frameWidth] x [frameHeight] (0 when unknown: all of it is shown) and holds a window for
     * each way the screen can be turned: [crop] for the way it was made, [turnedCrop] for the other, in its
     * pixels; null shows all of it, or derives the turned one ([Framing]). Exports from before 2.2 hold one
     * crop only, all of the frame.
     */
    data class ProcessedVideo(
        val path: String,
        val thumbnailPath: String,
        val tint: Tint? = null,
        val frameWidth: Int = 0,
        val frameHeight: Int = 0,
        val crop: CropRect? = null,
        val turnedCrop: CropRect? = null,
        val isTintInFrames: Boolean = false,
    ) : WallpaperSpec

    /** A wallpaper rendered by the app itself. */
    data class BuiltIn(val wallpaper: BuiltInWallpaper) : WallpaperSpec

    /**
     * The user's group: [slides] in turn, each for [slideDuration], the next one coming in through
     * [transition] where the slides share a GL thread (it cuts elsewhere); with [shuffle] in a random order,
     * each once before any shows again. A slide is never a series itself. A series' own tint is in its slides
     * already ([withSeriesTint]).
     * The system's colours follow the first slide only: on Android 12+ each change re-themes the launcher and
     * apps.
     */
    data class Series(
        val slides: List<WallpaperSpec>,
        val slideDuration: SlideDuration,
        val transition: SlideTransition = SlideTransition.NONE,
        val shuffle: Boolean = false,
    ) : WallpaperSpec
}

/**
 * The slide as a series with a tint of its own shows it: seen through the series' [tint] in place of its own,
 * which it keeps everywhere else. Without one the slide is as it is. A built-in isn't tinted. An old export
 * with its tint in the frames can't give that up: the series' comes over it.
 */
fun WallpaperSpec.withSeriesTint(tint: Tint?): WallpaperSpec = when {
    tint == null -> this
    this is WallpaperSpec.Media -> copy(tint = tint)
    this is WallpaperSpec.ProcessedVideo -> copy(tint = tint, isTintInFrames = false)
    else -> this
}
