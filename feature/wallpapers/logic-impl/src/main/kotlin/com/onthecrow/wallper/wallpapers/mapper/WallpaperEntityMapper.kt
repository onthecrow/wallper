package com.onthecrow.wallper.wallpapers.mapper

import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.engine.withSeriesTint
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.core.model.TransitionEffect
import com.onthecrow.wallper.wallpapers.data.database.WallpaperEntity
import com.onthecrow.wallper.wallpapers.data.database.WallpaperGroupItemEntity
import com.onthecrow.wallper.wallpapers.data.database.turnedCrop
import com.onthecrow.wallper.wallpapers.domain.model.NewWallpaper
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper

/**
 * The rows as wallpapers, each group with its members in order ([groupItems] in the order of the query).
 * Members that aren't wallpapers of this version are left out of their groups.
 */
internal fun List<WallpaperEntity>.toDomain(groupItems: List<WallpaperGroupItemEntity>): List<Wallpaper> {
    val singles = mapNotNull { it.toDomain() }.associateBy { it.id }
    val membersByGroup = groupItems.groupBy({ it.groupId }, { it.wallpaperId })
    return mapNotNull { entity ->
        if (entity.isGroup) {
            entity.toGroup(membersByGroup[entity.id].orEmpty().mapNotNull(singles::get))
        } else {
            singles[entity.id]
        }
    }
}

/** A group (a series) rather than one wallpaper. */
internal val WallpaperEntity.isGroup: Boolean get() = slideDurationMs != null

/** The group this row is, with its [members]. */
internal fun WallpaperEntity.toGroup(members: List<Wallpaper>) = Wallpaper.Group(
    id = id,
    members = members,
    slideDuration = SlideDuration(checkNotNull(slideDurationMs) { "Wallpaper $id isn't a group" }),
    isActive = isActive,
    transition = SlideTransition(
        effect = TransitionEffect.fromKey(transition),
        durationMs = transitionMs?.let(SlideTransition::duration) ?: SlideTransition.DEFAULT_DURATION_MS,
    ),
    shuffle = shuffle,
    tint = tint?.let(::Tint),
)

/**
 * One wallpaper. Null for a group, which needs its members ([toGroup]), a built-in this app version doesn't
 * know, or a row without media: such rows are skipped.
 */
internal fun WallpaperEntity.toDomain(): Wallpaper? = when {
    isGroup -> null
    builtIn != null -> BuiltInWallpaper.fromKey(builtIn)?.let { wallpaper ->
        Wallpaper.BuiltIn(id = id, wallpaper = wallpaper, isActive = isActive)
    }
    // Rows from before v4 keep the original too, but a processed video is final.
    processedPath != null -> Wallpaper.ProcessedVideo(
        id = id,
        path = processedPath,
        thumbnailPath = thumbnailPath,
        isActive = isActive,
        tint = tint?.let(::Tint),
        isTintInFrames = tintInFrames,
        // Zeros before v9: all of the export.
        frameWidth = mediaWidth,
        frameHeight = mediaHeight,
        crop = CropRect(cropLeft, cropTop, cropRight, cropBottom, cropRotation).takeIf { it.width > 0 && it.height > 0 },
        turnedCrop = turnedCrop,
        catalogId = remoteId,
    )
    originalPath != null -> Wallpaper.Media(
        id = id,
        type = type,
        originalPath = originalPath,
        thumbnailPath = thumbnailPath,
        crop = CropRect(cropLeft, cropTop, cropRight, cropBottom, cropRotation),
        clip = ClipRange(clipStartMs, clipEndMs),
        mediaInfo = MediaInfo(mediaWidth, mediaHeight, mediaRotation, mediaDurationMs),
        isActive = isActive,
        tint = tint?.let(::Tint),
        turnedCrop = turnedCrop,
        catalogId = remoteId,
    )
    else -> null
}

