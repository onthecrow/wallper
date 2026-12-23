package com.onthecrow.wallper.media

import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.designsystem.component.tint.TintChoice
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.editor.domain.model.EditedWallpaper
import com.onthecrow.wallper.editor.domain.model.ExportStatus
import com.onthecrow.wallper.editor.domain.model.PreparedMedia
import com.onthecrow.wallper.editor.domain.model.SaveStatus
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.editor.domain.model.WallpaperDraft
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class EditorReducerTest {

    private val reducer = EditorReducer()
    private val media = PreparedMedia("temp", MediaType.VIDEO, MediaInfo(10, 20, 0, 16_000))
    private val picture = PreparedMedia("temp/picture", MediaType.IMAGE, MediaInfo(10, 20, 0, 0))
    private val crop = CropRect(0, 0, 1, 1)
    private val framings = mapOf(0 to Framing(crop))
    private val wholeVideo = ClipRange(0, 16_000)

    /** An editor of one media that is still being copied. */
    private val loading = EditorState(items = listOf(EditorItem(id = 0)))

    /** An editor of one video, ready. */
    private val prepared = editor(item(0))

    /** An editor of three videos, the first on screen. */
    private val batch = editor(item(0), item(1), item(2))

    /** Half-transparent pure green: 0x8000FF00. */
    private val green = HsvColor(hue = 120f, saturation = 1f, value = 1f, alpha = 128 / 255f)
    private val greenTint = TintChoice(isOn = true, color = green)

    private fun item(
        id: Int,
        media: PreparedMedia? = this.media,
        isOptimised: Boolean = false,
        tint: TintChoice = TintChoice(),
        trim: ClipRange = media?.initialTrim ?: ClipRange(0, 0),
    ) = EditorItem(id, media, trim, isOptimised, tint)

    private fun editor(vararg items: EditorItem) = EditorState(items = items.toList(), currentId = items.first().id)

    private suspend fun EditorState.on(vararg events: EditorEvent): EditorState =
        events.fold(this) { state, event -> reducer.reduce(state, event) }

    private fun draft(id: Int = 0, isOptimised: Boolean = false, tint: Tint? = null, clip: ClipRange = wholeVideo) =
        WallpaperDraft(id, media, Framing(crop), clip, isOptimised, tint)

    private fun exporting(percent: Int, id: Int = 0, index: Int = 1, total: Int = 1) =
        EditorEvent.OnSaveStatusChanged(SaveStatus.Exporting(id, index, total, ExportStatus.InProgress(percent)))

    private fun status(status: SaveStatus) = EditorEvent.OnSaveStatusChanged(status)

    // One media

    @Test
    fun `prepared media is kept whole until a handle moves`() = runTest {
        val state = loading.on(EditorEvent.OnMediaPrepared(0, media))

        assertEquals(media, state.media)
        assertEquals(wholeVideo, state.trim)
        assertFalse(state.hasEdits)
    }

    @Test
    fun `an edited wallpaper starts from its trim`() = runTest {
        val saved = media.copy(edited = EditedWallpaper(1, "thumbnail", crop, ClipRange(2_000, 9_000)))

        val state = loading.on(EditorEvent.OnMediaPrepared(0, saved))

        assertEquals(ClipRange(2_000, 9_000), state.trim)
        assertFalse(state.hasEdits)
    }

    @Test
    fun `a saved clip that plays to the end opens with the whole video kept, unchanged`() = runTest {
        val saved = media.copy(edited = EditedWallpaper(1, "thumbnail", crop, ClipRange(0, 0)))

        val state = loading.on(EditorEvent.OnMediaPrepared(0, saved))

        assertEquals(wholeVideo, state.trim)
        assertFalse(state.hasEdits)
    }

    @Test
    fun `reset brings back the whole video and the original`() = runTest {
        val edited = prepared.copy(isProcessingInfoSeen = true)
            .on(EditorEvent.OnTrimChange(ClipRange(1_000, 4_000)), EditorEvent.OnOptimisedToggle)
        assertTrue(edited.hasEdits)

        val state = edited.on(EditorEvent.OnResetClick)

        assertEquals(wholeVideo, state.trim)
        assertFalse(state.isOptimised)
        assertFalse(state.hasEdits)
    }

    @Test
    fun `reset brings an edited wallpaper back to its saved trim`() = runTest {
        val saved = media.copy(edited = EditedWallpaper(1, "thumbnail", crop, ClipRange(2_000, 9_000)))

        val state = editor(item(0, saved)).on(EditorEvent.OnTrimChange(ClipRange(3_000, 4_000)), EditorEvent.OnResetClick)

        assertEquals(ClipRange(2_000, 9_000), state.trim)
    }

    @Test
    fun `moved handles land in the trim`() = runTest {
        assertEquals(ClipRange(2_000, 9_000), prepared.on(EditorEvent.OnTrimChange(ClipRange(2_000, 9_000))).trim)
    }

    @Test
    fun `the only media, when it can't be opened or played, shows its error, which closes the editor`() = runTest {
        val error = IllegalStateException("file gone")

        val unopened = loading.on(EditorEvent.OnMediaFailed(0, error))
        val unplayed = prepared.on(EditorEvent.OnPreviewFailed(0, error))

        assertEquals(ExportStatus.Error(error), unopened.exportStatus)
        assertEquals(ExportStatus.Error(error), unplayed.exportStatus)
        assertFalse(unplayed.isClosed)
        val closed = unplayed.on(EditorEvent.OnErrorDismiss)
        assertNull(closed.exportStatus)
        assertTrue(closed.isClosed)
    }

    @Test
    fun `the preview waits for play, pauses again, and stops at the end of the kept part`() = runTest {
        assertFalse(prepared.isPlaying)
        val playing = prepared.on(EditorEvent.OnPlayPauseClick)
        assertTrue(playing.isPlaying)
        assertFalse(playing.on(EditorEvent.OnPlayPauseClick).isPlaying)
        assertFalse(playing.on(EditorEvent.OnPlaybackEnded).isPlaying)
    }

    @Test
    fun `the start and the end move in to the playhead`() = runTest {
        assertEquals(ClipRange(4_000, 16_000), prepared.on(EditorEvent.OnSetTrimStartClick(4_000)).trim)
        assertEquals(ClipRange(0, 4_000), prepared.on(EditorEvent.OnSetTrimEndClick(4_000)).trim)
    }

    @Test
    fun `a boundary stays unless the playhead is inside the kept part and leaves a second of it`() = runTest {
        val trimmed = prepared.on(EditorEvent.OnTrimChange(ClipRange(2_000, 9_000)))

        for (positionMs in listOf(1_000L, 2_000L, 8_500L, 12_000L)) {
            assertEquals(ClipRange(2_000, 9_000), trimmed.on(EditorEvent.OnSetTrimStartClick(positionMs)).trim)
        }
        for (positionMs in listOf(1_000L, 2_500L, 9_000L, 12_000L)) {
            assertEquals(ClipRange(2_000, 9_000), trimmed.on(EditorEvent.OnSetTrimEndClick(positionMs)).trim)
        }
    }

    @Test
    fun `dismissing a save's error clears it and leaves the editor open`() = runTest {
        val failed = prepared.copy(exportStatus = ExportStatus.Error(IllegalStateException("encoder")))

        val state = failed.on(EditorEvent.OnErrorDismiss)

        assertNull(state.exportStatus)
        assertFalse(state.isClosed)
    }

    @Test
    fun `save starts right away, original or optimised`() = runTest {
        assertEquals(SaveRequest(listOf(draft())), prepared.on(EditorEvent.OnSaveClick(framings)).save)
        assertEquals(
            SaveRequest(listOf(draft(isOptimised = true))),
            editor(item(0, isOptimised = true)).on(EditorEvent.OnSaveClick(framings)).save,
        )
    }

    @Test
    fun `the first switch to optimised waits for the explanation, and its OK switches`() = runTest {
        val asked = prepared.on(EditorEvent.OnOptimisedToggle)

        assertFalse(asked.isOptimised)
        assertEquals(ProcessingInfo(optimisesOnConfirm = true), asked.processingInfo)

        val confirmed = asked.on(EditorEvent.OnProcessingInfoConfirm)
        assertTrue(confirmed.isOptimised)
        assertNull(confirmed.processingInfo)
    }

    @Test
    fun `dismissing the explanation stays original, and the next switch doesn't wait`() = runTest {
        val dismissed = prepared.on(EditorEvent.OnOptimisedToggle, EditorEvent.OnProcessingInfoDismiss)

        assertFalse(dismissed.isOptimised)
        assertNull(dismissed.processingInfo)
        assertTrue(dismissed.on(EditorEvent.OnOptimisedToggle).isOptimised)
    }

    @Test
    fun `the question mark shows the explanation, and then the switch doesn't wait`() = runTest {
        val shown = prepared.on(EditorEvent.OnProcessingInfoClick)

        assertEquals(ProcessingInfo(optimisesOnConfirm = false), shown.processingInfo)
        val closed = shown.on(EditorEvent.OnProcessingInfoConfirm)
        assertFalse(closed.isOptimised)
        assertTrue(closed.on(EditorEvent.OnOptimisedToggle).isOptimised)
    }

    @Test
    fun `back to original never waits, nor does a switch after an explanation seen in an earlier editor`() = runTest {
        assertFalse(editor(item(0, isOptimised = true)).on(EditorEvent.OnOptimisedToggle).isOptimised)
        assertTrue(prepared.on(EditorEvent.OnProcessingInfoSeenLoaded(true), EditorEvent.OnOptimisedToggle).isOptimised)
    }

    @Test
    fun `the loaded flag doesn't hide an explanation already shown`() = runTest {
        val shown = prepared.on(EditorEvent.OnProcessingInfoClick, EditorEvent.OnProcessingInfoSeenLoaded(false))

        assertTrue(shown.isProcessingInfoSeen)
    }

    @Test
    fun `a new wallpaper has no tint, and the first switch darkens it by a third`() = runTest {
        assertNull(prepared.tint.tint)

        val state = prepared.on(EditorEvent.OnTintToggle)

        assertEquals(Tint(0x4D000000), state.tint.tint)
        assertTrue(state.hasEdits)
    }

    @Test
    fun `the tint's switch keeps the colour for the next time`() = runTest {
        val off = prepared.on(EditorEvent.OnTintToggle, EditorEvent.OnTintColorChange(green), EditorEvent.OnTintToggle)

        assertNull(off.tint.tint)
        assertEquals(green, off.tint.color)
        assertEquals(Tint(0x8000FF00.toInt()), off.on(EditorEvent.OnTintToggle).tint.tint)
    }

    @Test
    fun `picking a colour doesn't switch the tint on, and a fully transparent one is none`() = runTest {
        val coloured = prepared.on(EditorEvent.OnTintColorChange(green))
        assertEquals(TintChoice(isOn = false, color = green), coloured.tint)
        assertFalse(coloured.hasEdits)
        assertEquals(greenTint, coloured.on(EditorEvent.OnTintToggle).tint)

        val on = prepared.on(EditorEvent.OnTintToggle)
        assertEquals(greenTint, on.on(EditorEvent.OnTintColorChange(green)).tint)
        assertNull(on.on(EditorEvent.OnTintColorChange(green.copy(alpha = 0f))).tint.tint)
    }

    @Test
    fun `an edited wallpaper starts from its tint, and switching it off is an edit that reset undoes`() = runTest {
        val saved = media.copy(edited = EditedWallpaper(1, "thumbnail", crop, wholeVideo, tint = Tint(0x8000FF00.toInt())))
        val state = loading.on(EditorEvent.OnMediaPrepared(0, saved))

        assertEquals(greenTint, state.tint)
        assertFalse(state.hasEdits)

        val off = state.on(EditorEvent.OnTintToggle)
        assertTrue(off.hasEdits)
        assertEquals(greenTint, off.on(EditorEvent.OnResetClick).tint)
    }

    @Test
    fun `reset takes a new wallpaper's tint off and leaves the picker open`() = runTest {
        val state = prepared.on(
            EditorEvent.OnTintClick, EditorEvent.OnTintToggle, EditorEvent.OnTintColorChange(green), EditorEvent.OnResetClick,
        )

        assertNull(state.tint.tint)
        assertTrue(state.isTintOpen)
    }

    @Test
    fun `the tint button opens the picker and closes it again, and back only closes it`() = runTest {
        val open = prepared.on(EditorEvent.OnTintClick)

        assertTrue(open.isTintOpen)
        assertFalse(open.on(EditorEvent.OnTintClick).isTintOpen)
        assertFalse(open.on(EditorEvent.OnTintClose).isTintOpen)
        assertFalse(prepared.on(EditorEvent.OnTintClose).isTintOpen)
        // There is nothing to tint before the media is ready.
        assertFalse(loading.on(EditorEvent.OnTintClick).isTintOpen)
    }

    @Test
    fun `the tint is saved with the wallpaper, and none while it is off`() = runTest {
        val tinted = prepared.on(EditorEvent.OnTintToggle, EditorEvent.OnTintColorChange(green))

        assertEquals(Tint(0x8000FF00.toInt()), tinted.on(EditorEvent.OnSaveClick(framings)).save?.drafts?.single()?.tint)
        assertNull(tinted.on(EditorEvent.OnTintToggle, EditorEvent.OnSaveClick(framings)).save?.drafts?.single()?.tint)
    }

    @Test
    fun `nothing is saved before the media is ready, or twice`() = runTest {
        assertNull(loading.on(EditorEvent.OnSaveClick(framings)).save)

        val saving = prepared.on(EditorEvent.OnSaveClick(framings))
        assertEquals(saving.save, saving.on(EditorEvent.OnSaveClick(mapOf(0 to Framing(CropRect(0, 0, 2, 2))))).save)
    }

    @Test
    fun `a save that is done closes the editor, and saves nothing again`() = runTest {
        val saved = prepared.on(EditorEvent.OnSaveClick(framings), status(SaveStatus.Saved(0, 42)), status(SaveStatus.Done))

        assertTrue(saved.isClosed)
        assertEquals(saved.save, saved.on(EditorEvent.OnSaveClick(framings)).save)
    }

    @Test
    fun `a save that failed asks whether to try again, with no one to skip, and Cancel lets it go`() = runTest {
        val error = IllegalStateException("encoder")
        val failed = prepared.on(EditorEvent.OnSaveClick(framings), status(SaveStatus.Failed(0, error)))

        assertEquals(EditorQuestion.SaveFailed(0, error), failed.question)
        assertNull(failed.exportStatus)

        val again = failed.on(EditorEvent.OnSaveRetry)
        assertEquals(SaveRequest(listOf(draft()), attempt = 1), again.save)
        assertNull(again.question)

        val cancelled = failed.on(EditorEvent.OnQuestionDismiss)
        assertNull(cancelled.save)
        assertFalse(cancelled.isClosed)
        assertEquals(SaveRequest(listOf(draft())), cancelled.on(EditorEvent.OnSaveClick(framings)).save)
    }

    @Test
    fun `a save that broke off shows its error and can be started again`() = runTest {
        val error = IllegalStateException("database")

        val crashed = prepared.on(EditorEvent.OnSaveClick(framings), EditorEvent.OnSaveCrashed(error))

        assertEquals(ExportStatus.Error(error), crashed.exportStatus)
        assertNull(crashed.save)
    }

    @Test
    fun `a cancelled export closes its dialog for good and the save can start again`() = runTest {
        val saving = editor(item(0, isOptimised = true)).on(EditorEvent.OnSaveClick(framings))
        val exporting = saving.on(exporting(30))
        assertEquals(ExportStatus.InProgress(30), exporting.exportStatus)
        assertNull(exporting.exportStep)

        val cancelled = exporting.on(EditorEvent.OnExportCancel)
        assertNull(cancelled.save)
        assertNull(cancelled.exportStatus)

        // What the export sent before it stopped.
        assertSame(cancelled, cancelled.on(exporting(31)))
        assertSame(cancelled, cancelled.on(status(SaveStatus.Done)))
        assertEquals(saving.save, cancelled.on(EditorEvent.OnSaveClick(framings)).save)
    }

    @Test
    fun `only an export under way can be cancelled`() = runTest {
        val saving = prepared.on(EditorEvent.OnSaveClick(framings))

        assertSame(saving, saving.on(EditorEvent.OnExportCancel))
    }

    // Several media

    @Test
    fun `a media picked in the list is shown paused`() = runTest {
        val playing = batch.on(EditorEvent.OnPlayPauseClick)

        val other = playing.on(EditorEvent.OnItemClick(2))
        assertEquals(2, other.currentId)
        assertFalse(other.isPlaying)
        assertSame(playing, playing.on(EditorEvent.OnItemClick(9)))
    }

    @Test
    fun `each media keeps its own trim`() = runTest {
        val state = batch.on(EditorEvent.OnTrimChange(ClipRange(1_000, 4_000)), EditorEvent.OnItemClick(1))

        assertEquals(wholeVideo, state.trim)
        assertEquals(ClipRange(1_000, 4_000), state.items.first().trim)
    }

    @Test
    fun `a removed media leaves the editor, and the one after it takes the screen`() = runTest {
        val state = batch.on(EditorEvent.OnItemRemove(0))

        assertEquals(listOf(1, 2), state.items.map { it.id })
        assertEquals(1, state.currentId)

        val last = batch.on(EditorEvent.OnItemClick(2), EditorEvent.OnItemRemove(2))
        assertEquals(1, last.currentId)
        // With its last media gone the page has nothing left.
        assertFalse(last.isClosed)
        assertTrue(prepared.on(EditorEvent.OnItemRemove(0)).isClosed)
    }

    @Test
    fun `one of several that can't be opened or played is left out, and counted`() = runTest {
        val state = batch.on(
            EditorEvent.OnMediaFailed(1, IllegalStateException("broken")),
            EditorEvent.OnPreviewFailed(0, IllegalStateException("gone")),
        )

        assertEquals(listOf(2), state.items.map { it.id })
        assertEquals(2, state.currentId)
        assertEquals(2, state.skipped)
        assertNull(state.exportStatus)
        assertFalse(state.isBroken)
    }

    @Test
    fun `media picked later joins the list, and what couldn't be opened is counted`() = runTest {
        val state = prepared.on(EditorEvent.OnMediaAdded(listOf(1, 2), skipped = 1))

        assertEquals(listOf(0, 1, 2), state.items.map { it.id })
        assertEquals(0, state.currentId)
        assertEquals(1, state.skipped)
        assertNull(state.items.last().media)
    }

    @Test
    fun `media picked later that doesn't fit is refused with what it needs`() = runTest {
        val space = StorageSpace(neededBytes = 10, availableBytes = 5)

        val asked = prepared.on(EditorEvent.OnSpaceShort(space))

        assertEquals(EditorQuestion.NoSpace(space), asked.question)
        assertNull(asked.on(EditorEvent.OnQuestionDismiss).question)
    }

    @Test
    fun `nothing is saved until every media is ready`() = runTest {
        val copying = editor(item(0), item(1, media = null))

        assertFalse(copying.canSave)
        assertNull(copying.on(EditorEvent.OnSaveClick(framings)).save)
    }

    @Test
    fun `the tint's switch asks whether it is for all, and for all they share its colour from then on`() = runTest {
        val asked = batch.on(EditorEvent.OnTintToggle)

        assertEquals(EditorQuestion.ApplyToAll(SharedChange.TintSwitch(isOn = true), overwrites = false), asked.question)
        assertFalse(asked.tint.isOn)

        val shared = asked.on(EditorEvent.OnApplyToAll(all = true))
        assertNull(shared.question)
        assertTrue(shared.items.all { it.tint == TintChoice(isOn = true) })

        val recoloured = shared.on(EditorEvent.OnItemClick(1), EditorEvent.OnTintColorChange(green))
        assertTrue(recoloured.items.all { it.tint == greenTint })
    }

    @Test
    fun `a tint for this media only leaves the others alone, colour too`() = runTest {
        val state = batch.on(EditorEvent.OnTintToggle, EditorEvent.OnApplyToAll(all = false), EditorEvent.OnTintColorChange(green))

        assertEquals(greenTint, state.tint)
        assertTrue(state.items.drop(1).all { it.tint == TintChoice() })
    }

    @Test
    fun `a tint switched for one media after all shared one ends the sharing`() = runTest {
        val state = batch.on(
            EditorEvent.OnTintToggle, EditorEvent.OnApplyToAll(all = true),
            EditorEvent.OnTintToggle, EditorEvent.OnApplyToAll(all = false),
            EditorEvent.OnItemClick(1), EditorEvent.OnTintColorChange(green),
        )

        assertFalse(state.items[0].tint.isOn)
        assertEquals(greenTint, state.items[1].tint)
        assertEquals(TintChoice(isOn = true), state.items[2].tint)
    }

    @Test
    fun `the question warns when another media has a tint of its own`() = runTest {
        val own = editor(item(0), item(1, tint = greenTint))

        val asked = own.on(EditorEvent.OnTintToggle)

        assertEquals(EditorQuestion.ApplyToAll(SharedChange.TintSwitch(isOn = true), overwrites = true), asked.question)
        assertTrue(asked.on(EditorEvent.OnApplyToAll(all = true)).items.all { it.tint == TintChoice(isOn = true) })
    }

    @Test
    fun `a media alone in having a tint isn't told that the others have settings of their own`() = runTest {
        // Only this one has it: switching it off overwrites nothing.
        val own = batch.on(EditorEvent.OnTintToggle, EditorEvent.OnApplyToAll(all = false))

        val asked = own.on(EditorEvent.OnTintToggle)

        assertEquals(EditorQuestion.ApplyToAll(SharedChange.TintSwitch(isOn = false), overwrites = false), asked.question)
    }

    @Test
    fun `a tint all share isn't any media's own, nor is a colour picked while the tint is off`() = runTest {
        val shared = batch.on(EditorEvent.OnTintToggle, EditorEvent.OnApplyToAll(all = true))
        assertEquals(false, (shared.on(EditorEvent.OnTintToggle).question as EditorQuestion.ApplyToAll).overwrites)

        val coloured = batch.on(EditorEvent.OnItemClick(1), EditorEvent.OnTintColorChange(green), EditorEvent.OnItemClick(0))
        assertEquals(false, (coloured.on(EditorEvent.OnTintToggle).question as EditorQuestion.ApplyToAll).overwrites)
    }

    @Test
    fun `a question left without an answer changes nothing`() = runTest {
        val state = batch.on(EditorEvent.OnTintToggle, EditorEvent.OnQuestionDismiss)

        assertNull(state.question)
        assertTrue(state.items.all { it.tint == TintChoice() })
    }

    @Test
    fun `a tint given to all stays on a media that is ready only later`() = runTest {
        val copying = editor(item(0), item(1, media = null))

        val state = copying.on(
            EditorEvent.OnTintToggle, EditorEvent.OnApplyToAll(all = true), EditorEvent.OnMediaPrepared(1, media),
        )

        assertEquals(TintChoice(isOn = true), state.items[1].tint)
        assertEquals(wholeVideo, state.items[1].trim)
    }

    @Test
    fun `optimised asks whether it is for every video, after the explanation, and pictures are never asked`() = runTest {
        val mixed = editor(item(0), item(1, picture), item(2))

        val explained = mixed.on(EditorEvent.OnOptimisedToggle)
        assertNull(explained.question)
        val asked = explained.on(EditorEvent.OnProcessingInfoConfirm)
        assertEquals(EditorQuestion.ApplyToAll(SharedChange.Optimised(true), overwrites = false), asked.question)

        val all = asked.on(EditorEvent.OnApplyToAll(all = true))
        assertEquals(listOf(true, false, true), all.items.map { it.isOptimised })
        assertEquals(listOf(true, false, false), asked.on(EditorEvent.OnApplyToAll(all = false)).items.map { it.isOptimised })

        // A video among pictures has no one to share the choice with.
        val alone = editor(item(0), item(1, picture)).copy(isProcessingInfoSeen = true).on(EditorEvent.OnOptimisedToggle)
        assertNull(alone.question)
        assertTrue(alone.isOptimised)
    }

    @Test
    fun `back to original asks too, and warns where the videos differ`() = runTest {
        // The second was optimised by itself, the third never was.
        val differing = editor(item(0, isOptimised = true), item(1, isOptimised = true), item(2))

        val asked = differing.on(EditorEvent.OnOptimisedToggle)

        assertEquals(EditorQuestion.ApplyToAll(SharedChange.Optimised(false), overwrites = true), asked.question)

        // Only this one is optimised: going back overwrites nothing.
        val alone = editor(item(0, isOptimised = true), item(1)).on(EditorEvent.OnOptimisedToggle)
        assertEquals(EditorQuestion.ApplyToAll(SharedChange.Optimised(false), overwrites = false), alone.question)
    }

    @Test
    fun `reset asks whose changes go`() = runTest {
        val edited = batch.on(
            EditorEvent.OnTrimChange(ClipRange(1_000, 4_000)),
            EditorEvent.OnItemClick(1),
            EditorEvent.OnTrimChange(ClipRange(2_000, 5_000)),
        )

        val asked = edited.on(EditorEvent.OnResetClick)
        assertEquals(EditorQuestion.Reset, asked.question)
        assertEquals(ClipRange(2_000, 5_000), asked.trim)

        val one = asked.on(EditorEvent.OnResetConfirm(all = false))
        assertNull(one.question)
        assertEquals(listOf(ClipRange(1_000, 4_000), wholeVideo, wholeVideo), one.items.map { it.trim })
        assertTrue(asked.on(EditorEvent.OnResetConfirm(all = true)).items.all { it.trim == wholeVideo })
    }

    @Test
    fun `save saves them all, each with its own settings`() = runTest {
        val all = mapOf(0 to Framing(crop), 1 to Framing(crop), 2 to Framing(crop))
        val edited = batch.on(EditorEvent.OnTrimChange(ClipRange(1_000, 4_000)))

        val saving = edited.on(EditorEvent.OnSaveClick(all))

        assertNull(saving.question)
        assertEquals(SaveRequest(listOf(draft(0, clip = ClipRange(1_000, 4_000)), draft(1), draft(2))), saving.save)
        assertEquals(0, saving.saveStops)
    }

    @Test
    fun `a save that doesn't start, is cancelled or given up counts as stopped`() = runTest {
        // Nothing is ready yet.
        assertEquals(1, EditorState(items = listOf(EditorItem(id = 0))).on(EditorEvent.OnSaveClick(framings)).saveStops)

        val exporting = prepared.on(EditorEvent.OnSaveClick(framings), exporting(40))
        assertEquals(1, exporting.on(EditorEvent.OnExportCancel).saveStops)

        val failed = prepared.on(EditorEvent.OnSaveClick(framings), EditorEvent.OnSaveStatusChanged(SaveStatus.Failed(0, IllegalStateException("x"))))
        assertEquals(0, failed.saveStops)
        assertEquals(1, failed.on(EditorEvent.OnQuestionDismiss).saveStops)
    }

    @Test
    fun `the export's dialog says which of several videos it is`() = runTest {
        val saving = batch.copy(save = SaveRequest(listOf(draft(0), draft(1), draft(2))))

        val state = saving.on(exporting(40, id = 1, index = 2, total = 3))

        assertEquals(ExportStep(2, 3), state.exportStep)
        assertEquals(ExportStatus.InProgress(40), state.exportStatus)
    }

    @Test
    fun `one media saved alone leaves the editor, and the others stay to be edited`() = runTest {
        val all = mapOf(0 to Framing(crop), 1 to Framing(crop), 2 to Framing(crop))

        val saving = batch.on(EditorEvent.OnSaveClick(all, only = 1))
        assertEquals(SaveRequest(listOf(draft(1)), isPartial = true), saving.save)

        val saved = saving.on(status(SaveStatus.Saved(1, 42)), status(SaveStatus.Done))
        assertFalse(saved.isClosed)
        assertNull(saved.save)
        assertEquals(listOf(0, 2), saved.items.map { it.id })
        assertEquals(saving.saveStops, saved.saveStops)

        // The only one there is: nothing is left of the page.
        val last = prepared.on(EditorEvent.OnSaveClick(framings, only = 0), status(SaveStatus.Saved(0, 42)), status(SaveStatus.Done))
        assertTrue(last.isClosed)
    }

    @Test
    fun `an export that is made is remembered, and a saved media leaves the editor`() = runTest {
        val saving = batch.copy(save = SaveRequest(listOf(draft(0), draft(1), draft(2))))

        val state = saving.on(status(SaveStatus.Exported(1)), status(SaveStatus.Saved(0, 42)))

        assertEquals(setOf(1), state.save?.exported)
        assertEquals(listOf(1, 2), state.items.map { it.id })
    }

    @Test
    fun `after a media that couldn't be saved the others go on without it, or it is tried again`() = runTest {
        val error = IllegalStateException("no space")
        val failed = batch.copy(save = SaveRequest(listOf(draft(0), draft(1), draft(2))))
            .on(status(SaveStatus.Exported(2)), status(SaveStatus.Saved(0, 42)), status(SaveStatus.Failed(1, error)))

        assertIs<EditorQuestion.SaveFailed>(failed.question)

        assertEquals(SaveRequest(listOf(draft(2)), exported = setOf(2), attempt = 1), failed.on(EditorEvent.OnSaveSkip).save)
        assertEquals(
            SaveRequest(listOf(draft(1), draft(2)), exported = setOf(2), attempt = 1),
            failed.on(EditorEvent.OnSaveRetry).save,
        )
        // Cancel: what was saved stays saved, the others stay in the editor.
        val cancelled = failed.on(EditorEvent.OnQuestionDismiss)
        assertNull(cancelled.save)
        assertEquals(listOf(1, 2), cancelled.items.map { it.id })
        assertFalse(cancelled.isClosed)
    }

    @Test
    fun `skipping the last media left closes the editor, the others being saved`() = runTest {
        val failed = batch.copy(save = SaveRequest(listOf(draft(0), draft(1), draft(2))))
            .on(
                status(SaveStatus.Saved(0, 42)),
                status(SaveStatus.Saved(1, 43)),
                status(SaveStatus.Failed(2, IllegalStateException("no space"))),
            )

        val state = failed.on(EditorEvent.OnSaveSkip)

        assertNull(state.save)
        assertTrue(state.isClosed)
    }
}
