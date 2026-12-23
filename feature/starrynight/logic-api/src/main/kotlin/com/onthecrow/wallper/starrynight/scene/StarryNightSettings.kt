package com.onthecrow.wallper.starrynight.scene

import com.onthecrow.wallper.core.model.Tint
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** What a part of the painting is chosen for. The user chooses [FIRST_PAGE]'s, and the others follow from it. */
enum class PaintingFrame {
    /** What a picture that moves with the launcher's pages starts from, on the first one; and one that stays shows. */
    FIRST_PAGE,

    /** Where it comes to, on the last one. */
    LAST_PAGE,

    /** The picture stays in place, whatever the launcher does: the app's «Move with home screen pages» is off. */
    STILL,
}

/**
 * What the user may change about the painting: which part of it the screen shows, [firstPage], and the [tint] it is
 * seen through. The rest is for a debuggable build's settings. Stored as JSON ([encode], [decode]) with only what
 * differs from the defaults. Never rename a field: its name is the stored key.
 */
@Serializable
data class StarryNightSettings(
    val firstPage: PaintingCrop = PaintingCrop(),
    /**
     * Null until it is chosen apart: it follows from [firstPage] then ([PaintingFit.crop]). To the left of that too:
     * the picture goes the other way over the pages then.
     */
    val lastPage: PaintingCrop? = null,
    /** Null until it is chosen apart: [firstPage] then. */
    val still: PaintingCrop? = null,
    val speedups: PaintingSpeedups = PaintingSpeedups(),
    /** [tint] as Android packs a colour; null for none. */
    val tintArgb: Int? = null,
) {
    /** The colour the whole picture is seen through, as the user's own wallpapers are through theirs. */
    val tint: Tint? get() = tintArgb?.let(::Tint)

    /** What is chosen for [frame] itself. */
    fun crop(frame: PaintingFrame): PaintingCrop? = when (frame) {
        PaintingFrame.STILL -> still
        PaintingFrame.FIRST_PAGE -> firstPage
        PaintingFrame.LAST_PAGE -> lastPage
    }

    fun with(frame: PaintingFrame, crop: PaintingCrop): StarryNightSettings = when (frame) {
        PaintingFrame.STILL -> copy(still = crop)
        PaintingFrame.FIRST_PAGE -> copy(firstPage = crop)
        PaintingFrame.LAST_PAGE -> copy(lastPage = crop)
    }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Before there was a zoom only the place across the painting was kept, under these names. */
        private val PLACES = mapOf("stillPlace" to "still", "firstPagePlace" to "firstPage", "lastPagePlace" to "lastPage")

        /** The defaults for what can't be read. */
        fun decode(text: String): StarryNightSettings = try {
            val stored = json.parseToJsonElement(text).jsonObject
            val crops = PLACES.mapNotNull { (place, crop) -> stored[place]?.let { crop to JsonObject(mapOf("x" to it)) } }
            json.decodeFromJsonElement(serializer(), JsonObject(crops.toMap() + stored))
        } catch (_: SerializationException) {
            StarryNightSettings()
        } catch (_: IllegalArgumentException) {
            StarryNightSettings()
        }
    }
}
