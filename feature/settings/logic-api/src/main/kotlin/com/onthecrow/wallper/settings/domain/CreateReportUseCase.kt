package com.onthecrow.wallper.settings.domain

/**
 * Writes what helps to understand a problem to a text file, whose end the feedback form attaches: the app's version, the
 * device, the end of the app's own log ([AppLog]) and of the system's for the app. Replaces the previous report. Returns
 * the file's path.
 */
interface CreateReportUseCase {
    suspend operator fun invoke(): String
}

/** The log the app keeps in a file, across its runs: the app itself has it. */
fun interface AppLog {
    /** Its latest lines, [maxChars] at most. Blocks. */
    fun tail(maxChars: Int): String
}
