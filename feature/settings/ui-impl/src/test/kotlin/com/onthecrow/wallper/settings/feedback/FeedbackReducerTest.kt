package com.onthecrow.wallper.settings.feedback

import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FeedbackReducerTest {

    private val reducer = FeedbackReducer()

    @Test
    fun `the form holds what is typed, no more than the server takes`() = runTest {
        val typed = reducer.reduce(FeedbackState(), FeedbackEvent.OnMessageChange("m".repeat(Feedback.MAX_MESSAGE + 5)))
        val withContact = reducer.reduce(typed, FeedbackEvent.OnContactChange("c".repeat(Feedback.MAX_CONTACT + 5)))
        val withLog = reducer.reduce(withContact, FeedbackEvent.OnAttachLogChange(true))

        assertEquals(Feedback.MAX_MESSAGE, withLog.message.length)
        assertEquals(Feedback.MAX_CONTACT, withLog.contact.length)
        assertEquals(Feedback(withLog.message, withLog.contact, attachLog = true), withLog.feedback)
    }

    @Test
    fun `only a message with something in it can be sent, once at a time`() = runTest {
        val blank = FeedbackState(message = "  ")
        assertFalse(blank.canSend)
        assertSame(blank, reducer.reduce(blank, FeedbackEvent.OnSendClick(blank.feedback)))

        val written = FeedbackState(message = "Hello")
        val sending = reducer.reduce(written, FeedbackEvent.OnSendClick(written.feedback))
        assertTrue(sending.isSending)
        assertFalse(sending.canSend)
        assertSame(sending, reducer.reduce(sending, FeedbackEvent.OnSendClick(sending.feedback)))
    }

    @Test
    fun `a sent message ends the form, one that didn't go leaves it to send again`() = runTest {
        val sending = FeedbackState(message = "Hello", isSending = true)

        val sent = reducer.reduce(sending, FeedbackEvent.OnSendResult(FeedbackResult.SENT))
        assertTrue(sent.isSent)
        assertFalse(sent.canSend)

        val failed = reducer.reduce(sending, FeedbackEvent.OnSendResult(FeedbackResult.NO_CONNECTION))
        assertFalse(failed.isSent)
        assertTrue(failed.canSend)
        assertEquals("Hello", failed.message)
    }
}