/** A new row, or with [id] the new version of one. */
internal fun NewWallpaper.toEntity(id: Int = 0, isActive: Boolean = false) = when (this) {
    is NewWallpaper.Media -> WallpaperEntity(
        id = id,
        type = type,
        originalPath = originalPath,
        processedPath = null,
        thumbnailPath = thumbnailPath,
        cropLeft = crop.left,
        cropTop = crop.top,
        cropRight = crop.right,
        cropBottom = crop.bottom,
        cropRotation = crop.rotation,
        clipStartMs = clip.startMs,
        clipEndMs = clip.endMs,
        mediaWidth = mediaInfo.width,
        mediaHeight = mediaInfo.height,
        mediaRotation = mediaInfo.rotation,
        mediaDurationMs = mediaInfo.durationMs,
        isActive = isActive,
        tint = tint?.argb,
        turnedCropLeft = turnedCrop?.left,
        turnedCropTop = turnedCrop?.top,
        turnedCropRight = turnedCrop?.right,
        turnedCropBottom = turnedCrop?.bottom,
        turnedCropRotation = turnedCrop?.rotation,
        remoteId = catalogId,
    )
    is NewWallpaper.ProcessedVideo -> WallpaperEntity(
        id = id,
        type = MediaType.VIDEO,
        originalPath = null,
        processedPath = path,
        thumbnailPath = thumbnailPath,
        // The export's size and its windows in it; zeros for all of it.
        cropLeft = crop?.left ?: 0,
        cropTop = crop?.top ?: 0,
        cropRight = crop?.right ?: 0,
        cropBottom = crop?.bottom ?: 0,
        cropRotation = crop?.rotation ?: 0f,
        clipStartMs = 0,
        clipEndMs = 0,
        mediaWidth = frameWidth,
        mediaHeight = frameHeight,
        mediaRotation = 0,
        mediaDurationMs = 0,
        isActive = isActive,
        tint = tint?.argb,
        turnedCropLeft = turnedCrop?.left,
        turnedCropTop = turnedCrop?.top,
        turnedCropRight = turnedCrop?.right,
        turnedCropBottom = turnedCrop?.bottom,
        turnedCropRotation = turnedCrop?.rotation,
    )
}

/** A group's wallpaper is a series of its members; a group in a group (there is none) would be left out. */
internal fun Wallpaper.toSpec(): WallpaperSpec = when (this) {
    is Wallpaper.Media -> WallpaperSpec.Media(
        type = type,
        sourcePath = originalPath,
        thumbnailPath = thumbnailPath,
        crop = crop,
        clip = clip,
        mediaInfo = mediaInfo,
        tint = tint,
        turnedCrop = turnedCrop,
    )
    is Wallpaper.ProcessedVideo -> WallpaperSpec.ProcessedVideo(
        path = path,
        thumbnailPath = thumbnailPath,
        tint = tint,
        isTintInFrames = isTintInFrames,
        frameWidth = frameWidth,
        frameHeight = frameHeight,
        crop = crop,
        turnedCrop = turnedCrop,
    )
    is Wallpaper.BuiltIn -> WallpaperSpec.BuiltIn(wallpaper)
    is Wallpaper.Group -> WallpaperSpec.Series(
        slides = members.filterNot { it is Wallpaper.Group }.map { it.toSpec().withSeriesTint(tint) },
        slideDuration = slideDuration,
        transition = transition,
        shuffle = shuffle,
    )
}

/**
 * A group's row: what it shows is in its items; the media columns hold placeholders, like a built-in's. No
 * transition is stored as NULLs. Its `tint` is the series' own, which its members show through.
 */
internal fun groupEntity(
    id: Int = 0,
    slideDuration: SlideDuration,
    transition: SlideTransition = SlideTransition.NONE,
    isActive: Boolean = false,
    shuffle: Boolean = false,
    tint: Tint? = null,
) = WallpaperEntity(
    id = id,
    type = MediaType.VIDEO,
    originalPath = null,
    processedPath = null,
    thumbnailPath = "",
    cropLeft = 0,
    cropTop = 0,
    cropRight = 0,
    cropBottom = 0,
    clipStartMs = 0,
    clipEndMs = 0,
    mediaWidth = 0,
    mediaHeight = 0,
    mediaRotation = 0,
    mediaDurationMs = 0,
    isActive = isActive,
    slideDurationMs = slideDuration.ms,
    transition = transition.effect.takeUnless { transition.isNone }?.key,
    transitionMs = transition.durationMs.takeUnless { transition.isNone },
    shuffle = shuffle,
    tint = tint?.argb,
)
