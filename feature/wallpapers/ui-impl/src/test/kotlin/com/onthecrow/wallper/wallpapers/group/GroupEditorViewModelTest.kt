package com.onthecrow.wallper.wallpapers.group

import kotlin.test.assertNull
import com.onthecrow.wallper.wallpapers.domain.SeriesTintNoticeMemory
import com.onthecrow.wallper.core.model.Tint
import com.onthecrow.wallper.editor.domain.CheckStorageSpaceUseCase
import com.onthecrow.wallper.editor.domain.IsMediaSupportedUseCase
import com.onthecrow.wallper.editor.domain.SeriesAdditions
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.wallpapers.domain.DeleteWallpaperUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import android.content.Intent
import com.onthecrow.wallper.blackhole.BlackHoleSettingsDestination
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.engine.BuiltInPreviews
import com.onthecrow.wallper.core.engine.LiveWallpaperController
import com.onthecrow.wallper.core.engine.WallpaperSettings
import com.onthecrow.wallper.core.engine.WallpaperSettingsSource
import com.onthecrow.wallper.core.engine.WallpaperSpec
import com.onthecrow.wallper.core.engine.WallpaperSpecSource
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.SlideTransition
import com.onthecrow.wallper.core.model.TransitionEffect
import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.wallpapers.WallpaperGroupDestination
import com.onthecrow.wallper.wallpapers.domain.GetWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpapersUseCase
import com.onthecrow.wallper.wallpapers.domain.SaveWallpaperGroupUseCase
import com.onthecrow.wallper.wallpapers.domain.SwipeHintMemory
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GroupEditorViewModelTest {

    private data class SaveCall(
        val id: Int?,
        val memberIds: List<Int>,
        val slideDuration: SlideDuration,
        val transition: SlideTransition = SlideTransition.NONE,
        val shuffle: Boolean = false,
        val tint: Tint? = null,
    )

    private val dispatcher = UnconfinedTestDispatcher()
    private val first = media(1)
    private val second = media(2)
    private val blackHole = Wallpaper.BuiltIn(3, BuiltInWallpaper.BLACK_HOLE, isActive = false)
    private val iris = SlideTransition(TransitionEffect.IRIS, durationMs = 1_500)
    private val group = Wallpaper.Group(4, listOf(second, first), SlideDuration(30_000), isActive = true, transition = iris)
    private val wallpapers = MutableStateFlow<List<Wallpaper>>(listOf(blackHole, first, second, group))
    private val saves = mutableListOf<SaveCall>()
    private var saveError: Exception? = null
    private var backNavigations = 0
    private var tintNoticeDue = true
    private val deleted = mutableListOf<Int>()
    private val unsupportedUris = mutableSetOf<String>()
    private var freeBytes = Long.MAX_VALUE
    private val additions = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    private val destinations = mutableListOf<Destination>()
    private var builtInsSupported = true
    private val appSettings = MutableStateFlow(AppSettings())
    private var hintShown = 0
    private val wallpaperSettings = MutableStateFlow(WallpaperSettings(seriesSwitch = SeriesSwitch.SHARED_GL))
    private val specRequests = mutableListOf<List<Int>>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel(groupId: Int? = null) = GroupEditorViewModel(
        destination = WallpaperGroupDestination(groupId),
        reducer = GroupEditorReducer(),
        observeWallpapersUseCase = object : ObserveWallpapersUseCase {
            override fun invoke(): Flow<List<Wallpaper>> = wallpapers
        },
        getWallpaperUseCase = object : GetWallpaperUseCase {
            override suspend fun invoke(id: Int) = wallpapers.value.firstOrNull { it.id == id }
        },
        saveWallpaperGroupUseCase = object : SaveWallpaperGroupUseCase {
            override suspend fun invoke(
                id: Int?,
                memberIds: List<Int>,
                slideDuration: SlideDuration,
                transition: SlideTransition,
                shuffle: Boolean,
                tint: Tint?,
            ): Int {
                saveError?.let { throw it }
                saves += SaveCall(id, memberIds, slideDuration, transition, shuffle, tint)
                return id ?: 10
            }
        },
        deleteWallpaperUseCase = object : DeleteWallpaperUseCase {
            override suspend fun invoke(id: Int) { deleted += id }
        },
        isMediaSupportedUseCase = object : IsMediaSupportedUseCase {
            override suspend fun invoke(uri: String) = uri !in unsupportedUris
        },
        checkStorageSpaceUseCase = object : CheckStorageSpaceUseCase {
            override suspend fun invoke(uris: List<String>) = StorageSpace(neededBytes = 100L * uris.size, availableBytes = freeBytes)
        },
        seriesAdditions = object : SeriesAdditions {
            override val added = additions
            override fun publish(wallpaperId: Int) { additions.tryEmit(wallpaperId) }
        },
        liveWallpaperController = object : LiveWallpaperController {
            override fun wallpaperPickers(): List<WallpaperPicker> = error("not used in these tests")
            override fun createPickerIntent(picker: WallpaperPicker): Intent = error("not used in these tests")
            override fun isSupported(wallpaper: BuiltInWallpaper) = builtInsSupported
            override fun isWallpaperSet(): Boolean = error("not used in these tests")
            override fun wallpaperChanges(): Flow<Unit> = error("not used in these tests")
        },
        builtInPreviews = object : BuiltInPreviews {
            override fun previews(wallpaper: BuiltInWallpaper): Flow<String> = emptyFlow()
        },
        seriesTintNoticeMemory = object : SeriesTintNoticeMemory {
            override suspend fun isDue() = tintNoticeDue
            override fun dismiss() { tintNoticeDue = false }
        },
        swipeHintMemory = object : SwipeHintMemory {
            override suspend fun isDue() = hintShown < SwipeHintMemory.SHOWS
            override fun countShown() { hintShown++ }
        },
        appSettings = object : AppSettingsSource {
            override val settings = appSettings
            override fun update(transform: (AppSettings) -> AppSettings) = appSettings.update(transform)
        },
        wallpaperSettings = object : WallpaperSettingsSource {
            override val settings = wallpaperSettings
        },
        wallpaperSpecs = object : WallpaperSpecSource {
            override suspend fun slides(ids: List<Int>): List<WallpaperSpec> {
                specRequests += ids
                return ids.map { WallpaperSpec.ProcessedVideo("video-$it", thumbnailPath = "") }
            }
        },
        navigator = object : Navigator {
            override fun navigate(destination: Destination) {
                destinations += destination
            }
            override fun navigateBack() { backNavigations++ }
        },
        dispatchersProvider = object : DispatchersProvider {
            override val main: CoroutineDispatcher = dispatcher
            override val io: CoroutineDispatcher = dispatcher
            override val default: CoroutineDispatcher = dispatcher
        },
    )

    @Test
    fun `a new group offers every wallpaper but groups, the user's own first in the list's order`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        assertEquals(listOf(2, 1, 3), viewModel.state.value.pickable.map { it.id })
        assertEquals(GroupEditorStep.ARRANGE, viewModel.state.value.step)

        appSettings.update { it.copy(mainListSort = MainListSort.OLDEST) }
        assertEquals(listOf(1, 2, 3), viewModel.state.value.pickable.map { it.id })
    }

    @Test
    fun `a built-in this device can't draw isn't offered`() = runTest(dispatcher) {
        builtInsSupported = false

        val viewModel = createViewModel()

        assertEquals(listOf(2, 1), viewModel.state.value.pickable.map { it.id })
    }

    @Test
    fun `an edited group opens with its members and time`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)

        assertEquals(listOf(2, 1), viewModel.state.value.members)
        assertEquals(SlideDuration(30_000), viewModel.state.value.slideDuration)
        assertEquals(GroupEditorStep.ARRANGE, viewModel.state.value.step)
    }

    @Test
    fun `the swipe hint shows on the first visits of the members, each counted once`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        // No members yet: nothing to swipe, not a visit.
        assertEquals(0, hintShown)

        viewModel.onEvent(GroupEditorEvent.OnWallpaperClick(1))
        viewModel.onEvent(GroupEditorEvent.OnWallpaperClick(2))
        viewModel.onEvent(GroupEditorEvent.OnPickConfirm)
        viewModel.onEvent(GroupEditorEvent.OnAddExistingClick)
        viewModel.onEvent(GroupEditorEvent.OnPickCancel)
        assertEquals(true, viewModel.state.value.showsSwipeHint)
        assertEquals(1, hintShown)

        repeat(SwipeHintMemory.SHOWS - 1) { createViewModel(groupId = 4) }
        assertEquals(SwipeHintMemory.SHOWS, hintShown)

        val late = createViewModel(groupId = 4)
        assertEquals(false, late.state.value.showsSwipeHint)
        assertEquals(SwipeHintMemory.SHOWS, hintShown)
    }

    @Test
    fun `a group deleted meanwhile has nothing to edit`() = runTest(dispatcher) {
        createViewModel(groupId = 99)

        assertEquals(1, backNavigations)
    }

    @Test
    fun `a new group is saved with its members and time, then the screen closes`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(GroupEditorEvent.OnWallpaperClick(2))
        viewModel.onEvent(GroupEditorEvent.OnWallpaperClick(3))
        viewModel.onEvent(GroupEditorEvent.OnPickConfirm)
        viewModel.onEvent(GroupEditorEvent.OnDurationPick(SlideDuration(900_000)))
        viewModel.onEvent(GroupEditorEvent.OnSaveClick)

        assertEquals(listOf(SaveCall(null, listOf(2, 3), SlideDuration(900_000))), saves)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `an edited group is saved in place`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)

        viewModel.onEvent(GroupEditorEvent.OnSaveClick)

        assertEquals(listOf(SaveCall(4, listOf(2, 1), SlideDuration(30_000), iris)), saves)
    }

    @Test
    fun `a failed save is reported and can be tried again`() = runTest(dispatcher) {
        saveError = IllegalStateException("disk full")
        val viewModel = createViewModel(groupId = 4)
        val events = mutableListOf<GroupEditorEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(GroupEditorEvent.OnSaveClick)

        assertTrue(GroupEditorEvent.OnSaveFailed in events)
        assertEquals(null, viewModel.state.value.save)
        assertEquals(0, backNavigations)

        saveError = null
        viewModel.onEvent(GroupEditorEvent.OnSaveClick)
        assertEquals(1, saves.size)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `a member's pencil opens its editor, a built-in's its settings, and the series stays`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)

        viewModel.onEvent(GroupEditorEvent.OnMemberEditClick(2))
        viewModel.onEvent(GroupEditorEvent.OnMemberSettingsClick(BuiltInWallpaper.BLACK_HOLE))

        assertEquals(listOf(EditorDestination.Edit(2), BlackHoleSettingsDestination), destinations)
        assertEquals(0, backNavigations)
    }

    @Test
    fun `the transition's step plays the members as they are, and its pick is saved`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)
        assertTrue(viewModel.state.value.offersTransitions)
        assertEquals(iris, viewModel.state.value.transition)

        viewModel.onEvent(GroupEditorEvent.OnMemberRemove(1))
        viewModel.onEvent(GroupEditorEvent.OnTransitionClick)
        assertEquals(GroupEditorStep.TRANSITION, viewModel.state.value.step)
        assertEquals(listOf(listOf(2)), specRequests)
        assertEquals(listOf(WallpaperSpec.ProcessedVideo("video-2", "")), viewModel.state.value.previewSlides)

        viewModel.onEvent(GroupEditorEvent.OnTransitionEffectPick(TransitionEffect.WIPE))
        viewModel.onEvent(GroupEditorEvent.OnTransitionDurationPick(2_000))
        viewModel.onEvent(GroupEditorEvent.OnTransitionClose)
        viewModel.onEvent(GroupEditorEvent.OnTransitionClick)
        assertEquals(listOf(listOf(2), listOf(2)), specRequests)

        viewModel.onEvent(GroupEditorEvent.OnTransitionClose)
        viewModel.onEvent(GroupEditorEvent.OnAddExistingClick)
        viewModel.onEvent(GroupEditorEvent.OnWallpaperClick(3))
        viewModel.onEvent(GroupEditorEvent.OnPickConfirm)
        viewModel.onEvent(GroupEditorEvent.OnSaveClick)
        assertEquals(
            listOf(SaveCall(4, listOf(2, 3), SlideDuration(30_000), SlideTransition(TransitionEffect.WIPE, 2_000))),
            saves,
        )
    }

    @Test
    fun `the transition's step plays only the first two members`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)
        viewModel.onEvent(GroupEditorEvent.OnAddExistingClick)
        viewModel.onEvent(GroupEditorEvent.OnWallpaperClick(3))
        viewModel.onEvent(GroupEditorEvent.OnPickConfirm)
        assertEquals(listOf(2, 1, 3), viewModel.state.value.members)

        viewModel.onEvent(GroupEditorEvent.OnTransitionClick)

        assertEquals(listOf(listOf(2, 1)), specRequests)
    }

    @Test
    fun `transitions come and go with the series that change on one GL thread`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)
        viewModel.onEvent(GroupEditorEvent.OnTransitionClick)

        wallpaperSettings.value = WallpaperSettings(seriesSwitch = SeriesSwitch.CUT)

        assertEquals(false, viewModel.state.value.offersTransitions)
        assertEquals(GroupEditorStep.ARRANGE, viewModel.state.value.step)
        viewModel.onEvent(GroupEditorEvent.OnTransitionClick)
        assertEquals(GroupEditorStep.ARRANGE, viewModel.state.value.step)
        // What the group had stays.
        viewModel.onEvent(GroupEditorEvent.OnSaveClick)
        assertEquals(iris, saves.single().transition)
    }

    @Test
    fun `media from the gallery opens the editor for this series, and what it saves joins the members`() = runTest(dispatcher) {
        unsupportedUris += "content://text"
        val viewModel = createViewModel()

        viewModel.onEvent(GroupEditorEvent.OnMediaPicked(listOf("content://a", "content://text", "content://b")))

        assertEquals(
            listOf<Destination>(EditorDestination.New(listOf("content://a", "content://b"), skipped = 1, forSeries = true)),
            destinations,
        )

        additions.tryEmit(21)
        additions.tryEmit(22)

        assertEquals(listOf(21, 22), viewModel.state.value.members)
        assertEquals(setOf(21, 22), viewModel.state.value.added)
    }

    @Test
    fun `media that can't be opened or doesn't fit opens no editor`() = runTest(dispatcher) {
        unsupportedUris += "content://text"
        val viewModel = createViewModel()
        val events = mutableListOf<GroupEditorEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(GroupEditorEvent.OnMediaPicked(listOf("content://text")))
        assertTrue(GroupEditorEvent.OnUnsupportedMediaPicked in events)

        freeBytes = 50
        viewModel.onEvent(GroupEditorEvent.OnMediaPicked(listOf("content://a")))

        assertEquals(StorageSpace(neededBytes = 100, availableBytes = 50), viewModel.state.value.spaceShort)
        assertTrue(destinations.isEmpty())
    }

    @Test
    fun `leaving a series that isn't saved deletes the wallpapers made for it, unless the user keeps them`() = runTest(dispatcher) {
        val deleting = createViewModel()
        additions.tryEmit(21)
        deleting.onEvent(GroupEditorEvent.OnCloseClick)
        assertEquals(0, backNavigations)

        deleting.onEvent(GroupEditorEvent.OnLeaveDeleteClick)

        assertEquals(listOf(21), deleted)
        assertEquals(1, backNavigations)
    }

    @Test
    fun `the wallpapers made for a series stay when the user says so, and when the series is saved`() = runTest(dispatcher) {
        val keeping = createViewModel()
        additions.tryEmit(21)
        keeping.onEvent(GroupEditorEvent.OnCloseClick)
        keeping.onEvent(GroupEditorEvent.OnLeaveKeepClick)

        assertTrue(deleted.isEmpty())
        assertEquals(1, backNavigations)
    }

    @Test
    fun `a series is saved shuffled or not, and an edited one opens as it was saved`() = runTest(dispatcher) {
        wallpapers.value = listOf(blackHole, first, second, group.copy(shuffle = true))
        val viewModel = createViewModel(groupId = 4)
        assertTrue(viewModel.state.value.shuffle)

        viewModel.onEvent(GroupEditorEvent.OnSaveClick)
        assertTrue(saves.single().shuffle)

        val other = createViewModel(groupId = 4)
        other.onEvent(GroupEditorEvent.OnShuffleClick)
        other.onEvent(GroupEditorEvent.OnSaveClick)
        assertFalse(saves.last().shuffle)
    }

    @Test
    fun `a series' tint says first what it does, and is saved with the series`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)
        viewModel.onEvent(GroupEditorEvent.OnTintClick)
        assertEquals(GroupEditorStep.TINT, viewModel.state.value.step)

        viewModel.onEvent(GroupEditorEvent.OnTintToggle)
        assertFalse(viewModel.state.value.tint.isOn)
        assertEquals(TintNotice(), viewModel.state.value.tintNotice)

        viewModel.onEvent(GroupEditorEvent.OnTintNoticeConfirm(dontShowAgain = true))
        assertTrue(viewModel.state.value.tint.isOn)
        assertFalse(tintNoticeDue)

        viewModel.onEvent(GroupEditorEvent.OnTintClose)
        viewModel.onEvent(GroupEditorEvent.OnSaveClick)
        assertEquals(Tint(0x4D000000), saves.single().tint)

        // Not asked again, here or in the next series.
        val next = createViewModel(groupId = 4)
        next.onEvent(GroupEditorEvent.OnTintToggle)
        assertTrue(next.state.value.tint.isOn)
    }

    @Test
    fun `an edited series opens with its tint, and without one saves none`() = runTest(dispatcher) {
        wallpapers.value = listOf(blackHole, first, second, group.copy(tint = Tint(0x8000FF00.toInt())))
        val viewModel = createViewModel(groupId = 4)

        assertEquals(Tint(0x8000FF00.toInt()), viewModel.state.value.tint.tint)

        viewModel.onEvent(GroupEditorEvent.OnTintToggle)
        viewModel.onEvent(GroupEditorEvent.OnSaveClick)
        assertNull(saves.single().tint)
    }

    @Test
    fun `the transition's step plays the members through the series' tint`() = runTest(dispatcher) {
        tintNoticeDue = false
        val viewModel = createViewModel(groupId = 4)
        viewModel.onEvent(GroupEditorEvent.OnTintToggle)

        viewModel.onEvent(GroupEditorEvent.OnTransitionClick)

        val slides = viewModel.state.value.previewSlides.orEmpty()
        assertEquals(2, slides.size)
        assertTrue(slides.all { (it as WallpaperSpec.ProcessedVideo).tint == Tint(0x4D000000) })
    }

    @Test
    fun `close leaves without saving`() = runTest(dispatcher) {
        val viewModel = createViewModel(groupId = 4)

        viewModel.onEvent(GroupEditorEvent.OnCloseClick)

        assertEquals(1, backNavigations)
        assertEquals(emptyList(), saves)
    }

    private fun media(id: Int) = Wallpaper.Media(
        id = id,
        type = MediaType.VIDEO,
        originalPath = "original-$id",
        thumbnailPath = "thumbnail-$id",
        crop = CropRect(0, 0, 10, 10),
        clip = ClipRange(0, 1000),
        mediaInfo = MediaInfo(10, 10, 0, 1000),
        isActive = false,
    )
}
