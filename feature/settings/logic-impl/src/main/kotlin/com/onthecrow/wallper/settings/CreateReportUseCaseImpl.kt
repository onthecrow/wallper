package com.onthecrow.wallper.settings

import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.settings.domain.AppLog
import com.onthecrow.wallper.settings.domain.CreateReportUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.Writer
import java.util.Date
import javax.inject.Inject

/**
 * The report goes to the cache; it's made only from the feedback form, after the first unlock. First the app's own log
 * ([AppLog]), days of it, then the system's: what the system's libraries said in the app's processes (codecs, drivers), as
 * long as it is still in the log buffer. Since Android 7 an app reads only its own lines there.
 */
internal class CreateReportUseCaseImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val appLog: AppLog,
    private val dispatchersProvider: DispatchersProvider,
) : CreateReportUseCase {

    override suspend fun invoke(): String = withContext(dispatchersProvider.io) {
        val dir = File(context.cacheDir, REPORTS_DIR)
        dir.deleteRecursively()
        dir.mkdirs()
        val file = File(dir, REPORT_FILE)
        file.bufferedWriter().use { writer ->
            writeAbout(writer)
            writer.appendLine("\n--- Wallper's log")
            writer.append(appLog.tail(MAX_APP_LOG_CHARS))
            writer.appendLine("\n--- The system's log")
            writer.append(systemLog().tailOfLines(MAX_SYSTEM_LOG_CHARS))
        }
        file.absolutePath
    }

    private fun writeAbout(writer: Writer) {
        writer.appendLine(aboutApp(context))
        writer.appendLine(Build.FINGERPRINT)
        writer.appendLine("Created ${Date()}")
    }

    private fun systemLog(): String = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", LOG_LINES.toString())
            .redirectErrorStream(true)
            .start()
        process.inputStream.bufferedReader().use { it.readText() }.also { process.waitFor() }
    }.getOrElse { error ->
        Timber.e(error, "Can't read the log for a report")
        "The log couldn't be read: $error"
    }

    /** The end of it, [maxChars] at most, from the start of a line. */
    private fun String.tailOfLines(maxChars: Int) = if (length <= maxChars) this else takeLast(maxChars).substringAfter('\n')

    internal companion object {
        /** Shared with the FileProvider's paths in ui-impl. */
        private const val REPORTS_DIR = "reports"
        private const val REPORT_FILE = "wallper-report.txt"
        private const val LOG_LINES = 5_000

        /** Together, with the lines about the phone, less than a feedback takes ([SendFeedbackUseCaseImpl]). */
        const val MAX_APP_LOG_CHARS = 120_000
        const val MAX_SYSTEM_LOG_CHARS = 58_000
    }
}

/** The app's version, then the device and its Android: the report's first lines, and what a feedback says of itself. */
internal fun aboutApp(context: Context): String {
    val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    return "Wallper ${packageInfo.versionName} (${PackageInfoCompat.getLongVersionCode(packageInfo)})\n" +
        "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}"
}
