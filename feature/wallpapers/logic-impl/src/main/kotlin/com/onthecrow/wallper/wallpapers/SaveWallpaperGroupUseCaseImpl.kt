package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.wallpapers.data.WallpapersRepository
import com.onthecrow.wallper.wallpapers.domain.ActivateWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.SaveWallpaperGroupUseCase
import com.onthecrow.wallper.wallpapers.mapper.isGroup
import javax.inject.Inject
import timber.log.Timber

internal class SaveWallpaperGroupUseCaseImpl @Inject constructor(
    private val wallpapersRepository: WallpapersRepository,
    private val activateWallpaperUseCase: ActivateWallpaperUseCase,
    private val appSettings: AppSettingsSource,
) : SaveWallpaperGroupUseCase {
    override suspend fun invoke(
        id: Int?,
        memberIds: List<Int>,
        slideDuration: SlideDuration,
        transition: SlideTransition,
        shuffle: Boolean,
        tint: Tint?,
    ): Int {
        require(memberIds.isNotEmpty()) { "A group needs members" }
        if (id == null) {
            val newId = wallpapersRepository.insertGroup(memberIds, slideDuration, transition, shuffle, tint)
            Timber.i("Series %d is new: %s, each for %s, %s, shuffle=%b, %s", newId, memberIds, slideDuration, transition, shuffle, tint)
            // Like a new wallpaper from the editor.
            if (appSettings.settings.value.activateNewWallpapers) activateWallpaperUseCase(newId)
            return newId
        }
        val old = checkNotNull(wallpapersRepository.get(id)) { "No wallpaper $id" }
        check(old.isGroup) { "Wallpaper $id isn't a group" }
        wallpapersRepository.updateGroup(id, memberIds, slideDuration, transition, isActive = old.isActive, shuffle = shuffle, tint = tint)
        Timber.i("Series %d is edited: %s, each for %s, %s, shuffle=%b, %s", id, memberIds, slideDuration, transition, shuffle, tint)
        return id
    }
}
