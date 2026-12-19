package com.onthecrow.wallper.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.haptics.Haptics
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.Framing
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.editor.domain.CheckStorageSpaceUseCase
import com.onthecrow.wallper.editor.domain.DiscardPreparedMediaUseCase
import com.onthecrow.wallper.editor.domain.IsMediaSupportedUseCase
import com.onthecrow.wallper.editor.domain.PrepareMediaUseCase
import com.onthecrow.wallper.editor.domain.PrepareSavedMediaUseCase
import com.onthecrow.wallper.editor.domain.ProcessingInfoMemory
import com.onthecrow.wallper.editor.domain.SaveWallpaperUseCase
import com.onthecrow.wallper.editor.domain.SeriesAdditions
import com.onthecrow.wallper.editor.domain.model.EditedWallpaper
import com.onthecrow.wallper.editor.domain.model.ExportStatus
import com.onthecrow.wallper.editor.domain.model.PreparedMedia
import com.onthecrow.wallper.editor.domain.model.SaveStatus
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.editor.domain.model.WallpaperDraft
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val savedMedia = PreparedMedia(
        path = "originals/a",
        type = MediaType.VIDEO,
        mediaInfo = MediaInfo(1920, 1080, 0, 10_000),
        edited = EditedWallpaper(id = 4, thumbnailPath = "thumbnails/a", crop = CropRect(0, 0, 50, 100), clip = ClipRange(2_000, 6_000)),
    )
    private val crop = CropRect(0, 0, 100, 200)
    private val framings = mapOf(0 to Framing(crop))
    private val wholeVideo = ClipRange(0, 10_000)

    /** Uris that can't be copied. */
    private val broken = mutableSetOf<String>()

    /** Holds the copying of a uri up until it completes. */
    private val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
    private val prepared = mutableListOf<Pair<String, Int>>()
    private val preparedSaved = mutableListOf<Int>()
    private val unsupported = mutableSetOf<String>()
    private var freeBytes = Long.MAX_VALUE

    /** What a save sends, by the number of the save. */
    private var saves: List<Flow<SaveStatus>> = listOf(flowOf(SaveStatus.Saved(0, 42), SaveStatus.Done))
    private val saveCalls = mutableListOf<Pair<List<WallpaperDraft>, Set<Int>>>()
    private val activates = mutableListOf<Boolean>()
    private val published = mutableListOf<Int>()
    private val memory = FakeProcessingInfoMemory()
    private var backNavigations = 0
    private var discards = 0
    private val discardedSlots = mutableListOf<Int>()
    private var ticks = 0

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** What copying [uri] into [slot] gives. */
    private fun media(uri: String, slot: Int) =
        PreparedMedia("temp/$slot/media", MediaType.VIDEO, MediaInfo(1920, 1080, 0, 10_000), slot = slot, thumbnailPath = uri)

    private fun createViewModel(destination: EditorDestination = EditorDestination.New("content://video")) = EditorViewModel(
        destination = destination,
        reducer = EditorReducer(),
        prepareMediaUseCase = object : PrepareMediaUseCase {
            override suspend fun invoke(uri: String, slot: Int): Result<PreparedMedia> {
                prepared += uri to slot
                gates[uri]?.await()
                return if (uri in broken) Result.failure(IllegalStateException("broken file")) else Result.success(media(uri, slot))
            }
        },
        prepareSavedMediaUseCase = object : PrepareSavedMediaUseCase {
            override suspend fun invoke(wallpaperId: Int, slot: Int): Result<PreparedMedia> {
                preparedSaved += wallpaperId
                return Result.success(savedMedia.copy(slot = slot))
            }
        },
        saveWallpaperUseCase = object : SaveWallpaperUseCase {
            override fun invoke(drafts: List<WallpaperDraft>, exported: Set<Int>, activate: Boolean): Flow<SaveStatus> {
                saveCalls += drafts to exported
                activates += activate
                return saves[(saveCalls.size - 1).coerceAtMost(saves.lastIndex)]
            }
        },
        discardPreparedMediaUseCase = object : DiscardPreparedMediaUseCase {
            override fun invoke() { discards++ }
            override fun invoke(slot: Int) { discardedSlots += slot }
        },
        isMediaSupportedUseCase = object : IsMediaSupportedUseCase {
            override suspend fun invoke(uri: String) = uri !in unsupported
        },
        checkStorageSpaceUseCase = object : CheckStorageSpaceUseCase {
            override suspend fun invoke(uris: List<String>) = StorageSpace(neededBytes = 100L * uris.size, availableBytes = freeBytes)
        },
        processingInfoMemory = memory,
        seriesAdditions = object : SeriesAdditions {
            override val added: Flow<Int> = emptyFlow()
            override fun publish(wallpaperId: Int) { published += wallpaperId }
        },
        haptics = object : Haptics {
            override fun tick() { ticks++ }
        },
        navigator = object : Navigator {
            override fun navigate(destination: Destination) = Unit
            override fun navigateBack() { backNavigations++ }
        },
    )

    private fun batch(vararg uris: String) = createViewModel(EditorDestination.New(uris.toList()))

    private val EditorViewModel.draft get() = saveCalls.last().first.single()

    @Test
    fun `the bar's back leaves without saving, and the bar says whether the wallpaper is new`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.isNew)

        viewModel.onEvent(EditorEvent.OnCloseClick)

        assertEquals(1, backNavigations)
        assertNull(viewModel.state.value.save)
        assertFalse(createViewModel(EditorDestination.Edit(wallpaperId = 7)).state.value.isNew)
    }

    @Test
    fun `the picture snapping level ticks`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnCropSnapped)
        viewModel.onEvent(EditorEvent.OnCropSnapped)

        assertEquals(2, ticks)
    }

    @Test
    fun `picked media is prepared on start, after what an earlier edit left is cleared`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        assertEquals(media("content://video", 0), viewModel.state.value.media)
        assertEquals(wholeVideo, viewModel.state.value.trim)
        assertEquals(1, discards)
    }

    @Test
    fun `several picked together are prepared one after another, each in its slot`() = runTest(dispatcher) {
        val second = CompletableDeferred<Unit>()
        gates["content://b"] = second

        val viewModel = batch("content://a", "content://b", "content://c")

        assertEquals(listOf("content://a" to 0, "content://b" to 1), prepared)
        assertEquals(listOf(true, false, false), viewModel.state.value.items.map { it.media != null })
        assertFalse(viewModel.state.value.canSave)

        second.complete(Unit)

        assertEquals(listOf(0, 1, 2), viewModel.state.value.items.mapNotNull { it.media?.slot })
        assertTrue(viewModel.state.value.canSave)
    }

    @Test
    fun `one of several that can't be copied is left out, with what was copied of it`() = runTest(dispatcher) {
        broken += "content://b"

        val viewModel = batch("content://a", "content://b", "content://c")

        assertEquals(listOf(0, 2), viewModel.state.value.items.map { it.id })
        assertEquals(1, viewModel.state.value.skipped)
        assertEquals(listOf(1), discardedSlots)
        assertNull(viewModel.state.value.exportStatus)
    }

    @Test
    fun `the editor says how many of the picked media it wasn't given`() = runTest(dispatcher) {
        val viewModel = createViewModel(EditorDestination.New(listOf("content://a"), skipped = 2))

        assertEquals(2, viewModel.state.value.skipped)
    }

    @Test
    fun `a media taken out of the list takes its copy with it, also one still waiting or being copied`() = runTest(dispatcher) {
        val second = CompletableDeferred<Unit>()
        gates["content://b"] = second
        val viewModel = batch("content://a", "content://b", "content://c", "content://d")

        viewModel.onEvent(EditorEvent.OnItemRemove(0))
        viewModel.onEvent(EditorEvent.OnItemRemove(1))
        viewModel.onEvent(EditorEvent.OnItemRemove(2))
        second.complete(Unit)

        assertEquals(listOf(3), viewModel.state.value.items.map { it.id })
        // The third was never copied; the second's copy went again once it was made.
        assertEquals(listOf("content://a" to 0, "content://b" to 1, "content://d" to 3), prepared)
        assertEquals(listOf(0, 1, 2, 1), discardedSlots)
    }

    @Test
    fun `more media picked from the list joins and is prepared, without what can't be opened`() = runTest(dispatcher) {
        unsupported += "content://text"
        val viewModel = batch("content://a", "content://b")

        viewModel.onEvent(EditorEvent.OnMediaPicked(listOf("content://c", "content://text")))

        assertEquals(listOf(0, 1, 2), viewModel.state.value.items.map { it.id })
        assertEquals(media("content://c", 2), viewModel.state.value.items.last().media)
        assertEquals(1, viewModel.state.value.skipped)
    }

    @Test
    fun `more media that doesn't fit is refused`() = runTest(dispatcher) {
        freeBytes = 50
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnMediaPicked(listOf("content://b")))

        assertEquals(EditorQuestion.NoSpace(StorageSpace(100, 50)), viewModel.state.value.question)
        assertEquals(1, viewModel.state.value.items.size)
        assertEquals(1, prepared.size)
    }

    @Test
    fun `a saved wallpaper is opened by its id, with its trim`() = runTest(dispatcher) {
        val viewModel = createViewModel(EditorDestination.Edit(wallpaperId = 4))

        assertEquals(listOf(4), preparedSaved)
        assertEquals(savedMedia, viewModel.state.value.media)
        assertEquals(ClipRange(2_000, 6_000), viewModel.state.value.trim)
        assertTrue(prepared.isEmpty())
    }

    @Test
    fun `several saved wallpapers open together, each in a slot of its own, with a list and nothing to add`() = runTest(dispatcher) {
        val viewModel = createViewModel(EditorDestination.Edit(listOf(4, 9)))

        assertEquals(listOf(4, 9), preparedSaved)
        assertEquals(listOf(0, 1), viewModel.state.value.items.mapNotNull { it.media?.slot })
        assertTrue(viewModel.state.value.hasList)
        assertTrue(viewModel.state.value.isBatch)

        viewModel.onEvent(EditorEvent.OnMediaPicked(listOf("content://b")))

        assertEquals(2, viewModel.state.value.items.size)
        assertTrue(prepared.isEmpty())
        assertFalse(createViewModel(EditorDestination.Edit(wallpaperId = 4)).state.value.hasList)
    }

    @Test
    fun `failed preparation shows the error, and dismissing it goes back, there is nothing to edit`() = runTest(dispatcher) {
        broken += "content://video"
        val viewModel = createViewModel()

        assertIs<ExportStatus.Error>(viewModel.state.value.exportStatus)
        assertEquals(0, backNavigations)

        viewModel.onEvent(EditorEvent.OnErrorDismiss)

        assertEquals(1, backNavigations)
    }

    @Test
    fun `a preview that can't play shows the error and goes back once it is closed`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnPreviewFailed(0, IllegalStateException("file gone")))

        assertIs<ExportStatus.Error>(viewModel.state.value.exportStatus)
        assertEquals(0, backNavigations)

        viewModel.onEvent(EditorEvent.OnErrorDismiss)

        assertEquals(1, backNavigations)
    }

    @Test
    fun `closing the editor discards its copies of the media`() = runTest(dispatcher) {
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = createViewModel() as T
        }
        ViewModelProvider(store, factory)[EditorViewModel::class.java]

        assertEquals(1, discards)
        store.clear()

        assertEquals(2, discards)
    }

    @Test
    fun `save keeps the trimmed part and goes back on success`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.onEvent(EditorEvent.OnTrimChange(ClipRange(1_000, 5_000)))

        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertEquals(
            WallpaperDraft(0, media("content://video", 0), Framing(crop), ClipRange(1_000, 5_000), process = false, tint = null),
            viewModel.draft,
        )
        assertEquals(1, saveCalls.size)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `save without moving the handles keeps the whole video`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertEquals(wholeVideo, viewModel.draft.clip)
    }

    @Test
    fun `an edit saves over the wallpaper it opened`() = runTest(dispatcher) {
        val viewModel = createViewModel(EditorDestination.Edit(wallpaperId = 4))

        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertEquals(savedMedia, viewModel.draft.media)
        assertEquals(ClipRange(2_000, 6_000), viewModel.draft.clip)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `the picked tint is saved with the wallpaper`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.onEvent(EditorEvent.OnTintToggle)
        viewModel.onEvent(EditorEvent.OnTintColorChange(HsvColor(hue = 120f, saturation = 1f, value = 1f, alpha = 128 / 255f)))

        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertEquals(Tint(0x8000FF00.toInt()), viewModel.draft.tint)
    }

    @Test
    fun `the first switch to optimised waits for OK on the explanation, then saves optimised`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnOptimisedToggle)
        assertFalse(viewModel.state.value.isOptimised)
        assertEquals(1, memory.marks)

        viewModel.onEvent(EditorEvent.OnProcessingInfoConfirm)
        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertTrue(viewModel.draft.process)
    }

    @Test
    fun `an explanation seen before doesn't hold the switch, and the question mark counts as seen`() = runTest(dispatcher) {
        memory.seen = true
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnOptimisedToggle)
        assertTrue(viewModel.state.value.isOptimised)
        assertEquals(0, memory.marks)

        viewModel.onEvent(EditorEvent.OnProcessingInfoClick)
        assertEquals(1, memory.marks)
    }

    @Test
    fun `several media are saved together only after the editor asked, each with its settings`() = runTest(dispatcher) {
        saves = listOf(flowOf(SaveStatus.Saved(0, 42), SaveStatus.Saved(1, 43), SaveStatus.Done))
        val viewModel = batch("content://a", "content://b")
        viewModel.onEvent(EditorEvent.OnItemClick(1))
        viewModel.onEvent(EditorEvent.OnTrimChange(ClipRange(1_000, 5_000)))

        viewModel.onEvent(EditorEvent.OnSaveClick(mapOf(0 to Framing(crop), 1 to Framing(crop))))
        assertTrue(saveCalls.isEmpty())
        viewModel.onEvent(EditorEvent.OnSaveConfirm)

        assertEquals(listOf(wholeVideo, ClipRange(1_000, 5_000)), saveCalls.single().first.map { it.clip })
        assertEquals(1, backNavigations)
    }

    @Test
    fun `wallpapers made for a series aren't made active, and the series is told of each`() = runTest(dispatcher) {
        saves = listOf(flowOf(SaveStatus.Saved(0, 42), SaveStatus.Saved(1, 43), SaveStatus.Done))
        val viewModel = createViewModel(EditorDestination.New(listOf("content://a", "content://b"), forSeries = true))

        viewModel.onEvent(EditorEvent.OnSaveClick(mapOf(0 to Framing(crop), 1 to Framing(crop))))
        viewModel.onEvent(EditorEvent.OnSaveConfirm)

        assertEquals(listOf(false), activates)
        assertEquals(listOf(42, 43), published)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `wallpapers of their own tell no series`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertEquals(listOf(true), activates)
        assertTrue(published.isEmpty())
    }

    @Test
    fun `leaving several media asks first`() = runTest(dispatcher) {
        val viewModel = batch("content://a", "content://b")

        viewModel.onEvent(EditorEvent.OnCloseClick)
        assertEquals(0, backNavigations)

        viewModel.onEvent(EditorEvent.OnDiscardConfirm)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `an export that is made doesn't start the save again, and a retry keeps it`() = runTest(dispatcher) {
        saves = listOf(
            flowOf(SaveStatus.Exported(0), SaveStatus.Failed(1, IllegalStateException("encoder"))),
            flowOf(SaveStatus.Saved(0, 42), SaveStatus.Done),
        )
        val viewModel = batch("content://a", "content://b")
        viewModel.onEvent(EditorEvent.OnSaveClick(mapOf(0 to Framing(crop), 1 to Framing(crop))))
        viewModel.onEvent(EditorEvent.OnSaveConfirm)

        assertEquals(1, saveCalls.size)
        assertIs<EditorQuestion.SaveFailed>(viewModel.state.value.question)
        assertEquals(0, backNavigations)

        viewModel.onEvent(EditorEvent.OnSaveSkip)

        assertEquals(2, saveCalls.size)
        assertEquals(listOf(0), saveCalls.last().first.map { it.id })
        assertEquals(setOf(0), saveCalls.last().second)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `a failed save stays on the screen and can be tried again`() = runTest(dispatcher) {
        saves = listOf(flowOf(SaveStatus.Failed(0, IllegalStateException("encoder"))))
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertIs<EditorQuestion.SaveFailed>(viewModel.state.value.question)
        assertEquals(0, backNavigations)

        viewModel.onEvent(EditorEvent.OnSaveRetry)
        assertEquals(2, saveCalls.size)

        viewModel.onEvent(EditorEvent.OnQuestionDismiss)
        assertNull(viewModel.state.value.save)
        viewModel.onEvent(EditorEvent.OnSaveClick(framings))
        assertEquals(3, saveCalls.size)
    }

    @Test
    fun `a save that throws shows the error instead of hanging`() = runTest(dispatcher) {
        saves = listOf(
            flow {
                emit(SaveStatus.Exporting(0, 1, 1, ExportStatus.InProgress(10)))
                throw IllegalStateException("database")
            },
        )
        val viewModel = createViewModel()

        viewModel.onEvent(EditorEvent.OnSaveClick(framings))

        assertIs<ExportStatus.Error>(viewModel.state.value.exportStatus)
        assertNull(viewModel.state.value.save)
        assertEquals(0, backNavigations)
    }

    @Test
    fun `cancel stops the export and keeps the editor open`() = runTest(dispatcher) {
        var stopped = false
        saves = listOf(
            flow {
                emit(SaveStatus.Exporting(0, 1, 1, ExportStatus.InProgress(10)))
                try {
                    awaitCancellation()
                } finally {
                    stopped = true
                }
            },
        )
        val viewModel = createViewModel()
        viewModel.onEvent(EditorEvent.OnSaveClick(framings))
        assertEquals(ExportStatus.InProgress(10), viewModel.state.value.exportStatus)

        viewModel.onEvent(EditorEvent.OnExportCancel)

        assertTrue(stopped)
        assertNull(viewModel.state.value.exportStatus)
        assertNull(viewModel.state.value.save)
        assertEquals(0, backNavigations)
    }

    private class FakeProcessingInfoMemory : ProcessingInfoMemory {
        var seen = false
        var marks = 0

        override suspend fun isSeen() = seen

        override fun markSeen() {
            marks++
        }
    }
}
