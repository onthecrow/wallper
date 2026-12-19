package com.onthecrow.wallper.wallpapers.domain.model

import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.Tint

/** A row of the wallpapers list; any of them can be the active one. */
sealed interface Wallpaper {
    val id: Int
    val isActive: Boolean

    /**
     * The user's media as it was picked: cropped and trimmed while it plays. The original is kept, so it can
     * be edited again. [crop] is for the screen the way it was made, [turnedCrop] for the screen turned, null
     * to derive it ([com.onthecrow.wallper.core.model.Framing]).
     */
    data class Media(
        override val id: Int,
        val type: MediaType,
        val originalPath: String,
        val thumbnailPath: String,
        val crop: CropRect,
        val clip: ClipRange,
        val mediaInfo: MediaInfo,
        override val isActive: Boolean,
        /** What it is seen through while it is drawn, and its picture wherever that is shown; null for none. */
        val tint: Tint? = null,
        val turnedCrop: CropRect? = null,
        /** [CatalogWallpaper.id] of the catalog video it was downloaded from; null for the user's own media. */
        val catalogId: String? = null,
    ) : Wallpaper

    /**
     * A video the editor exported already cropped and trimmed ("additional processing"): it plays as is.
     * Nothing else is kept, so it can't be edited, only deleted.
     *
     * The export is [frameWidth] x [frameHeight] and holds a window for each way the screen can be turned:
     * [crop] for the way it was made, [turnedCrop] for the other (null to derive it). Exports from before
     * schema v9 have none of these: all of the export is shown.
     */
    data class ProcessedVideo(
        override val id: Int,
        val path: String,
        val thumbnailPath: String,
        override val isActive: Boolean,
        /**
         * The tint it is seen through, like an original's. An export from before schema v11 has it in its
         * frames ([isTintInFrames]), where it isn't drawn again; the thumbnail is always the frame without it.
         */
        val tint: Tint? = null,
        val frameWidth: Int = 0,
        val frameHeight: Int = 0,
        val crop: CropRect? = null,
        val turnedCrop: CropRect? = null,
        /** Optimised from a catalog video ([Media.catalogId]); null for the user's own media. */
        val catalogId: String? = null,
        /** The export is from before schema v11 and has the [tint] in its frames. */
        val isTintInFrames: Boolean = false,
    ) : Wallpaper

    /** Ships with the app: it has settings instead of media and can't be deleted. */
    data class BuiltIn(
        override val id: Int,
        val wallpaper: BuiltInWallpaper,
        override val isActive: Boolean,
    ) : Wallpaper

    /**
     * A series of other wallpapers, never of groups: each of [members], in their order, shows for
     * [slideDuration], the next one coming in through [transition]; with [shuffle] in a random order instead,
     * each once before any shows again. Deleting it leaves them; a member deleted so that fewer than
     * [MIN_MEMBERS] are left deletes it.
     */
    data class Group(
        override val id: Int,
        val members: List<Wallpaper>,
        val slideDuration: SlideDuration,
        override val isActive: Boolean,
        val transition: SlideTransition = SlideTransition.NONE,
        val shuffle: Boolean = false,
        /**
         * The series' own tint: while it has one, every member shows through it in place of the member's own,
         * which the member keeps on its own. Built-ins aren't tinted.
         */
        val tint: Tint? = null,
    ) : Wallpaper {
        companion object {
            /** A series of one wallpaper would be that wallpaper. */
            const val MIN_MEMBERS = 2
        }
    }
}
