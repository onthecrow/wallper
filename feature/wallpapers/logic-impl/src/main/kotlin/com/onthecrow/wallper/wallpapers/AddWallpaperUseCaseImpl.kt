package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.wallpapers.data.WallpapersRepository
import com.onthecrow.wallper.wallpapers.domain.AddWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.model.NewWallpaper
import com.onthecrow.wallper.wallpapers.mapper.toEntity
import javax.inject.Inject
import timber.log.Timber

internal class AddWallpaperUseCaseImpl @Inject constructor(
    private val wallpapersRepository: WallpapersRepository,
) : AddWallpaperUseCase {
    override suspend fun invoke(wallpaper: NewWallpaper): Int =
        wallpapersRepository.insert(wallpaper.toEntity()).also { Timber.i("Wallpaper %d is new: %s", it, wallpaper) }
}
