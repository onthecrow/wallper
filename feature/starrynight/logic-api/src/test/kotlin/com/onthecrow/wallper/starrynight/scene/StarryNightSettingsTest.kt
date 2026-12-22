package com.onthecrow.wallper.starrynight.scene

import kotlin.test.Test
import kotlin.test.assertEquals

class StarryNightSettingsTest {

    @Test
    fun `only what differs from the defaults is stored`() {
        assertEquals("{}", StarryNightSettings().encode())
        assertEquals("""{"lastPagePlace":0.6}""", StarryNightSettings(lastPagePlace = 0.6f).encode())
    }

    @Test
    fun `what was stored is read back exactly`() {
        val settings = StarryNightSettings(stillPlace = 0.3337f, firstPagePlace = 0.1805f, lastPagePlace = 0.8195f)
        assertEquals(settings, StarryNightSettings.decode(settings.encode()))
    }

    @Test
    fun `an unknown key is passed over and broken text gives the defaults`() {
        assertEquals(StarryNightSettings(stillPlace = 0.5f), StarryNightSettings.decode("""{"stillPlace":0.5,"zoom":2}"""))
        assertEquals(StarryNightSettings(), StarryNightSettings.decode("not json"))
    }

    @Test
    fun `every frame has a place of its own`() {
        var settings = StarryNightSettings()
        PaintingFrame.entries.forEachIndexed { at, frame -> settings = settings.with(frame, at / 10f) }
        PaintingFrame.entries.forEachIndexed { at, frame -> assertEquals(at / 10f, settings.place(frame)) }
    }
}
