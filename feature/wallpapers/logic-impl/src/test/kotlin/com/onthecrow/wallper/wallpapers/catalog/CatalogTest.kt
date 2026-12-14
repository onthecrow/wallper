package com.onthecrow.wallper.wallpapers.catalog

import com.onthecrow.wallper.core.model.MediaInfo
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownload
import com.onthecrow.wallper.wallpapers.domain.model.CatalogDownloadError
import com.onthecrow.wallper.wallpapers.domain.model.CatalogWallpaper
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogTest {

    private val root = Files.createTempDirectory("catalog").toFile()
    private val files = CatalogFiles(root)
    private val http = FakeCatalogHttp()
    private var free = Long.MAX_VALUE
    private val space = CatalogSpace { free }

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    // The catalog's JSON

    @Test
    fun `a catalog gives its videos in its order, with their files on the server`() {
        val wallpapers = parseCatalog(catalogJson(item("b"), item("a")))

        assertEquals(listOf("b", "a"), wallpapers?.map { it.id })
        val first = wallpapers!!.first()
        assertEquals("https://example.test/b-1.mp4", first.videoUrl)
        assertEquals("https://example.test/b-2.webp", first.previewUrl)
        assertEquals("avc1.640033", first.codecs)
    }

    @Test
    fun `text that isn't a catalog gives none`() {
        assertNull(parseCatalog("not json"))
        assertNull(parseCatalog("""{"wallpapers": []}"""))
        assertNull(parseCatalog(catalogJson(item("a"), baseUrl = "http://example.test")))
    }

    @Test
    fun `a video that doesn't make sense or comes again is left out`() {
        val wallpapers = parseCatalog(
            catalogJson(
                item("a"),
                item("a"),
                item("bad hash", sha256 = "abc"),
                item("path", video = "../x.mp4"),
                item("empty", bytes = 0),
                item("b"),
            )
        )

        assertEquals(listOf("a", "b"), wallpapers?.map { it.id })
    }

    @Test
    fun `fields it doesn't know are ignored`() {
        val text = catalogJson(item("a")).replace("\"id\"", "\"title\": \"x\", \"id\"")

        assertEquals(listOf("a"), parseCatalog(text)?.map { it.id })
    }

    // Previews

    @Test
    fun `previews come one by one, then are there without asking the server again`() = runTest {
        val wallpapers = listOf(wallpaper("a"), wallpaper("b"))
        wallpapers.forEach { http.files[it.previewUrl] = it.id.toByteArray() }

        val first = CatalogPreviews(files, http).previews(wallpapers).toList()
        val requests = http.requests.size
        val second = CatalogPreviews(files, http).previews(wallpapers).toList()

        assertEquals(listOf(emptyMap(), mapOf("a" to path("a")), mapOf("a" to path("a"), "b" to path("b"))), first.map { it.here })
        assertEquals(2, requests)
        assertEquals(listOf(mapOf("a" to path("a"), "b" to path("b"))), second.map { it.here })
        assertEquals(2, http.requests.size)
    }

    @Test
    fun `a preview that keeps failing is left out and tried again at the next start`() = runTest {
        val wallpapers = listOf(wallpaper("a"), wallpaper("b"))
        http.files[wallpapers[1].previewUrl] = "b".toByteArray()
        http.code = { url -> if (url == wallpapers[0].previewUrl) 500 else null }

        val previews = CatalogPreviews(files, http).previews(wallpapers).toList().last()

        assertEquals(mapOf("b" to path("b")), previews.here)
        assertEquals(emptySet(), previews.gone)
        assertFalse(File(path("a") + ".part").exists())
        http.code = { null }
        http.files[wallpapers[0].previewUrl] = "a".toByteArray()
        assertEquals(setOf("a", "b"), CatalogPreviews(files, http).previews(wallpapers).toList().last().here.keys)
    }

    @Test
    fun `a preview that fails is tried again a few times while the list shows`() = runTest {
        val wallpaper = wallpaper("a")
        http.files[wallpaper.previewUrl] = "a".toByteArray()
        var failures = 2
        http.code = { if (failures-- > 0) 503 else null }

        val previews = CatalogPreviews(files, http).previews(listOf(wallpaper)).toList()

        assertEquals(mapOf("a" to path("a")), previews.last().here)
        assertEquals(3, http.requests.size)
    }

    @Test
    fun `previews no longer in the catalog go, all of them with an empty catalog`() = runTest {
        val a = wallpaper("a")
        val b = wallpaper("b")
        listOf(a, b).forEach { http.files[it.previewUrl] = it.id.toByteArray() }
        CatalogPreviews(files, http).previews(listOf(a, b)).toList()

        CatalogPreviews(files, http).previews(listOf(b)).toList()
        assertFalse(File(path("a")).exists())
        assertTrue(File(path("b")).exists())
        CatalogPreviews(files, http).previews(emptyList()).toList()

        assertTrue(files.previews.listFiles().isNullOrEmpty())
    }

    @Test
    fun `a video whose preview the server no longer has is gone, asked about once while the app runs`() = runTest {
        val wallpapers = listOf(wallpaper("a"), wallpaper("b"))
        http.files[wallpapers[1].previewUrl] = "b".toByteArray()
        val previews = CatalogPreviews(files, http)

        val first = previews.previews(wallpapers).toList().last()
        val second = previews.previews(wallpapers).toList().last()

        assertEquals(setOf("a"), first.gone)
        assertEquals(first, second)
        assertEquals(1, http.requests.count { it.first == wallpapers[0].previewUrl })
        assertEquals(listOf("b"), catalogEntries(wallpapers, second, emptyMap()).map { it.wallpaper.id })
    }

    @Test
    fun `what is left of videos no longer in the catalog goes, unless they are still downloading`() {
        listOf("a", "b", "c").forEach { File(files.downloadsOf(it), "$it.part").apply { parentFile.mkdirs(); writeText(it) } }

        files.retainDownloads(downloadsKept(listOf(wallpaper("a")), mapOf("b" to CatalogDownload.Running(0.5f), "c" to CatalogDownload.Failed(CatalogDownloadError.OTHER))))

        assertEquals(setOf("a", "b"), files.downloads.list()?.toSet())
    }

    @Test
    fun `a new version of a video doesn't go on from an old one's download`() = runTest {
        val content = bytes(100)
        val wallpaper = wallpaper("a", content)
        http.files[wallpaper.videoUrl] = content
        val old = File(files.downloadsOf("a"), "a-0.mp4.part").apply { parentFile.mkdirs(); writeBytes(bytes(50)) }

        DownloadAttempts(files.attempts("a")).triesAgain(CatalogDownloadError.OTHER, progressed = false)

        CatalogVideoDownload(http, space).download(wallpaper, files.download(wallpaper)) {}

        assertFalse(old.exists())
        // The tries in a row stay: they are the video's, not the file's.
        assertTrue(files.attempts("a").exists())
    }

    // Downloads

    @Test
    fun `a video is downloaded and checked`() = runTest {
        val content = bytes(1000)
        val wallpaper = wallpaper("a", content)
        http.files[wallpaper.videoUrl] = content
        val progress = mutableListOf<Long>()

        val file = CatalogVideoDownload(http, space).download(wallpaper, files.download(wallpaper)) { progress += it }

        assertContentEquals(content, file.readBytes())
        assertEquals(1000L, progress.last())
        assertEquals(listOf(0L), http.requests.map { it.second })
    }

    @Test
    fun `a download cut short goes on from where it stopped`() = runTest {
        val content = bytes(1000)
        val wallpaper = wallpaper("a", content)
        http.files[wallpaper.videoUrl] = content
        http.failAfter = 400
        val target = files.download(wallpaper)

        val error = assertFailsWith<CatalogDownloadException> { CatalogVideoDownload(http, space).download(wallpaper, target) {} }
        http.failAfter = null
        val file = CatalogVideoDownload(http, space).download(wallpaper, target) {}

        assertTrue(error.retry)
        assertEquals(listOf(0L, 400L), http.requests.map { it.second })
        assertContentEquals(content, file.readBytes())
    }

    @Test
    fun `a server that ignores the range sends it all again`() = runTest {
        val content = bytes(1000)
        val wallpaper = wallpaper("a", content)
        http.files[wallpaper.videoUrl] = content
        http.honoursRange = false
        val target = files.download(wallpaper).apply {
            parentFile.mkdirs()
            writeBytes(content.copyOf(300))
        }

        val file = CatalogVideoDownload(http, space).download(wallpaper, target) {}

        assertContentEquals(content, file.readBytes())
    }

    @Test
    fun `a file the server hasn't is given up on, a refusal is tried again`() = runTest {
        val wallpaper = wallpaper("a", bytes(10))

        val missing = assertFailsWith<CatalogDownloadException> { CatalogVideoDownload(http, space).download(wallpaper, files.download(wallpaper)) {} }
        http.code = { 429 }
        val refused = assertFailsWith<CatalogDownloadException> { CatalogVideoDownload(http, space).download(wallpaper, files.download(wallpaper)) {} }

        assertEquals(CatalogDownloadError.NOT_FOUND to false, missing.error to missing.retry)
        assertEquals(CatalogDownloadError.SERVER to true, refused.error to refused.retry)
    }

    @Test
    fun `a file that isn't the one goes`() = runTest {
        val wallpaper = wallpaper("a", bytes(100))
        http.files[wallpaper.videoUrl] = bytes(100).reversedArray()
        val target = files.download(wallpaper)

        val error = assertFailsWith<CatalogDownloadException> { CatalogVideoDownload(http, space).download(wallpaper, target) {} }

        assertEquals(CatalogDownloadError.CORRUPTED to false, error.error to error.retry)
        assertFalse(target.exists())
    }

    @Test
    fun `only attempts in a row that brought nothing count, fewer for a server that refuses`() {
        val attempts = DownloadAttempts(files.attempts("a"))

        // A bad connection: many attempts, each bringing some of the file, never gives up.
        repeat(50) { assertTrue(attempts.triesAgain(CatalogDownloadError.OTHER, progressed = true)) }
        repeat(9) { assertTrue(attempts.triesAgain(CatalogDownloadError.OTHER, progressed = false)) }
        assertFalse(attempts.triesAgain(CatalogDownloadError.OTHER, progressed = false))

        attempts.clear()
        repeat(4) { assertTrue(attempts.triesAgain(CatalogDownloadError.SERVER, progressed = false)) }
        assertFalse(attempts.triesAgain(CatalogDownloadError.SERVER, progressed = false))
    }

    @Test
    fun `an attempt that brings bytes starts the count again, and it is kept between runs`() {
        repeat(9) { DownloadAttempts(files.attempts("a")).triesAgain(CatalogDownloadError.OTHER, progressed = false) }
        assertTrue(DownloadAttempts(files.attempts("a")).triesAgain(CatalogDownloadError.OTHER, progressed = true))

        repeat(9) { assertTrue(DownloadAttempts(files.attempts("a")).triesAgain(CatalogDownloadError.OTHER, progressed = false)) }
        assertFalse(DownloadAttempts(files.attempts("a")).triesAgain(CatalogDownloadError.OTHER, progressed = false))
    }

    @Test
    fun `a download given up on is counted from nothing when the user starts it again`() {
        val attempts = DownloadAttempts(files.attempts("a"))
        repeat(9) { attempts.triesAgain(CatalogDownloadError.OTHER, progressed = false) }

        attempts.clear()

        repeat(9) { assertTrue(attempts.triesAgain(CatalogDownloadError.OTHER, progressed = false)) }
    }

    @Test
    fun `a video with no room for it isn't downloaded`() = runTest {
        val wallpaper = wallpaper("a", bytes(1000))
        http.files[wallpaper.videoUrl] = bytes(1000)
        free = 50L * 1024 * 1024

        val error = assertFailsWith<CatalogDownloadException> { CatalogVideoDownload(http, space).download(wallpaper, files.download(wallpaper)) {} }

        assertEquals(CatalogDownloadError.NO_SPACE to false, error.error to error.retry)
        assertTrue(http.requests.isEmpty())
    }

    @Test
    fun `the crop is the largest in the screen's proportions, in the middle`() {
        assertEquals(1080, middleCrop(MediaInfo(3840, 2160, 0, 0), 0.5f).height / 2)
        val crop = middleCrop(MediaInfo(3840, 2160, 0, 0), 0.5f)
        assertEquals(1920f, crop.centerX)
        assertEquals(0, crop.top)
        assertEquals(1080, crop.width)
    }

    private fun path(id: String) = File(files.previews, "$id-2.webp").path

    private fun wallpaper(id: String, content: ByteArray = ByteArray(1)) = CatalogWallpaper(
        id = id,
        videoUrl = "https://example.test/$id-1.mp4",
        videoBytes = content.size.toLong(),
        videoSha256 = sha256(content),
        previewUrl = "https://example.test/$id-2.webp",
        width = 1080,
        height = 1920,
        frameRate = 30f,
        codecs = "avc1.640029",
    )

    private fun bytes(size: Int) = ByteArray(size) { (it * 31 % 251).toByte() }

    private fun sha256(content: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }

    private fun item(
        id: String,
        video: String = "$id-1.mp4",
        bytes: Long = 10,
        sha256: String = "a".repeat(64),
    ) = """{"id": "$id", "video": "$video", "bytes": $bytes, "sha256": "$sha256", "preview": "$id-2.webp",
        |"width": 3840, "height": 2160, "fps": 29.97, "codecs": "avc1.640033"}""".trimMargin()

    private fun catalogJson(vararg items: String, baseUrl: String = "https://example.test/") =
        """{"baseUrl": "$baseUrl", "wallpapers": [${items.joinToString()}]}"""
}

