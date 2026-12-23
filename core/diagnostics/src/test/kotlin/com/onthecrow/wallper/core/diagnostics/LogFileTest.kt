package com.onthecrow.wallper.core.diagnostics

import java.io.File
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LogFileTest {

    private val directory = createTempDirectory("log").toFile()

    @AfterTest
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun lines(log: LogFile) = log.tail(Int.MAX_VALUE).lines().dropLast(1)

    @Test
    fun `lines are kept in their order, with when and where they came from`() {
        val log = LogFile(directory, nowMs = { 0 })
        log.append('I', "Engine", "first")
        log.append('W', null, "second")
        val lines = lines(log)
        assertTrue(Regex("""\d{4}-\d\d-\d\d \d\d:\d\d:\d\d\.000 I \[.+] Engine: first""").matches(lines[0]), lines[0])
        assertTrue(lines[1].endsWith("] second"), lines[1])
        assertEquals(2, lines.size)
    }

    @Test
    fun `the next run goes on in the same file`() {
        LogFile(directory).apply { append('I', null, "before") }.tail(100)
        val log = LogFile(directory)
        log.append('I', null, "after")
        assertEquals(listOf("before", "after"), lines(log).map { it.substringAfter("] ") })
    }

    @Test
    fun `it keeps the latest lines and never more than two files of them`() {
        val log = LogFile(directory, limitChars = 1_000)
        repeat(200) {
            log.append('D', null, "line $it")
            if (it % 50 == 0) log.tail(1)
        }
        val kept = lines(log).map { it.substringAfter("line ").toInt() }
        assertEquals((kept.first()..199).toList(), kept)
        assertEquals(2, log.files().size)
        assertTrue(log.files().sumOf(File::length) in 1_000L..2_200L)
    }

    @Test
    fun `the end of it begins with a whole line`() {
        val log = LogFile(directory)
        repeat(50) { log.append('D', null, "line $it") }
        val tail = log.tail(300)
        assertTrue(tail.length in 150..300)
        assertTrue(tail.first().isDigit() && tail.substringBefore('\n').contains("line "), tail)
        assertTrue(tail.endsWith("line 49\n"))
    }

    @Test
    fun `a crash is in the file at once, after what came before it`() {
        val log = LogFile(directory)
        repeat(100) { log.append('D', null, "line $it") }
        log.appendCrash(Thread.currentThread(), IllegalStateException("broken"))
        val text = File(directory, "wallper-log.txt").readText()
        assertTrue(text.indexOf("line 99") in 0 until text.indexOf("Crash: java.lang.IllegalStateException: broken"))
        assertTrue("LogFileTest" in text.substringAfter("broken"))
    }

    @Test
    fun `many threads write whole lines`() {
        val log = LogFile(directory)
        (0 until 8).map { t -> thread { repeat(50) { log.append('D', null, "thread $t line $it") } } }.forEach(Thread::join)
        val lines = lines(log).map { it.substringAfter("] ") }
        assertEquals(400, lines.toSet().size)
        for (t in 0 until 8) assertEquals((0 until 50).map { "thread $t line $it" }, lines.filter { it.startsWith("thread $t ") })
    }

    @Test
    fun `storage that takes nothing breaks nothing, and the log goes on once it does`() {
        val blocked = File(directory, "blocked").apply { writeText("a file where the folder should be") }
        val log = LogFile(blocked)
        log.append('I', null, "lost")
        assertEquals("", log.tail(100))
        assertTrue(blocked.delete())
        log.append('I', null, "kept")
        assertEquals(listOf("kept"), lines(log).map { it.substringAfter("] ") })
        assertFalse(blocked.isFile)
    }
}
