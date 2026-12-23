package com.onthecrow.wallper.starrynight.view

import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.onthecrow.wallper.core.designsystem.component.crop.CropState
import com.onthecrow.wallper.core.model.CropGeometry
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.Placement
import com.onthecrow.wallper.starrynight.scene.PaintingCrop
import com.onthecrow.wallper.starrynight.scene.PaintingFit
import com.onthecrow.wallper.starrynight.scene.PaintingView
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The painting under the phone's frame of the crop editor, which knows a picture by its pixels: here a picture of
 * [PIXELS] a painting's height, finer than any screen shows it. It goes with the fingers by itself ([cropState]),
 * and follows what is chosen by other means ([follow]).
 */
@Stable
internal class PaintingUnderFrame(private val fit: PaintingFit, start: PaintingCrop) {

    val cropState = CropState(
        mediaSize = IntSize((PaintingFit.ASPECT * PIXELS).roundToInt(), PIXELS.roundToInt()),
        screenAspectRatio = fit.proportions,
        startCrop = toRect(start),
        maxZoom = PaintingCrop.MAX_ZOOM,
    )

    /** What the frame shows, or goes to: the fingers' last word, or what was chosen since. */
    private var target = start

    /** The fingers let go: what the frame shows once the painting covers it again. */
    fun onGestureEnd(): PaintingCrop = toCrop(cropState.crop()).also { target = it }

    /** Shows [crop], [atOnce] or on its way there; nothing where it is that already. */
    fun follow(crop: PaintingCrop, atOnce: Boolean, scope: CoroutineScope) {
        if (crop.isNear(target)) return
        target = crop
        if (atOnce) cropState.seat(toRect(crop)) else cropState.moveTo(toRect(crop), scope, tween(MOVE_MS))
    }

    /** What of the painting is on the whole [area] with the frame's opening at [screen] of it; null until it is laid out. */
    fun view(screen: Rect, area: Size): PaintingView? = cropState.placement?.let { viewOf(it, screen, area) }

    private fun toRect(crop: PaintingCrop): CropRect {
        val view = fit.view(crop)
        return CropRect(
            left = ((view.centerX - view.width / 2) * PIXELS).roundToInt(),
            top = ((view.centerY - view.height / 2) * PIXELS).roundToInt(),
            right = ((view.centerX + view.width / 2) * PIXELS).roundToInt(),
            bottom = ((view.centerY + view.height / 2) * PIXELS).roundToInt(),
            rotation = view.rotation,
        )
    }

    private fun toCrop(rect: CropRect): PaintingCrop {
        val whole = fit.view(PaintingCrop())
        val zoom = if (rect.height > rect.width) whole.height * PIXELS / rect.height else whole.width * PIXELS / rect.width
        return fit.inside(
            PaintingCrop(
                x = (rect.left + rect.right) / 2f / PIXELS / PaintingFit.ASPECT,
                y = (rect.top + rect.bottom) / 2f / PIXELS,
                zoom = if (abs(zoom - 1) < UNZOOMED) 1f else zoom,
                rotation = rect.rotation,
            ),
        )
    }

    companion object {
        private const val PIXELS = 10_000f

        /** What the pixels' rounding may leave of no zoom at all. */
        private const val UNZOOMED = 5e-4f

        /** From one end of the pages' way to the other, about as a few swipes go. */
        private const val MOVE_MS = 700

        /** The painting at [placement] from the middle of [screen], in heights of the painting. */
        fun viewOf(placement: Placement, screen: Rect, area: Size): PaintingView {
            val scale = placement.scale * PIXELS
            val (dx, dy) = CropGeometry.turn(
                (area.width / 2 - screen.center.x - placement.offsetX) / scale,
                (area.height / 2 - screen.center.y - placement.offsetY) / scale,
                -placement.rotation,
            )
            return PaintingView(
                centerX = PaintingFit.ASPECT / 2 + dx,
                centerY = 0.5f + dy,
                width = area.width / scale,
                height = area.height / scale,
                rotation = placement.rotation,
            )
        }
    }
}
