package com.onthecrow.wallper.editor

import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.storage.MediaStorage
import com.onthecrow.wallper.editor.domain.SaveWallpaperUseCase
import com.onthecrow.wallper.editor.domain.model.ExportStatus
import com.onthecrow.wallper.editor.domain.model.SaveStatus
import com.onthecrow.wallper.editor.domain.model.WallpaperDraft
import com.onthecrow.wallper.editor.export.ExportArea
import com.onthecrow.wallper.editor.export.VideoExporter
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.wallpapers.domain.ActivateWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.AddWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.UpdateWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.model.NewWallpaper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject

internal class SaveWallpaperUseCaseImpl @Inject constructor(
    private val mediaStorage: MediaStorage,
    private val videoExporter: VideoExporter,
    private val addWallpaperUseCase: AddWallpaperUseCase,
    private val updateWallpaperUseCase: UpdateWallpaperUseCase,
    private val activateWallpaperUseCase: ActivateWallpaperUseCase,
    private val appSettings: AppSettingsSource,
    private val dispatchersProvider: DispatchersProvider,
) : SaveWallpaperUseCase {

    override fun invoke(drafts: List<WallpaperDraft>, exported: Set<Int>, activate: Boolean): Flow<SaveStatus> = flow {
        // What each optimised video is exported as; the others keep their originals.
        val areas = drafts.filter { it.process && it.media.type == MediaType.VIDEO }.associate { it.id to exportArea(it) }

        // The exports first, all of them, in scratch storage: a failed or abandoned one leaves nothing elsewhere,
        // and no draft is a wallpaper yet.
        val toExport = drafts.filter { it.id in areas }
        toExport.forEachIndexed { index, draft ->
            val output = mediaStorage.scratch(draft.media.slot).processed
            if (draft.id in exported && mediaStorage.sizeOf(output.path) > 0) return@forEachIndexed
            val error = export(draft, areas.getValue(draft.id), output, index + 1, toExport.size)
            if (error != null) {
                emit(SaveStatus.Failed(draft.id, error))
                return@flow
            }
            emit(SaveStatus.Exported(draft.id))
        }

        // From here the save runs to its end, even if the editor stops waiting for it: stopped halfway, it
        // could leave a wallpaper whose files are gone.
        val statuses = withContext(NonCancellable) { saveAll(drafts, areas, activate) }
        statuses.forEach { emit(it) }
    }.flowOn(dispatchersProvider.io)

    /** Null once the export is in [output]; otherwise why it isn't. */
    private suspend fun FlowCollector<SaveStatus>.export(
        draft: WallpaperDraft,
        area: ExportArea,
        output: File,
        index: Int,
        total: Int,
    ): Throwable? {
        var error: Throwable? = null
        var done = false
        try {
            mediaStorage.delete(output.path)
            videoExporter.export(draft.media.path, output.path, area.rect, draft.clip).collect { status ->
                when (status) {
                    is ExportStatus.InProgress -> emit(SaveStatus.Exporting(draft.id, index, total, status))
                    is ExportStatus.Error -> error = status.error
                    ExportStatus.Success -> done = true
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure
        }
        if (error == null && !done) error = IllegalStateException("The export of ${draft.media.path} ended without a result")
        return error?.also { Timber.e(it, "Can't export wallpaper %d of %d", index, total) }
    }

    /**
     * Every draft a wallpaper, in order, up to the first that can't be saved. The last new one becomes the
     * active wallpaper, if the user wants new ones to and they aren't a series' ([activate]), also when a later
     * draft failed.
     */
    private suspend fun saveAll(drafts: List<WallpaperDraft>, areas: Map<Int, ExportArea>, activate: Boolean): List<SaveStatus> {
        val statuses = mutableListOf<SaveStatus>()
        var lastAdded: Int? = null
        for (draft in drafts) {
            try {
                val (wallpaperId, isNew) = save(draft, areas[draft.id])
                if (isNew) lastAdded = wallpaperId
                statuses += SaveStatus.Saved(draft.id, wallpaperId)
            } catch (error: Exception) {
                Timber.e(error, "Can't save the wallpaper")
                statuses += SaveStatus.Failed(draft.id, error)
                break
            }
        }
        if (activate && lastAdded != null && appSettings.settings.value.activateNewWallpapers) activateWallpaperUseCase(lastAdded)
        if (statuses.none { it is SaveStatus.Failed }) statuses += SaveStatus.Done
        return statuses
    }

    /**
     * Moves the files the wallpaper keeps to permanent storage, only now that it is ready, and saves it. If
     * that fails halfway, they go again: no file outlives a wallpaper that wasn't saved. Returns the
     * wallpaper's id and whether it is a new one.
     */
    private suspend fun save(draft: WallpaperDraft, export: ExportArea?): Pair<Int, Boolean> {
        val media = draft.media
        val edited = media.edited
        val persisted = mutableListOf<String>()
        try {
            // An edited wallpaper keeps its thumbnail: it is the first frame, whatever the crop and trim.
            val thumbnailPath = edited?.thumbnailPath
                ?: persistThumbnail(media.type, media.slot)?.also(persisted::add).orEmpty()
            val wallpaper = if (export != null) {
                // The export is all a processed video needs: it can't be edited again, so the original goes.
                // Its tint is kept beside it and drawn each time, as an original's. Its windows are in pixels of
                // the export as asked for: an encoder that made it smaller kept its proportions.
                NewWallpaper.ProcessedVideo(
                    path = mediaStorage.persistTempProcessed(media.slot).also(persisted::add),
                    thumbnailPath = thumbnailPath,
                    tint = draft.tint,
                    frameWidth = export.width,
                    frameHeight = export.height,
                    crop = export.framing.crop,
                    turnedCrop = export.framing.turned,
                )
            } else {
                // An edited wallpaper's original is in permanent storage already.
                val originalPath = if (edited != null) media.path else mediaStorage.persistTempMedia(media.slot).also(persisted::add)
                NewWallpaper.Media(
                    media.type, originalPath, thumbnailPath, draft.framing.crop, draft.clip, media.mediaInfo, draft.tint,
                    draft.framing.turned,
                )
            }
            return if (edited != null) {
                updateWallpaperUseCase(edited.id, wallpaper)
                edited.id to false
            } else {
                addWallpaperUseCase(wallpaper) to true
            }
        } catch (error: Throwable) {
            persisted.forEach(mediaStorage::delete)
            throw error
        }
    }

    /**
     * Both ways the screen can be turned, where an encoder takes that size; the crop alone where none does, the
     * other way then derived inside it, smaller.
     */
    private fun exportArea(draft: WallpaperDraft): ExportArea {
        val info = draft.media.mediaInfo
        val both = ExportArea.of(draft.framing, info.displayWidth, info.displayHeight)
        return if (videoExporter.canEncode(both.width, both.height)) both else ExportArea.cropOnly(draft.framing)
    }

    private fun persistThumbnail(type: MediaType, slot: Int): String? =
        if (type == MediaType.VIDEO) mediaStorage.persistTempThumbnail(slot) else null
}
