package com.onthecrow.wallper.settings

import com.onthecrow.wallper.core.coroutines.DispatchersProvider
import com.onthecrow.wallper.settings.domain.CreateReportUseCase
import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackAddress
import com.onthecrow.wallper.settings.domain.FeedbackResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SendFeedbackUseCaseImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private var url: String? = "https://feedback.example"
    private var status = 204
    private var connectionError: IOException? = null
    private var reportPath: String? = null
    private val posts = mutableListOf<Pair<String, String>>()

    private val useCase = SendFeedbackUseCaseImpl(
        address = object : FeedbackAddress {
            override suspend fun url() = this@SendFeedbackUseCaseImplTest.url
        },
        http = object : FeedbackHttp {
            override suspend fun post(url: String, json: String): Int {
                connectionError?.let { throw it }
                posts += url to json
                return status
            }
        },
        createReportUseCase = object : CreateReportUseCase {
            override suspend fun invoke(): String = reportPath ?: error("no report")
        },
        aboutApp = { "Wallper 3.2 (11)\nPixel 9, Android 16" },
        dispatchersProvider = object : DispatchersProvider {
            override val main = dispatcher
            override val io = dispatcher
            override val default = dispatcher
        },
    )

    private fun sent() = Json.parseToJsonElement(posts.single().second).jsonObject

    @Test
    fun `a message goes to the form's address with what the app is, trimmed, and without what is empty`() = runTest(dispatcher) {
        val result = useCase(Feedback(message = "  Love it \n", contact = "  "))

        assertEquals(FeedbackResult.SENT, result)
        assertEquals("https://feedback.example", posts.single().first)
        assertEquals("Love it", sent().getValue("message").jsonPrimitive.content)
        assertEquals("Wallper 3.2 (11)\nPixel 9, Android 16", sent().getValue("about").jsonPrimitive.content)
        assertFalse("contact" in sent())
        assertFalse("log" in sent())
    }

    @Test
    fun `a contact goes along, and nothing is longer than the server takes`() = runTest(dispatcher) {
        useCase(Feedback(message = "m".repeat(5000), contact = " me@example.com "))

        assertEquals(Feedback.MAX_MESSAGE, sent().getValue("message").jsonPrimitive.content.length)
        assertEquals("me@example.com", sent().getValue("contact").jsonPrimitive.content)
    }

    @Test
    fun `the log goes along only when asked for, its end when it is long`() = runTest(dispatcher) {
        val report = File.createTempFile("report", ".txt").apply {
            writeText("start\n" + "x".repeat(200_000) + "\nthe latest line")
            deleteOnExit()
        }
        reportPath = report.path

        useCase(Feedback(message = "It froze", attachLog = true))

        val log = sent().getValue("log").jsonPrimitive.content
        assertTrue(log.endsWith("the latest line"))
        assertFalse(log.startsWith("start"))
        assertEquals(180_000, log.length)
    }

    @Test
    fun `a log that can't be made doesn't hold the message back`() = runTest(dispatcher) {
        reportPath = null

        assertEquals(FeedbackResult.SENT, useCase(Feedback(message = "It froze", attachLog = true)))
        assertFalse("log" in sent())
    }

    @Test
    fun `the server's answer says how it went`() = runTest(dispatcher) {
        status = 429
        assertEquals(FeedbackResult.TOO_MANY, useCase(Feedback("hi")))
        status = 502
        assertEquals(FeedbackResult.FAILED, useCase(Feedback("hi")))
        connectionError = IOException("offline")
        assertEquals(FeedbackResult.NO_CONNECTION, useCase(Feedback("hi")))
    }

    @Test
    fun `without an address, or with one that isn't https, nothing is sent`() = runTest(dispatcher) {
        url = null
        assertEquals(FeedbackResult.FAILED, useCase(Feedback("hi")))
        url = "http://feedback.example"
        assertEquals(FeedbackResult.FAILED, useCase(Feedback("hi")))

        assertTrue(posts.isEmpty())
    }
}
