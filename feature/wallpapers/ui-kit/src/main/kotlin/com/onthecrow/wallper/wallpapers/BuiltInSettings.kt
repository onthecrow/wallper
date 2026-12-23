package com.onthecrow.wallper.wallpapers

import com.onthecrow.wallper.blackhole.BlackHoleSettingsDestination
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.starrynight.StarryNightSettingsDestination

/** Where a built-in's pencil goes: its settings, from the main list and from a series' member row alike. */
fun BuiltInWallpaper.settingsDestination(): Destination = when (this) {
    BuiltInWallpaper.BLACK_HOLE -> BlackHoleSettingsDestination
    BuiltInWallpaper.STARRY_NIGHT -> StarryNightSettingsDestination
}
