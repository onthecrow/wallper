package com.onthecrow.wallper.settings

import kotlin.test.Test
import kotlin.test.assertTrue

class ReportSizeTest {

    /** Else the feedback's cut would take the lines about the phone, then the app's own. */
    @Test
    fun `a report fits into a feedback whole`() {
        val logs = CreateReportUseCaseImpl.MAX_APP_LOG_CHARS + CreateReportUseCaseImpl.MAX_SYSTEM_LOG_CHARS
        assertTrue(logs + ROOM_FOR_THE_REST <= SendFeedbackUseCaseImpl.MAX_LOG_CHARS)
    }

    private companion object {
        /** The app, the phone, its build's fingerprint, the date and the two titles. */
        const val ROOM_FOR_THE_REST = 1_000
    }
}
