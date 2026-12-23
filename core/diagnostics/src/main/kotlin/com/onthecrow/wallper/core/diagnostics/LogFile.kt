package com.onthecrow.wallper.core.diagnostics

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.io.Writer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * The app's log in a file, for what a user sends with their feedback: the system's own forgets everything at a
 * restart and keeps little of a talkative phone's. A file past [limitChars] becomes the previous one, in place of the
 * one before it, and a new one starts: there are always the last [limitChars] at least, and twice that at most.
 *
 * Any thread. Lines are written in the order they came, on a thread of their own that is there only while there are
 * any: a frame never waits for the storage. What can't be written (a full disk) is lost: the log breaks nothing.
 */
class LogFile(
    private val directory: File,
    private val limitChars: Long = 500_000,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val file = File(directory, FILE)
    private val previous = File(directory, PREVIOUS_FILE)

    // More than it can hold is a flood of lines: those that don't fit are dropped, not kept in memory.
    private val writing = ThreadPoolExecutor(
        1, 1, IDLE_SECONDS, TimeUnit.SECONDS, LinkedBlockingQueue(MOST_WAITING),
        { work -> Thread(work, "LogFile").apply { priority = Thread.MIN_PRIORITY; isDaemon = true } },
        ThreadPoolExecutor.DiscardPolicy(),
    ).apply { allowCoreThreadTimeOut(true) }

    // The writing thread's.
    private var writer: Writer? = null
    private var size = 0L

    /** @param level one letter, as in logcat. */
    fun append(level: Char, tag: String?, message: String) {
        val line = Line(nowMs(), level, tag, Thread.currentThread().name, message)
        writing.execute { write(line) }
    }

    /** The process is about to die of [error]: it is in the file when this returns, or after half a second it isn't. */
    fun appendCrash(thread: Thread, error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }
        val line = Line(nowMs(), 'F', "Crash", thread.name, trace.toString().trimEnd())
        runCatching { writing.submit { write(line) }.get(CRASH_WAIT_MS, TimeUnit.MILLISECONDS) }
    }

    /** The latest lines, whole ones, [maxChars] at most. Blocks: it reads the file. */
    fun tail(maxChars: Int): String = try {
        writing.submit(Callable { read(maxChars) }).get(READ_WAIT_MS, TimeUnit.MILLISECONDS)
    } catch (error: Exception) {
        "The log couldn't be read: $error"
    }

    /** What there is of the log, for whoever copies it. */
    fun files(): List<File> = listOf(previous, file).filter(File::exists)

    private fun read(maxChars: Int): String {
        val text = files().joinToString(separator = "") { it.readText() }
        if (text.length <= maxChars) return text
        return text.takeLast(maxChars).substringAfter('\n')
    }

    private fun write(line: Line) {
        try {
            val text = line.toString()
            val writer = writer ?: open()
            writer.write(text)
            writer.flush()
            size += text.length
            if (size > limitChars) {
                close()
                file.renameTo(previous)
            }
        } catch (_: IOException) {
            // The next line tries again.
            close()
        }
    }

    private fun open(): Writer {
        directory.mkdirs()
        size = file.length()
        return FileOutputStream(file, true).bufferedWriter().also { writer = it }
    }

    private fun close() {
        val closed = writer
        writer = null
        try {
            closed?.close()
        } catch (_: IOException) {
        }
    }

    private class Line(val atMs: Long, val level: Char, val tag: String?, val thread: String, val message: String) {
        override fun toString(): String {
            val at = TIME.format(Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault()))
            return "$at $level [$thread] ${if (tag != null) "$tag: " else ""}$message\n"
        }
    }

    private companion object {
        const val FILE = "wallper-log.txt"
        const val PREVIOUS_FILE = "wallper-log.1.txt"
        const val IDLE_SECONDS = 5L
        const val MOST_WAITING = 1_000
        const val CRASH_WAIT_MS = 500L
        const val READ_WAIT_MS = 5_000L
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }
}
