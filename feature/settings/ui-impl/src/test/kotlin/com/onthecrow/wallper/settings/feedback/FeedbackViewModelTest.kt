package com.onthecrow.wallper.settings.feedback

import com.onthecrow.wallper.core.navigation.Destination
import com.onthecrow.wallper.core.navigation.Navigator
import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackResult
import com.onthecrow.wallper.settings.domain.SendFeedbackUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FeedbackViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val sent = mutableListOf<Feedback>()
    private var answer = CompletableDeferred(FeedbackResult.SENT)
    private var backs = 0

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun createViewModel() = FeedbackViewModel(
        reducer = FeedbackReducer(),
        sendFeedbackUseCase = object : SendFeedbackUseCase {
            override suspend fun invoke(feedback: Feedback): FeedbackResult {
                sent += feedback
                return answer.await()
            }
        },
        navigator = object : Navigator {
            override fun navigate(destination: Destination) = error("not used in these tests")
            override fun navigateBack() { backs++ }
        },
    )

    private fun FeedbackViewModel.write(message: String) {
        onEvent(FeedbackEvent.OnMessageChange(message))
        onEvent(FeedbackEvent.OnSendClick(state.value.feedback))
    }

    @Test
    fun `a message is sent as the form has it, and the form ends`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.onEvent(FeedbackEvent.OnContactChange("me@example.com"))
        viewModel.onEvent(FeedbackEvent.OnAttachLogChange(true))

        viewModel.write("Hello")

        assertEquals(listOf(Feedback("Hello", "me@example.com", attachLog = true)), sent)
        assertTrue(viewModel.state.value.isSent)
        assertFalse(viewModel.state.value.isSending)
    }

    @Test
    fun `while one is on its way, and after it is sent, Send sends nothing more`() = runTest(dispatcher) {
        answer = CompletableDeferred()
        val viewModel = createViewModel()

        viewModel.write("Hello")
        assertTrue(viewModel.state.value.isSending)
        viewModel.onEvent(FeedbackEvent.OnSendClick(Feedback("Hello")))
        answer.complete(FeedbackResult.SENT)
        viewModel.onEvent(FeedbackEvent.OnSendClick(Feedback("Hello")))

        assertEquals(1, sent.size)
    }

    @Test
    fun `a message that didn't go is said to the screen and can be sent again`() = runTest(dispatcher) {
        answer = CompletableDeferred(FeedbackResult.TOO_MANY)
        val viewModel = createViewModel()
        val events = mutableListOf<FeedbackEvent>()
        backgroundScope.launch { viewModel.eventFlow.toList(events) }

        viewModel.write("Hello")

        assertTrue(FeedbackEvent.OnSendFailed(FeedbackResult.TOO_MANY) in events)
        assertFalse(viewModel.state.value.isSent)
        assertTrue(viewModel.state.value.canSend)

        answer = CompletableDeferred(FeedbackResult.SENT)
        viewModel.onEvent(FeedbackEvent.OnSendClick(viewModel.state.value.feedback))
        assertEquals(2, sent.size)
        assertTrue(viewModel.state.value.isSent)
    }

    @Test
    fun `a blank message isn't sent, and back leaves`() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.write("   ")
        viewModel.onEvent(FeedbackEvent.OnBackClick)

        assertTrue(sent.isEmpty())
        assertEquals(1, backs)
    }
}
