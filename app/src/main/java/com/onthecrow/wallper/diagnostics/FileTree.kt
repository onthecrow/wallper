package com.onthecrow.wallper.diagnostics

import android.content.Context
import com.onthecrow.wallper.core.diagnostics.LogFile
import timber.log.Timber
import java.io.File

/**
 * Every line of the app's own log into the [LogFile] the feedback form sends the end of. A release build's lines have
 * no tag but the one they are given: a class is called something else there.
 */
internal class FileTree(private val file: LogFile) : Timber.Tree() {
    // The message already ends with the stack trace of t.
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) = file.append(levelOf(priority), tag, message)
}

/** The same with the class a line comes from. */
internal class DebugFileTree(private val file: LogFile) : Timber.DebugTree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) = file.append(levelOf(priority), tag, message)
}

/** The log is to have the crash too, before whoever is next (Crashlytics, the system) gets it. */
internal fun LogFile.keepCrashes() {
    val next = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        try {
            appendCrash(thread, error)
        } catch (_: Throwable) {
            // Out of memory, maybe: the crash itself matters more.
        }
        next?.uncaughtException(thread, error)
    }
}

/** To external app storage, where a file manager or `adb pull` reaches it. */
internal fun LogFile.copyToExternal(context: Context) {
    val target = context.getExternalFilesDir(null) ?: return
    files().forEach { it.copyTo(File(target, it.name), overwrite = true) }
}

private fun levelOf(priority: Int): Char = "VDIWEA".getOrElse(priority - 2) { '?' }
