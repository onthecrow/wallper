package com.onthecrow.wallper.settings.domain

/**
 * What the user writes to the author from the feedback form: the [message], maybe how to answer them
 * ([contact], an email or a Telegram name, empty for none) and whether the app's log goes with it ([attachLog]:
 * the end of `CreateReportUseCase`'s report).
 */
data class Feedback(
    val message: String,
    val contact: String = "",
    val attachLog: Boolean = false,
) {
    companion object {
        /** The server takes no more; the form doesn't either. */
        const val MAX_MESSAGE = 3000
        const val MAX_CONTACT = 200
    }
}

/** How sending a [Feedback] ended. */
enum class FeedbackResult {
    SENT,

    /** The server holds messages back for a minute: too many came, from this address or from everyone. */
    TOO_MANY,

    /** The server couldn't be reached. */
    NO_CONNECTION,

    /** The server's address isn't known, or it refused the message. */
    FAILED,
}

/**
 * Sends [Feedback] to the app's server, which passes it on to the author, with the app's version and the
 * device's model. Never throws: the result says how it went.
 */
interface SendFeedbackUseCase {
    suspend operator fun invoke(feedback: Feedback): FeedbackResult
}

/**
 * Where the feedback form sends: the address of its server, which the app's build type knows (Remote Config in
 * a release build, a debug asset otherwise). Null while there is none: not fetched and no connection to fetch
 * it, or none published, which switches the form off.
 */
interface FeedbackAddress {
    suspend fun url(): String?
}
