package com.onthecrow.wallper.wallpapers

import android.content.Intent
import com.onthecrow.wallper.blackhole.BlackHoleSettingsDestination
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.core.engine.BuiltInPreviews
import com.onthecrow.wallper.core.engine.LiveWallpaperController
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.core.model.ClipRange
import com.onthecrow.wallper.core.model.CropRect
import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.core.model.MediaType
import com.onthecrow.wallper.core.model.SlideDuration
import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.editor.EditorDestination
import com.onthecrow.wallper.editor.domain.CheckStorageSpaceUseCase
import com.onthecrow.wallper.editor.domain.IsMediaSupportedUseCase
import com.onthecrow.wallper.editor.domain.model.StorageSpace
import com.onthecrow.wallper.series.WallpaperGroupDestination
import com.onthecrow.wallper.settings.SettingsDestination
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.wallpapers.domain.ActivateWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.CancelCatalogDownloadUseCase
import com.onthecrow.wallper.wallpapers.domain.ResumeCatalogDownloadsUseCase
import com.onthecrow.wallper.wallpapers.domain.CatalogNoticeMemory
import com.onthecrow.wallper.wallpapers.domain.DownloadCatalogWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveCatalogUseCase
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.domain.model.CatalogEntry
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import com.onthecrow.wallper.wallpapers.domain.DeleteWallpaperUseCase
import com.onthecrow.wallper.wallpapers.domain.MakeSeriesPictureUseCase
import com.onthecrow.wallper.wallpapers.domain.ObserveWallpapersUseCase
import com.onthecrow.wallper.wallpapers.domain.model.Wallpaper
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListGrouping
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.model.ListEntry
import com.onthecrow.wallper.wallpapers.model.ListSection
import com.onthecrow.wallper.wallpapers.model.SelectionEdit
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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
class WallpapersViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val wallpapers = MutableStateFlow<List<Wallpaper>>(listOf(wallpaper(id = 1, type = MediaType.VIDEO)))
    private val activated = mutableListOf<Int>()
    private val deleted = mutableListOf<Int>()
    private val navigator = FakeNavigator()
    private val previews = FakeBuiltInPreviews()
    private val seriesPictures = FakeSeriesPictures()
    private var mediaSupported = true
    private val unsupportedUris = mutableSetOf<String>()
    private var freeBytes = Long.MAX_VALUE
    private var builtInsSupported = true
    /** Most tests are of the list in its sections, by source. */
    private val sectioned = AppSettings(mainListGrouping = MainListGrouping.SOURCE)
    private val appSettings = MutableStateFlow(sectioned)
    private var wallpaperSet = false
    private var wallpaperChecks = 0
    private val wallpaperChanges = MutableSharedFlow<Unit>()
    private val catalog = MutableStateFlow<List<CatalogEntry>?>(emptyList())
    private var catalogFailure: Exception? = null
    private val downloads = mutableListOf<Pair<String, Float>>()
    private val cancels = mutableListOf<String>()
    private var resumes = 0
    private var noticeDue = true
    private var online = true

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel() = WallpapersViewModel(
        reducer = WallpapersReducer(),
        observeWallpapersUseCase = object : ObserveWallpapersUseCase {
            override fun invoke(): Flow<List<Wallpaper>> = wallpapers
        },
        observeCatalogUseCase = object : ObserveCatalogUseCase {
            override fun invoke(): Flow<List<CatalogEntry>?> =
                catalogFailure?.let { failure -> flow { throw failure } } ?: catalog
        },
        downloadCatalogWallpaperUseCase = object : DownloadCatalogWallpaperUseCase {
            override fun invoke(wallpaper: CatalogWallpaper, screenAspectRatio: Float): Boolean {
                downloads += wallpaper.id to screenAspectRatio
                return online
            }
        },
        cancelCatalogDownloadUseCase = object : CancelCatalogDownloadUseCase {
            override fun invoke(id: String) {
                cancels += id
            }
        },
        resumeCatalogDownloadsUseCase = object : ResumeCatalogDownloadsUseCase {
            override fun invoke() {
                resumes++
            }
        },
        catalogNoticeMemory = object : CatalogNoticeMemory {
            override suspend fun isDue() = noticeDue
            override fun dismiss() {
                noticeDue = false
            }
        },
        activateWallpaperUseCase = object : ActivateWallpaperUseCase {
            override suspend fun invoke(id: Int) { activated += id }
        },
        deleteWallpaperUseCase = object : DeleteWallpaperUseCase {
            override suspend fun invoke(id: Int) { deleted += id }
        },
        isMediaSupportedUseCase = object : IsMediaSupportedUseCase {
            override suspend fun invoke(uri: String) = mediaSupported && uri !in unsupportedUris
        },
        checkStorageSpaceUseCase = object : CheckStorageSpaceUseCase {
            override suspend fun invoke(uris: List<String>) = StorageSpace(neededBytes = 100L * uris.size, availableBytes = freeBytes)
        },
        liveWallpaperController = object : LiveWallpaperController {
            override fun wallpaperPickers(): List<WallpaperPicker> = error("not used in these tests")
            override fun createPickerIntent(picker: WallpaperPicker): Intent = error("not used in these tests")
            override fun isSupported(wallpaper: BuiltInWallpaper) = builtInsSupported
            override fun isWallpaperSet(): Boolean {
                wallpaperChecks++
                return wallpaperSet
            }
            override fun wallpaperChanges(): Flow<Unit> = wallpaperChanges
        },
        builtInPreviews = previews,
        makeSeriesPictureUseCase = seriesPictures,
        appSettings = object : AppSettingsSource {
            override val settings = appSettings
            override fun update(transform: (AppSettings) -> AppSettings) = appSettings.update(transform)
        },
        navigator = navigator,
        dispatchersProvider = TestDispatchers(dispatcher),
    )

    @Test
    fun `the title knows whether Wallper is the wallpaper, again on resume and whenever it changes`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        assertEquals(false, viewModel.state.value.isWallpaperSet)

        // Set in the system's picker: the screen resumes.
        wallpaperSet = true
        viewModel.onEvent(WallpapersEvent.OnResume)
        assertEquals(true, viewModel.state.value.isWallpaperSet)

        wallpaperSet = false
        wallpaperChanges.emit(Unit)
        assertEquals(false, viewModel.state.value.isWallpaperSet)
        assertEquals(3, wallpaperChecks)
    }

    @Test
    fun `a series of one shows its member's picture and edits open its members`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        wallpapers.value = listOf(group(id = 7, wallpaper(id = 1, type = MediaType.VIDEO)))
        viewModel.onEvent(WallpapersEvent.OnSelectionEditClick(SelectionEdit.Group(7)))

        assertEquals(
            listOf(WallpaperItem(7, "thumbnail-1", true, isGroup = true, cover = listOf(WallpaperItem(1, "thumbnail-1", false)))),
            viewModel.state.value.items,
        )
        assertEquals(listOf(7 to listOf<String?>("thumbnail-1")), seriesPictures.requests)
        assertEquals(listOf<Destination>(WallpaperGroupDestination(7)), navigator.destinations)
    }

    @Test
    fun `a series' picture is made of its first four members' once the built-ins' previews are in`() = runTest(dispatcher) {
        wallpapers.value = listOf(group(id = 7, builtIn(id = 5), *(1..4).map { wallpaper(it, MediaType.VIDEO) }.toTypedArray()))
        val viewModel = createViewModel()

        assertTrue(seriesPictures.requests.isEmpty())
        assertEquals(null, viewModel.state.value.items.single().picturePath)

        previews.paths.emit("previews/black_hole_1.png")
        assertEquals(
            listOf(7 to listOf<String?>("previews/black_hole_1.png", "thumbnail-1", "thumbnail-2", "thumbnail-3")),
            seriesPictures.requests,
        )
        assertEquals("series-7", viewModel.state.value.items.single().picturePath)

        // Made again only when what it shows changes.
        wallpapers.value = listOf(group(id = 7, builtIn(id = 5), *(1..4).map { wallpaper(it, MediaType.VIDEO) }.toTypedArray(), isActive = false))
        assertEquals(1, seriesPictures.requests.size)
        previews.paths.emit("previews/black_hole_2.png")
        assertEquals(listOf("previews/black_hole_2.png", "thumbnail-1", "thumbnail-2", "thumbnail-3"), seriesPictures.requests.last().second)
    }

    @Test
    fun `a built-in this device can't draw leaves its part of a series' picture empty`() = runTest(dispatcher) {
        builtInsSupported = false
        wallpapers.value = listOf(group(id = 7, builtIn(id = 5), wallpaper(id = 1, type = MediaType.VIDEO)))

        createViewModel()

        assertEquals(listOf(7 to listOf(null, "thumbnail-1")), seriesPictures.requests)
        assertEquals(emptyList(), previews.requests)
    }

    @Test
    fun `a new series opens an empty group`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnAddClick)
        viewModel.onEvent(WallpapersEvent.OnAddSeriesClick)

        assertEquals(listOf<Destination>(WallpaperGroupDestination()), navigator.destinations)
        assertEquals(false, viewModel.state.value.isAddDialogShown)
    }

    @Test
    fun `wallpapers are shown with the thumbnail for videos`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        assertEquals(listOf(WallpaperItem(1, "thumbnail-1", false)), viewModel.state.value.items)

        wallpapers.value = listOf(wallpaper(id = 2, type = MediaType.IMAGE))
        assertEquals(listOf(WallpaperItem(2, "original-2", false, isPicture = true)), viewModel.state.value.items)
    }

    @Test
    fun `an optimised video shows its thumbnail and can't be edited`() = runTest(dispatcher) {
        wallpapers.value = listOf(Wallpaper.ProcessedVideo(id = 3, path = "processed-3", thumbnailPath = "thumbnail-3", isActive = true))

        val viewModel = createViewModel()

        assertEquals(listOf(WallpaperItem(3, "thumbnail-3", true, isOptimised = true)), viewModel.state.value.items)
    }

    @Test
    fun `edit opens the editor on the selected wallpapers, one or several together`() = runTest(dispatcher) {
        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), wallpaper(id = 2, type = MediaType.IMAGE))
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnSelectionStart(1))
        viewModel.onEvent(WallpapersEvent.OnSelectionEditClick(viewModel.state.value.selectionEdit!!))
        viewModel.onEvent(WallpapersEvent.OnSelectAllClick)
        viewModel.onEvent(WallpapersEvent.OnSelectionEditClick(viewModel.state.value.selectionEdit!!))

        // Newest first, as the list has them.
        assertEquals(listOf<Destination>(EditorDestination.Edit(1), EditorDestination.Edit(listOf(2, 1))), navigator.destinations)
        // Still selected, for when the editor closes.
        assertEquals(setOf(1, 2), viewModel.state.value.selection)
    }

    @Test
    fun `click activates`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnWallpaperClick(1))

        assertEquals(listOf(1), activated)
    }

    @Test
    fun `delete asks first and removes only once confirmed`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnSelectionDeleteClick(listOf(1, 2)))
        assertEquals(listOf(1, 2), viewModel.state.value.deleteCandidates)
        assertEquals(emptyList(), deleted)

        viewModel.onEvent(WallpapersEvent.OnDeleteConfirm(listOf(1, 2)))
        assertEquals(listOf(1, 2), deleted)
        assertEquals(emptyList(), viewModel.state.value.deleteCandidates)
    }

    @Test
    fun `a dismissed delete removes nothing`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnSelectionDeleteClick(listOf(1)))
        viewModel.onEvent(WallpapersEvent.OnDeleteDismiss)

        assertEquals(emptyList(), deleted)
        assertEquals(emptyList(), viewModel.state.value.deleteCandidates)
    }

    @Test
    fun `a built-in shows a placeholder until its preview is rendered, then follows new ones`() = runTest(dispatcher) {
        wallpapers.value = listOf(builtIn(id = 5), wallpaper(id = 1, type = MediaType.VIDEO))
        val viewModel = createViewModel()

        // The user's first.
        assertEquals(
            listOf(
                WallpaperItem(1, "thumbnail-1", false),
                WallpaperItem(5, null, false, BuiltInWallpaper.BLACK_HOLE),
            ),
            viewModel.state.value.items,
        )

        previews.paths.emit("previews/black_hole_1.png")
        assertEquals("previews/black_hole_1.png", viewModel.state.value.items.last().picturePath)

        wallpapers.value = listOf(builtIn(id = 5, isActive = true), wallpaper(id = 1, type = MediaType.VIDEO))
        assertEquals(
            WallpaperItem(5, "previews/black_hole_1.png", true, BuiltInWallpaper.BLACK_HOLE),
            viewModel.state.value.items.last(),
        )

        // Its settings changed the picture, e.g. on the settings screen above the list.
        previews.paths.emit("previews/black_hole_2.png")
        assertEquals("previews/black_hole_2.png", viewModel.state.value.items.last().picturePath)
        assertEquals(listOf(BuiltInWallpaper.BLACK_HOLE), previews.requests)
    }

    @Test
    fun `a preview that can't be rendered leaves the placeholder`() = runTest(dispatcher) {
        wallpapers.value = listOf(builtIn(id = 5))
        val viewModel = createViewModel()

        assertEquals(listOf(WallpaperItem(5, null, false, BuiltInWallpaper.BLACK_HOLE)), viewModel.state.value.items)
    }

    @Test
    fun `a built-in this device can't draw is hidden`() = runTest(dispatcher) {
        builtInsSupported = false
        wallpapers.value = listOf(builtIn(id = 5), wallpaper(id = 1, type = MediaType.VIDEO))
        val viewModel = createViewModel()

        assertEquals(listOf(WallpaperItem(1, "thumbnail-1", false)), viewModel.state.value.items)
        assertEquals(emptyList(), previews.requests)
    }

    @Test
    fun `a folded section keeps only the active wallpaper`() = runTest(dispatcher) {
        wallpapers.value = listOf(builtIn(id = 5), wallpaper(id = 1, type = MediaType.VIDEO), wallpaper(id = 2, type = MediaType.IMAGE))
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnSectionClick(ListSection.COLLECTION))
        assertTrue(appSettings.value.collectionCollapsed)
        assertEquals(listOf(2, 1), viewModel.state.value.items.map { it.id })
        assertTrue(ListEntry.Header(ListSection.COLLECTION, isCollapsed = true) in viewModel.state.value.entries)

        wallpapers.value = listOf(builtIn(id = 5, isActive = true), wallpaper(id = 1, type = MediaType.VIDEO), wallpaper(id = 2, type = MediaType.IMAGE))
        assertEquals(listOf(2, 1, 5), viewModel.state.value.items.map { it.id })

        viewModel.onEvent(WallpapersEvent.OnSectionClick(ListSection.MINE))
        assertEquals(listOf(5), viewModel.state.value.items.map { it.id })

        viewModel.onEvent(WallpapersEvent.OnSectionClick(ListSection.MINE))
        viewModel.onEvent(WallpapersEvent.OnSectionClick(ListSection.COLLECTION))
        assertEquals(listOf(2, 1, 5), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun `each section has its title, and with none of the user's own a card says how to make one`() = runTest(dispatcher) {
        wallpapers.value = listOf(builtIn(id = 5))
        val viewModel = createViewModel()

        assertEquals(
            listOf(
                ListEntry.Header(ListSection.MINE, isCollapsed = false),
                ListEntry.NoneOfMine,
                ListEntry.Header(ListSection.COLLECTION, isCollapsed = false),
                ListEntry.Card(WallpaperItem(5, null, false, BuiltInWallpaper.BLACK_HOLE)),
            ),
            viewModel.state.value.entries,
        )
    }

    @Test
    fun `the user's own come newest first, or oldest first`() = runTest(dispatcher) {
        val video = wallpaper(id = 1, type = MediaType.VIDEO)
        wallpapers.value = listOf(video, wallpaper(id = 3, type = MediaType.IMAGE), group(id = 7, video, isActive = false), builtIn(id = 5))
        val viewModel = createViewModel()
        assertEquals(listOf(7, 3, 1, 5), viewModel.state.value.items.map { it.id })

        viewModel.onEvent(WallpapersEvent.OnSortPick(MainListSort.OLDEST))

        assertEquals(MainListSort.OLDEST, appSettings.value.mainListSort)
        assertEquals(MainListSort.OLDEST, viewModel.state.value.view.sort)
        assertEquals(listOf(1, 3, 7, 5), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun `the list isn't grouped unless the user groups it`() = runTest(dispatcher) {
        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), builtIn(id = 5))
        catalog.value = listOf(entry("a"))
        appSettings.value = AppSettings()
        val viewModel = createViewModel()

        assertTrue(viewModel.state.value.entries.all { it is ListEntry.Card })
        assertEquals(listOf("5", "1", "catalog:a"), viewModel.state.value.items.map { it.key.toString() })
    }

    @Test
    fun `ungrouped, the list is one without titles, and a folded collection's catalog is asked for`() = runTest(dispatcher) {
        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), builtIn(id = 5))
        catalog.value = listOf(entry("a"))
        appSettings.value = sectioned.copy(collectionCollapsed = true)
        val viewModel = createViewModel()
        assertEquals(0, catalog.subscriptionCount.value)

        viewModel.onEvent(WallpapersEvent.OnGroupingPick(MainListGrouping.NONE))

        assertEquals(MainListGrouping.NONE, appSettings.value.mainListGrouping)
        assertEquals(MainListGrouping.NONE, viewModel.state.value.view.grouping)
        assertTrue(viewModel.state.value.entries.none { it is ListEntry.Header })
        assertEquals(listOf("5", "1", "catalog:a"), viewModel.state.value.items.map { it.key.toString() })
        assertEquals(1, catalog.subscriptionCount.value)
    }

    @Test
    fun `on this phone the collection leaves out the videos not downloaded, not those downloading`() = runTest(dispatcher) {
        wallpapers.value = listOf(builtIn(id = 5), downloaded(id = 9, catalogId = "b"))
        catalog.value = listOf(entry("a"), entry("b"), entry("c", CatalogDownload.Waiting(null)))
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnFilterPick(CollectionFilter.ON_PHONE))

        assertEquals(CollectionFilter.ON_PHONE, appSettings.value.collectionFilter)
        // What is here first, newest first: the download (9), the built-in (5); then the one downloading.
        assertEquals(listOf("catalog:b", "5", "catalog:c"), viewModel.state.value.items.map { it.key.toString() })
    }

    @Test
    fun `settings of a built-in open its settings screen`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnSelectionEditClick(SelectionEdit.BuiltInSettings(BuiltInWallpaper.BLACK_HOLE)))

        assertEquals(listOf<Destination>(BlackHoleSettingsDestination), navigator.destinations)
    }

    @Test
    fun `the settings button opens the settings screen`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnSettingsClick)

        assertEquals(listOf<Destination>(SettingsDestination), navigator.destinations)
    }

    @Test
    fun `supported media opens the editor`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnMediaPicked(listOf("content://video")))

        assertEquals(listOf<Destination>(EditorDestination.New("content://video")), navigator.destinations)
    }

    @Test
    fun `several picked together open one editor, without those it can't open`() = runTest(dispatcher) {
        unsupportedUris += "content://text"
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnMediaPicked(listOf("content://a", "content://text", "content://b")))

        assertEquals(
            listOf<Destination>(EditorDestination.New(listOf("content://a", "content://b"), skipped = 1)),
            navigator.destinations,
        )
    }

    @Test
    fun `media the phone has no room for doesn't open the editor`() = runTest(dispatcher) {
        freeBytes = 150
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnMediaPicked(listOf("content://a", "content://b")))

        assertTrue(navigator.destinations.isEmpty())
        assertEquals(StorageSpace(neededBytes = 200, availableBytes = 150), viewModel.state.value.spaceShort)

        viewModel.onEvent(WallpapersEvent.OnSpaceShortDismiss)
        assertEquals(null, viewModel.state.value.spaceShort)
    }

    @Test
    fun `unsupported media is reported to the screen`() = runTest(dispatcher) {
        mediaSupported = false
        val viewModel = createViewModel()
        val events = mutableListOf<WallpapersEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(WallpapersEvent.OnMediaPicked(listOf("content://file")))

        assertTrue(navigator.destinations.isEmpty())
        assertTrue(WallpapersEvent.OnUnsupportedMediaPicked in events)
    }

    @Test
    fun `the collection has what is on the phone first, a download by when it came, then the catalog's offers`() = runTest(dispatcher) {
        wallpapers.value = listOf(builtIn(id = 5), wallpaper(id = 1, type = MediaType.VIDEO), downloaded(id = 9, catalogId = "b"))
        catalog.value = listOf(entry("a"), entry("b"), entry("c"))
        val viewModel = createViewModel()

        assertEquals(listOf("1", "catalog:b", "5", "catalog:a", "catalog:c"), viewModel.state.value.items.map { it.key.toString() })
        val b = viewModel.state.value.items.single { it.catalogId == "b" }
        assertTrue(b.isDownloaded)
        assertEquals(9, b.id)
        assertFalse(viewModel.state.value.items.single { it.catalogId == "a" }.isDownloaded)
    }

    @Test
    fun `a video taken out of the catalog is no longer offered, and its download stays, the user's now`() = runTest(dispatcher) {
        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), downloaded(id = 9, catalogId = "b"))
        catalog.value = listOf(entry("a"), entry("b"), entry("c"))
        val viewModel = createViewModel()
        assertEquals("b", viewModel.item("b").catalog?.id)

        catalog.value = listOf(entry("c"))

        // Among the user's own, the newest.
        assertEquals(listOf("catalog:b", "1", "catalog:c"), viewModel.state.value.items.map { it.key.toString() })
        val kept = viewModel.item("b")
        assertTrue(kept.isDownloaded)
        // No «Collection» on it.
        assertEquals(null, kept.catalog)
    }

    @Test
    fun `with no catalog to go by nothing is offered and downloads stay as they are`() = runTest(dispatcher) {
        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), downloaded(id = 9, catalogId = "b"))
        catalog.value = null
        val viewModel = createViewModel()

        assertEquals(listOf("1", "catalog:b"), viewModel.state.value.items.map { it.key.toString() })
    }

    @Test
    fun `a catalog that fails leaves the user's wallpapers going`() = runTest(dispatcher) {
        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), downloaded(id = 9, catalogId = "b"))
        catalogFailure = IllegalStateException("WorkManager's database")
        val viewModel = createViewModel()
        assertEquals(listOf("1", "catalog:b"), viewModel.state.value.items.map { it.key.toString() })

        wallpapers.value += wallpaper(id = 2, type = MediaType.VIDEO)

        assertEquals(listOf("2", "1", "catalog:b"), viewModel.state.value.items.map { it.key.toString() })
        assertEquals("", viewModel.state.value.error)
    }

    @Test
    fun `a folded collection doesn't ask for the catalog, and keeps its downloads out of sight unless active`() = runTest(dispatcher) {
        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), downloaded(id = 9, catalogId = "b"))
        catalog.value = listOf(entry("a"), entry("b"))
        appSettings.value = sectioned.copy(collectionCollapsed = true)
        val viewModel = createViewModel()

        assertEquals(listOf("1"), viewModel.state.value.items.map { it.key.toString() })
        // Not even asked for: no previews, no Remote Config.
        assertEquals(0, catalog.subscriptionCount.value)
        // Its downloads that a force stop cancelled go on all the same.
        assertEquals(1, resumes)

        wallpapers.value = listOf(wallpaper(id = 1, type = MediaType.VIDEO), downloaded(id = 9, catalogId = "b").copy(isActive = true))
        assertEquals(listOf("1", "catalog:b"), viewModel.state.value.items.map { it.key.toString() })
    }

    @Test
    fun `a download that has to wait for the network says so`() = runTest(dispatcher) {
        online = false
        noticeDue = false
        catalog.value = listOf(entry("a"))
        val viewModel = createViewModel()
        val events = mutableListOf<WallpapersEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(WallpapersEvent.OnCatalogClick(viewModel.item("a"), screenAspectRatio = 0.5f))

        assertEquals(listOf("a" to 0.5f), downloads)
        assertTrue(WallpapersEvent.OnDownloadWaitsForNetwork in events)
    }

    @Test
    fun `a catalog video asks before it downloads, and not again once told not to`() = runTest(dispatcher) {
        catalog.value = listOf(entry("a"), entry("b"))
        val viewModel = createViewModel()
        val events = mutableListOf<WallpapersEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.onEvent(WallpapersEvent.OnCatalogClick(viewModel.item("a"), screenAspectRatio = 0.5f))
        assertEquals("a", viewModel.state.value.downloadNotice?.id)
        assertTrue(downloads.isEmpty())
        viewModel.onEvent(WallpapersEvent.OnDownloadConfirm(viewModel.state.value.downloadNotice!!, dontShowAgain = true, screenAspectRatio = 0.5f))
        viewModel.onEvent(WallpapersEvent.OnCatalogClick(viewModel.item("b"), screenAspectRatio = 0.5f))

        assertEquals(null, viewModel.state.value.downloadNotice)
        assertEquals(listOf("a" to 0.5f, "b" to 0.5f), downloads)
        assertEquals(2, events.count { it == WallpapersEvent.OnDownloadStarted })
    }

    @Test
    fun `a cancelled notice asks again`() = runTest(dispatcher) {
        catalog.value = listOf(entry("a"))
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnCatalogClick(viewModel.item("a"), screenAspectRatio = 0.5f))
        viewModel.onEvent(WallpapersEvent.OnDownloadDismiss)
        viewModel.onEvent(WallpapersEvent.OnCatalogClick(viewModel.item("a"), screenAspectRatio = 0.5f))

        assertEquals("a", viewModel.state.value.downloadNotice?.id)
        assertTrue(downloads.isEmpty())
    }

    @Test
    fun `a video downloading asks whether to stop, and stops`() = runTest(dispatcher) {
        catalog.value = listOf(entry("a", CatalogDownload.Running(0.4f)))
        val viewModel = createViewModel()

        viewModel.onEvent(WallpapersEvent.OnCatalogClick(viewModel.item("a"), screenAspectRatio = 0.5f))
        assertEquals("a", viewModel.state.value.stopCandidate)
        viewModel.onEvent(WallpapersEvent.OnStopDownloadConfirm("a"))

        assertEquals(null, viewModel.state.value.stopCandidate)
        assertEquals(listOf("a"), cancels)
        assertTrue(downloads.isEmpty())
    }

    @Test
    fun `a download seen going that gives up says why once, and one that failed before says nothing`() = runTest(dispatcher) {
        catalog.value = listOf(entry("a", CatalogDownload.Running(0.4f)), entry("b", CatalogDownload.Failed(CatalogDownloadError.SERVER)))
        val viewModel = createViewModel()
        val events = mutableListOf<WallpapersEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        catalog.value = listOf(entry("a", CatalogDownload.Failed(CatalogDownloadError.NO_SPACE)), entry("b", CatalogDownload.Failed(CatalogDownloadError.SERVER)))
        catalog.value = listOf(entry("a", CatalogDownload.Failed(CatalogDownloadError.NO_SPACE)), entry("b", null))

        assertEquals(listOf(CatalogDownloadError.NO_SPACE), events.filterIsInstance<WallpapersEvent.OnDownloadFailed>().map { it.error })
    }

    private fun WallpapersViewModel.item(catalogId: String) = state.value.items.single { it.catalogId == catalogId }

    private fun entry(id: String, download: CatalogDownload? = null) = CatalogEntry(
        wallpaper = CatalogWallpaper(
            id = id,
            videoUrl = "https://example.test/$id.mp4",
            videoBytes = 1000,
            videoSha256 = "0".repeat(64),
            previewUrl = "https://example.test/$id.webp",
            width = 1080,
            height = 1920,
            frameRate = 30f,
            codecs = "avc1.640029",
        ),
        previewPath = "preview-$id",
        download = download,
    )

    private fun downloaded(id: Int, catalogId: String) = wallpaper(id, MediaType.VIDEO).copy(catalogId = catalogId)

    private fun wallpaper(id: Int, type: MediaType) = Wallpaper.Media(
        id = id,
        type = type,
        originalPath = "original-$id",
        thumbnailPath = "thumbnail-$id",
        crop = CropRect(0, 0, 10, 10),
        clip = ClipRange(0, 1000),
        mediaInfo = MediaInfo(10, 10, 0, 1000),
        isActive = false,
    )

    private fun builtIn(id: Int, isActive: Boolean = false) =
        Wallpaper.BuiltIn(id = id, wallpaper = BuiltInWallpaper.BLACK_HOLE, isActive = isActive)

    private fun group(id: Int, vararg members: Wallpaper, isActive: Boolean = true) =
        Wallpaper.Group(id = id, members = members.toList(), slideDuration = SlideDuration.DEFAULT, isActive = isActive)

    /** A series of one shows its member's picture, as the real one does; others get `series-<id>`. */
    private class FakeSeriesPictures : MakeSeriesPictureUseCase {
        val requests = mutableListOf<Pair<Int, List<String?>>>()
        override suspend fun invoke(groupId: Int, pictures: List<String?>, isDraft: Boolean): String? {
            requests += groupId to pictures
            return if (pictures.size == 1) pictures.single() else "series-$groupId"
        }
    }

    /** Renders nothing until the test sends a path to [paths]. */
    private class FakeBuiltInPreviews : BuiltInPreviews {
        val paths = MutableSharedFlow<String>()
        val requests = mutableListOf<BuiltInWallpaper>()
        override fun previews(wallpaper: BuiltInWallpaper): Flow<String> {
            requests += wallpaper
            return paths
        }
    }

    private class FakeNavigator : Navigator {
        val destinations = mutableListOf<Destination>()
        override fun navigate(destination: Destination) { destinations += destination }
        override fun navigateBack() = Unit
    }

    private class TestDispatchers(dispatcher: CoroutineDispatcher) : DispatchersProvider {
        override val main = dispatcher
        override val io = dispatcher
        override val default = dispatcher
    }
}
