package com.onthecrow.wallper.settings

import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.settings.domain.CreateReportUseCase
import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackAddress
import com.onthecrow.wallper.settings.domain.FeedbackResult
import com.onthecrow.wallper.settings.domain.SendFeedbackUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** The app's version and the device, in a line or two: what the author needs to place a message. */
internal fun interface AboutApp {
    fun text(): String
}

/**
 * The form goes to a server of its own ([FeedbackAddress]), which passes it on to the author. Only an https
 * address is used; with none the form can't send.
 *
 * With [Feedback.attachLog] the report ([CreateReportUseCase]) is made and sent along.
 */
internal class SendFeedbackUseCaseImpl @Inject constructor(
    private val address: FeedbackAddress,
    private val http: FeedbackHttp,
    private val createReportUseCase: CreateReportUseCase,
    private val aboutApp: AboutApp,
    private val dispatchersProvider: DispatchersProvider,
) : SendFeedbackUseCase {

    override suspend fun invoke(feedback: Feedback): FeedbackResult = try {
        send(feedback)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: IOException) {
        Timber.w(error, "The feedback didn't reach the server")
        FeedbackResult.NO_CONNECTION
    } catch (error: Exception) {
        Timber.e(error, "Can't send the feedback")
        FeedbackResult.FAILED
    }

    private suspend fun send(feedback: Feedback): FeedbackResult {
        val url = address.url()?.takeIf { it.startsWith("https://") }
        if (url == null) {
            Timber.w("No server address to send the feedback to")
            return FeedbackResult.FAILED
        }
        val log = if (feedback.attachLog) readLog() else null
        val body = buildJsonObject {
            put("message", feedback.message.trim().take(Feedback.MAX_MESSAGE))
            feedback.contact.trim().take(Feedback.MAX_CONTACT).takeIf { it.isNotEmpty() }?.let { put("contact", it) }
            put("about", aboutApp.text())
            log?.let { put("log", it) }
        }
        return when (val status = http.post(url, body.toString())) {
            in 200..299 -> {
                Timber.i("Feedback sent, %s", if (log != null) "${log.length} characters of the log with it" else "without the log")
                FeedbackResult.SENT
            }
            STATUS_TOO_MANY -> FeedbackResult.TOO_MANY
            else -> {
                Timber.e("The server refused the feedback: %d", status)
                FeedbackResult.FAILED
            }
        }
    }

    /** The report, which is made to fit; null if it can't be made: the message goes without it. */
    private suspend fun readLog(): String? = try {
        val path = createReportUseCase()
        withContext(dispatchersProvider.io) { File(path).readText().takeLast(MAX_LOG_CHARS) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Timber.e(error, "Can't read the log for the feedback")
        null
    }

    internal companion object {
        private const val STATUS_TOO_MANY = 429

        /** The server takes 256 KB of log in a body of 300 KB: this leaves room for what JSON adds to line ends. */
        const val MAX_LOG_CHARS = 180_000
    }
}

