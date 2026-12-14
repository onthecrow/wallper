package com.onthecrow.wallper.wallpapers.domain

import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import kotlinx.coroutines.flow.Flow

/** The user's wallpapers in the order they were added, then the built-ins, then the catalog's downloaded videos. */
interface ObserveWallpapersUseCase {
    operator fun invoke(): Flow<List<Wallpaper>>
}
