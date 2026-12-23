package com.onthecrow.wallper.core.designsystem.component.tint

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.model.Tint

/**
 * A tint as a screen holds it while it is chosen: the picker keeps its [color] while the tint [isOn] or off, so
 * switching it off and on again brings the same colour back.
 */
data class TintChoice(
    val isOn: Boolean = false,
    val color: HsvColor = DEFAULT_COLOR,
) {
    /** What the wallpaper gets: nothing while it is off, or as good as off, fully transparent. */
    val tint: Tint? get() = if (isOn) Tint(color.toArgb()).orNull() else null

    companion object {
        /**
         * What the first switch gives: black at 30 %, the picture a little darker, so that icons and widgets
         * read better. Black has no hue: the picker's hue thumb starts at a blue, away from the area's thumb in
         * its corner, and that is the tone a drag up the area's right side gives first.
         */
        val DEFAULT_COLOR = HsvColor(hue = 210f, saturation = 0f, value = 0f, alpha = 0.3f)

        /** The choice that a wallpaper with [tint] opens with. */
        fun of(tint: Tint?): TintChoice =
            tint?.let { TintChoice(isOn = true, color = HsvColor.fromArgb(it.argb)) } ?: TintChoice()
    }
}
