package com.onthecrow.wallper.starrynight.data

import kotlinx.serialization.Serializable

/** The sizes of everything in the painting's data, and places on it in heights of the painting (`painting.json`). */
@Serializable
internal data class PaintingInfo(
    /** The painting's width: its height is 1. */
    val aspect: Float,
    val pictureWidth: Int,
    val pictureHeight: Int,
    val pictureLevels: Int,
    val maskWidth: Int,
    val maskHeight: Int,
    val glowWidth: Int,
    val glowHeight: Int,
    val bristlesWidth: Int,
    val bristlesHeight: Int,
    val strokes: Int,
    /** The strokes before the ground's: the sky's, the stars' and the moon's. */
    val skyStrokes: Int,
    val moon: Moon,
    val cypress: Cypress,
) {
    /** Of a level of the painted pictures, in blocks of 4 x 4 pixels, 8 bytes each. */
    fun levelBytes(level: Int): Int =
        (maxOf(1, pictureWidth shr level) + 3) / 4 * ((maxOf(1, pictureHeight shr level) + 3) / 4) * 8

    /** Of a painted picture with all its levels. */
    val pictureBytes: Int get() = (0 until pictureLevels).sumOf(::levelBytes)

    @Serializable
    data class Moon(val x: Float, val y: Float, val radius: Float)

    @Serializable
    data class Cypress(val x: Float, val halfWidth: Float, val top: Float, val base: Float)
}

/** What of the painting is pixels: a texture each. */
internal enum class PaintingTexture {
    /** The sky, painted on under what stands in front of it: ETC2 RGB8, every level from the largest. */
    SKY,

    /** The ground, the cypress included, painted on beyond its edges: like [SKY]. */
    GROUND,

    /** Two bytes a pixel: how much the ground covers the sky, how much it is a lit window. */
    MASKS,

    /** Two bytes a pixel: which star is the nearest, how much of its halo is there. */
    GLOW,

    /** One byte a pixel: the streaks a brush leaves. */
    BRISTLES,
}

/**
 * A piece of the painting taken apart, on its way to the GPU ([PaintingLoader.load]). All of it is about 30 MB,
 * more than some phones let an app have beside the rest; a piece is 8 MB at most, and is let go of before the
 * next one is read.
 */
internal sealed interface PaintingPart {

    /**
     * The first piece: what the others need to be placed, and the strokes.
     *
     * @param values the strokes' lines, [Strokes.POINTS] points of x and y each, as the shader reads them
     * ([Strokes.place]), in whole rows of [Strokes.IN_ROW] strokes: the last row's rest is empty.
     */
    class Lines(val info: PaintingInfo, val strokes: Strokes, val values: ShortArray) : PaintingPart

    class Pixels(val texture: PaintingTexture, val bytes: ByteArray) : PaintingPart
}