/** Files by URL; 404 for the others. Records each request with its start. */
private class FakeCatalogHttp : CatalogHttp {
    val files = mutableMapOf<String, ByteArray>()
    val requests = mutableListOf<Pair<String, Long>>()
    var code: (String) -> Int? = { null }
    var honoursRange = true

    /** The body breaks after this many bytes. */
    var failAfter: Int? = null

    override suspend fun <T> get(url: String, from: Long, read: (CatalogResponse) -> T): T {
        requests += url to from
        val content = files[url]
        val status = code(url) ?: when {
            content == null -> 404
            from > 0 && honoursRange -> 206
            else -> 200
        }
        val body = content?.let { if (status == 206) it.copyOfRange(from.toInt(), it.size) else it } ?: ByteArray(0)
        return read(CatalogResponse(status, body.size.toLong(), BreakingStream(body, failAfter)))
    }
}

private class BreakingStream(content: ByteArray, private val failAfter: Int?) : InputStream() {
    private val input = ByteArrayInputStream(content)
    private var read = 0

    override fun read(): Int {
        if (failAfter != null && read >= failAfter) throw IOException("Connection lost")
        return input.read().also { if (it >= 0) read++ }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (failAfter != null && read >= failAfter) throw IOException("Connection lost")
        val allowed = failAfter?.let { minOf(length, it - read) } ?: length
        return input.read(buffer, offset, allowed).also { if (it > 0) read += it }
    }
}
