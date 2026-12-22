package com.onthecrow.wallper.starrynight.source

import com.onthecrow.wallper.starrynight.scene.StarryNightSettings
import kotlinx.coroutines.flow.StateFlow

/** The user settings of the painting, stored in device-protected storage; one instance per process. */
interface StarryNightSettingsSource {
    val settings: StateFlow<StarryNightSettings>
    fun update(settings: StarryNightSettings)
}
