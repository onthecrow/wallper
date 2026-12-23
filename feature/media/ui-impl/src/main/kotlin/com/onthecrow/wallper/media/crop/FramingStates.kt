package com.onthecrow.wallper.media.crop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.IntSize
import com.onthecrow.wallper.core.designsystem.component.crop.FramingState
import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.editor.domain.model.PreparedMedia
import kotlinx.coroutines.CoroutineScope

/**
 * The crops of every media the editor has open, by its id: the editor shows one media at a time, and the
 * others keep theirs meanwhile. A media's [FramingState] is made when it is first asked for, so one the user
 * never opened is saved with the crop a new wallpaper starts with.
 *
 * @param saved what an earlier instance kept across the activity's recreation, by id, until each is asked for.
 */
@Stable
internal class FramingStates(
    private val screenAspectRatio: Float,
    saved: Map<Int, Any> = emptyMap(),
) {
    private val saved = saved.toMutableMap()
    private val states = mutableMapOf<Int, FramingState>()

    /** The crops of [media], which has [id] in the editor. */
    fun of(id: Int, media: PreparedMedia): FramingState = states.getOrPut(id) {
        val saver = media.saver()
        saved.remove(id)?.let(saver::restore) ?: FramingState(media.size, screenAspectRatio, media.edited?.framing)
    }

    /** What to save of each of [media], by id. */
    fun framings(media: Map<Int, PreparedMedia>): Map<Int, Framing> =
        media.mapValues { (id, prepared) -> of(id, prepared).framing() }

    /** Every one of [media] back to the crops it opened with. */
    fun resetAll(media: Map<Int, PreparedMedia>, scope: CoroutineScope) {
        media.forEach { (id, prepared) -> of(id, prepared).reset(scope) }
    }

    /** Media [id] left the editor. */
    fun forget(id: Int) {
        states -= id
        saved -= id
    }

    private fun save(scope: SaverScope): Any {
        val ids = ArrayList<Int>()
        val values = ArrayList<Any?>()
        states.forEach { (id, state) ->
            ids += id
            values += with(saver(state.mediaSizeForSave, state.screenAspectRatio)) { scope.save(state) }
        }
        // Those restored but not asked for since are kept as they came.
        saved.forEach { (id, value) ->
            ids += id
            values += value
        }
        return arrayListOf(ids, values)
    }

    /** The preview shows the media upright, so the crops work in those pixels too. */
    private val PreparedMedia.size get() = IntSize(mediaInfo.displayWidth, mediaInfo.displayHeight)

    private fun PreparedMedia.saver() = FramingState.saver(size, screenAspectRatio, edited?.framing)

    companion object {
        /** A state saves itself without its media: only restoring needs it. */
        private fun saver(mediaSize: IntSize, screenAspectRatio: Float) = FramingState.saver(mediaSize, screenAspectRatio, start = null)

        fun saver(screenAspectRatio: Float): Saver<FramingStates, Any> = Saver(
            save = { states -> states.save(this) },
            restore = { value ->
                val (ids, values) = value as List<*>
                val saved = (ids as List<*>).zip(values as List<*>)
                    .mapNotNull { (id, state) -> if (id is Int && state != null) id to state else null }
                    .toMap()
                FramingStates(screenAspectRatio, saved)
            },
        )
    }
}

/** The crops of the editor's media for a screen of [screenAspectRatio], kept across the activity's recreation. */
@Composable
internal fun rememberFramingStates(screenAspectRatio: Float): FramingStates =
    rememberSaveable(screenAspectRatio, saver = FramingStates.saver(screenAspectRatio)) {
        FramingStates(screenAspectRatio)
    }
