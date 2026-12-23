package com.onthecrow.wallper.starrynight.scene

import kotlin.test.Test
import kotlin.test.assertEquals

class StarryNightSettingsTest {

    @Test
    fun `only what differs from the defaults is stored`() {
        assertEquals("{}", StarryNightSettings().encode())
        assertEquals("""{"firstPage":{"x":0.6}}""", StarryNightSettings(firstPage = PaintingCrop(x = 0.6f)).encode())
        assertEquals(
            """{"speedups":{"slidesPainted":false}}""",
            StarryNightSettings(speedups = PaintingSpeedups(slidesPainted = false)).encode(),
        )
        assertEquals("{\"tintArgb\":1275068416}", StarryNightSettings(tintArgb = 0x4C000000).encode())
    }

    @Test
    fun `what was stored is read back exactly`() {
        val settings = StarryNightSettings(
            firstPage = PaintingCrop(0.3337f, 0.2f, 1.7f, -33.3f),
            lastPage = PaintingCrop(0.8195f, rotation = 90f),
            still = PaintingCrop(0.1805f),
            speedups = PaintingSpeedups(skipsUnseen = false, usesFlowTable = false),
            tintArgb = 0xCC123456.toInt(),
        )
        assertEquals(settings, StarryNightSettings.decode(settings.encode()))
    }

    @Test
    fun `the places chosen before there was a zoom are kept`() {
        assertEquals(
            StarryNightSettings(still = PaintingCrop(x = 0.5f), lastPage = PaintingCrop(x = 0.7f)),
            StarryNightSettings.decode("""{"stillPlace":0.5,"lastPagePlace":0.7}"""),
        )
        // Not over what was chosen since.
        assertEquals(
            StarryNightSettings(still = PaintingCrop(x = 0.2f, zoom = 2f)),
            StarryNightSettings.decode("""{"stillPlace":0.5,"still":{"x":0.2,"zoom":2}}"""),
        )
    }

    @Test
    fun `an unknown key is passed over and broken text gives the defaults`() {
        assertEquals(StarryNightSettings(firstPage = PaintingCrop(x = 0.5f)), StarryNightSettings.decode("""{"firstPage":{"x":0.5},"look":"REPAINTED"}"""))
        for (broken in listOf("not json", "[]", "", """{"firstPage":3}""", """{"stillPlace":"left"}""")) {
            assertEquals(StarryNightSettings(), StarryNightSettings.decode(broken), broken)
        }
    }

    @Test
    fun `only what everyone needs to choose has a crop from the start`() {
        val defaults = StarryNightSettings()
        assertEquals(listOf(PaintingCrop(), null, null), PaintingFrame.entries.map(defaults::crop))
    }

    @Test
    fun `every frame has a crop of its own`() {
        var settings = StarryNightSettings()
        PaintingFrame.entries.forEachIndexed { at, frame -> settings = settings.with(frame, PaintingCrop(at / 10f)) }
        PaintingFrame.entries.forEachIndexed { at, frame -> assertEquals(PaintingCrop(at / 10f), settings.crop(frame)) }
    }
}
