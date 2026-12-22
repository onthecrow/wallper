package com.onthecrow.wallper.starrynight.scene

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What the user chooses a part of the painting for. */
enum class PaintingFrame {
    /** The picture stays in place, whatever the launcher does: the app's «Move with home screen pages» is off. */
    STILL,

    /** It moves with the launcher's pages: where it starts, on the first one. */
    FIRST_PAGE,

    /** And where it comes to, on the last one. */
    LAST_PAGE,
}

/**
 * What the user may change about the painting: which part of it the screen shows. A place is the one under the
 * screen's middle, from 0 at the painting's left edge to 1 at its right one; [PaintingFit] makes the part of it.
 * Stored as JSON ([encode], [decode]) with only what differs from the defaults. Never rename a field: its name is
 * the stored key.
 */
@Serializable
data class StarryNightSettings(
    val stillPlace: Float = DEFAULT_PLACE,
    /** Null until the user chooses it: it follows from the screen then, and so does [lastPagePlace]. */
    val firstPagePlace: Float? = null,
    /** To the left of [firstPagePlace] too: the picture goes the other way over the pages then. */
    val lastPagePlace: Float? = null,
) {
    fun place(frame: PaintingFrame): Float? = when (frame) {
        PaintingFrame.STILL -> stillPlace
        PaintingFrame.FIRST_PAGE -> firstPagePlace
        PaintingFrame.LAST_PAGE -> lastPagePlace
    }

    fun with(frame: PaintingFrame, place: Float): StarryNightSettings = when (frame) {
        PaintingFrame.STILL -> copy(stillPlace = place)
        PaintingFrame.FIRST_PAGE -> copy(firstPagePlace = place)
        PaintingFrame.LAST_PAGE -> copy(lastPagePlace = place)
    }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        /** The cypress, the big swirl and the village on an upright phone. */
        const val DEFAULT_PLACE = 0.423f

        private val json = Json { ignoreUnknownKeys = true }

        /** The defaults for what can't be read. */
        fun decode(text: String): StarryNightSettings = try {
            json.decodeFromString(serializer(), text)
        } catch (_: SerializationException) {
            StarryNightSettings()
        } catch (_: IllegalArgumentException) {
            StarryNightSettings()
        }
    }
}
