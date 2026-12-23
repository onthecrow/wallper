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
    val fieldWidth: Int,
    val fieldHeight: Int,
    val driftWidth: Int,
    val driftHeight: Int,
    /** How many rows of [PaintingPart.Cells] come at a time; the last ones may be fewer. */
    val cellRows: Int,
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

/** What of the painting is pixels: a texture each. In the order they are read. */
internal enum class PaintingTexture {
    /**
     * The sky, painted on under what stands in front of it, and where the land hides it the village: ETC2 RGB8, every
     * level from the largest.
     */
    SKY,

    /**
     * What stands in front of the sky, like [SKY]: the cypress, the village's steeple, and the land painted on beneath
     * them and the village, part of it aside (`scan.frag`), each going on a little past its edges.
     */
    LAYERS,

    /** Two bytes a pixel: how much the land covers the sky, how much it is a lit window. */
    MASKS,

    /** Two bytes a pixel: which star is the nearest, how much of its halo is there. */
    GLOW,

    /** Four bytes a pixel: which way the stars' strokes go, and those of [LAYERS]. */
    FIELD,

    /** Two bytes a pixel: the land's trees, how much of a star's halo it is. */
    KINDS,
}

/**
 * A piece of the painting taken apart, on its way to the GPU ([PaintingLoader.load]). All of it is about 40 MB,
 * more than some phones let an app have beside the rest; a piece is 8 MB at most, and is let go of before the
 * next one is read.
 */
internal sealed interface PaintingPart {

    /** The first piece: what the others need to be placed. */
    class Start(val info: PaintingInfo) : PaintingPart

    class Pixels(val texture: PaintingTexture, val bytes: ByteArray) : PaintingPart

    /**
     * What tells the painting's own strokes apart, [rows] rows of it from [row] on, [PaintingInfo.maskWidth] places
     * each. Four bytes a place: a number of its own for every stroke of the sky and of [PaintingTexture.LAYERS], how
     * much the cypress covers what is behind it, and, 255 or 0, whether a star's stroke is there; on the land, where
     * there are no stars, how much the village covers it instead.
     */
    class Cells(val row: Int, val rows: Int, val bytes: ByteArray) : PaintingPart

    /**
     * The sky's even flow as `scan.frag` reads it, [PaintingInfo.driftWidth] x [PaintingInfo.driftHeight] places:
     * four numbers of [way] and of [from] each, one of [side].
     */
    class Drift(val way: FloatArray, val from: FloatArray, val side: FloatArray) : PaintingPart
}
