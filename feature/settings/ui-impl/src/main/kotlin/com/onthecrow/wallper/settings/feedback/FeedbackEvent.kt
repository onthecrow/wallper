package com.onthecrow.wallper.settings.feedback

import com.onthecrow.wallper.core.mvi.Event
import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackResult

internal sealed interface FeedbackEvent : Event {
    // User actions
    data class OnMessageChange(val message: String) : FeedbackEvent
    data class OnContactChange(val contact: String) : FeedbackEvent
    data class OnAttachLogChange(val attach: Boolean) : FeedbackEvent
    /** Send, with the form as the screen showed it. */
    data class OnSendClick(val feedback: Feedback) : FeedbackEvent
    /** Back, or Done after the message is sent. */
    data object OnBackClick : FeedbackEvent

    // Internal events
    /** How the sending ended; anything but [FeedbackResult.SENT] leaves the form to be sent again. */
    data class OnSendResult(val result: FeedbackResult) : FeedbackEvent

    // One-off effects, handled by the screen
    /** The message wasn't sent, and why. */
    data class OnSendFailed(val result: FeedbackResult) : FeedbackEvent
}
