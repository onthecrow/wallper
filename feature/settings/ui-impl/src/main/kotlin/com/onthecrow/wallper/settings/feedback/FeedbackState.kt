package com.onthecrow.wallper.settings.feedback

import com.onthecrow.wallper.core.mvi.State
import com.onthecrow.wallper.settings.domain.Feedback

internal data class FeedbackState(
    val message: String = "",
    /** How to answer the user, if they want an answer. */
    val contact: String = "",
    /** The app's log goes with the message; off until the user says so. */
    val attachLog: Boolean = false,
    val isSending: Boolean = false,
    /** The message is with the server: the form gives way to a thank-you. */
    val isSent: Boolean = false,
) : State {

    val canSend: Boolean get() = message.isNotBlank() && !isSending && !isSent

    /** What Send sends. */
    val feedback: Feedback get() = Feedback(message = message, contact = contact, attachLog = attachLog)
}
