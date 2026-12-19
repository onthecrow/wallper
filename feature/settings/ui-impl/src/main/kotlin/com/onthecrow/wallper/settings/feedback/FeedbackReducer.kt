package com.onthecrow.wallper.settings.feedback

import com.onthecrow.wallper.core.mvi.Reducer
import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackResult
import javax.inject.Inject

internal class FeedbackReducer @Inject constructor() : Reducer<FeedbackState, FeedbackEvent> {
    override suspend fun reduce(state: FeedbackState, event: FeedbackEvent): FeedbackState =
        when (event) {
            // No more than the server takes.
            is FeedbackEvent.OnMessageChange -> state.copy(message = event.message.take(Feedback.MAX_MESSAGE))
            is FeedbackEvent.OnContactChange -> state.copy(contact = event.contact.take(Feedback.MAX_CONTACT))
            is FeedbackEvent.OnAttachLogChange -> state.copy(attachLog = event.attach)
            is FeedbackEvent.OnSendClick -> if (state.canSend) state.copy(isSending = true) else state
            is FeedbackEvent.OnSendResult ->
                state.copy(isSending = false, isSent = state.isSent || event.result == FeedbackResult.SENT)
            FeedbackEvent.OnBackClick, is FeedbackEvent.OnSendFailed -> state
        }
}
