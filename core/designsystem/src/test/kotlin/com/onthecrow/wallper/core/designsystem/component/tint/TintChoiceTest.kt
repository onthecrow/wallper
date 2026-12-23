package com.onthecrow.wallper.core.designsystem.component.tint

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.model.Tint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TintChoiceTest {

    @Test
    fun `a wallpaper gets the colour only while the tint is on and is any`() {
        assertNull(TintChoice().tint)
        assertEquals(Tint(TintChoice.DEFAULT_COLOR.toArgb()), TintChoice(isOn = true).tint)
        assertNull(TintChoice(isOn = true, color = HsvColor(120f, 1f, 1f, alpha = 0f)).tint)
    }

    @Test
    fun `a saved tint opens switched on, exactly as it was`() {
        val tint = Tint(0x66123456)
        assertEquals(tint, TintChoice.of(tint).tint)
        assertEquals(TintChoice(), TintChoice.of(null))
    }
}
