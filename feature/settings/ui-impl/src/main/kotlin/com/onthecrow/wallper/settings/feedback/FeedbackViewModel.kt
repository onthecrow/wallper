package com.onthecrow.wallper.settings.feedback

import androidx.lifecycle.viewModelScope
import com.onthecrow.wallper.core.mvi.BaseViewModel
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackResult
import com.onthecrow.wallper.settings.domain.SendFeedbackUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class FeedbackViewModel @Inject constructor(
    reducer: FeedbackReducer,
    private val sendFeedbackUseCase: SendFeedbackUseCase,
    private val navigator: Navigator,
) : BaseViewModel<FeedbackEvent, FeedbackState, FeedbackReducer>(FeedbackState(), reducer) {

    /** One message at a time, against a double tap, and none after one is sent; main thread only. */
    private var sending: Job? = null
    private var isSent = false

    init {
        eventFlow.onEach { event ->
            when (event) {
                is FeedbackEvent.OnSendClick -> send(event.feedback)
                FeedbackEvent.OnBackClick -> navigator.navigateBack()
                else -> Unit
            }
        }.launchIn(viewModelScope)
    }

    private fun send(feedback: Feedback) {
        if (sending?.isActive == true || isSent || feedback.message.isBlank()) return
        sending = viewModelScope.launch {
            val result = sendFeedbackUseCase(feedback)
            isSent = result == FeedbackResult.SENT
            onEvent(FeedbackEvent.OnSendResult(result))
            if (!isSent) onEvent(FeedbackEvent.OnSendFailed(result))
        }
    }
}
