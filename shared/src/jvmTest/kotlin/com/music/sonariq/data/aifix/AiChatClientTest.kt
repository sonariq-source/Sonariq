package com.music.sonariq.data.aifix

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [AiChatClient]: the pure answer parser against well-formed and broken
 * payloads, and the client itself against a local server — the dormant
 * no-key path, the request shape, and the one retry on a transient
 * failure. The key used here is a test string, never a real credential.
 */
class AiChatClientTest {

    private lateinit var server: MockWebServer

    @BeforeTest
    fun start() {
        server = MockWebServer()
        server.start()
        // The retry policy at full speed: the same retry the production
        // backoff makes, with none of its waiting.
        AiChatClient.RETRY_DELAYS_MS = listOf(0L)
    }

    @AfterTest
    fun stop() {
        AiChatClient.RETRY_DELAYS_MS = listOf(750L)
        server.shutdown()
    }

    private fun endpoint(): String = server.url("/openai/v1/chat/completions").toString()

    private val replyJson =
        """{"id":"chatcmpl-1","choices":[{"index":0,"message":{"role":"assistant","content":"{\"diagnosis\":\"d\"}"}}]}"""

    // ---- The pure parser -------------------------------------------------

    @Test
    fun parseReturnsContentOfFirstChoice() {
        assertEquals("{\"diagnosis\":\"d\"}", AiChatClient.parseChatContent(replyJson))
    }

    @Test
    fun parseReturnsNullForMalformedPayloads() {
        assertNull(AiChatClient.parseChatContent("not json"))
        assertNull(AiChatClient.parseChatContent("""{"error":{"message":"bad key"}}"""))
        assertNull(AiChatClient.parseChatContent("""{"choices":[]}"""))
        assertNull(AiChatClient.parseChatContent("""{"choices":[{"message":{"role":"assistant"}}]}"""))
        assertNull(AiChatClient.parseChatContent("""{"choices":[{"message":{"content":"  "}}]}"""))
    }

    // ---- The client against a local server -------------------------------

    @Test
    fun blankKeyIsNoKeyAndMakesNoRequest() = runBlocking {
        val result = AiChatClient().chat(
            apiKey = " ",
            messages = listOf(AiChatMessage("user", "lyrics are wrong")),
            endpointUrl = endpoint(),
        )
        assertEquals(AiChatResult.NoKey, result)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun successfulChatReturnsContentAndSendsTheContractShape() = runBlocking {
        server.enqueue(MockResponse().setBody(replyJson))
        val result = AiChatClient().chat(
            apiKey = "test-key",
            messages = listOf(
                AiChatMessage("system", "you are the fixer"),
                AiChatMessage("user", "lyrics are wrong"),
            ),
            endpointUrl = endpoint(),
        )
        assertEquals(AiChatResult.Ok("{\"diagnosis\":\"d\"}"), result)

        val request = server.takeRequest(5, TimeUnit.SECONDS)
        assertTrue(request != null)
        assertEquals("POST", request.method)
        assertEquals("Bearer test-key", request.getHeader("Authorization"))
        val body = request.body.readUtf8()
        assertTrue(body.contains("\"model\":\"${AiChatClient.DEFAULT_MODEL}\""))
        assertTrue(body.contains("\"temperature\":0.2"))
        assertTrue(body.contains("\"role\":\"system\""))
        assertTrue(body.contains("\"content\":\"lyrics are wrong\""))
    }

    @Test
    fun serverErrorIsRetriedOnceThenSucceeds() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setBody(replyJson))
        val result = AiChatClient().chat(
            apiKey = "test-key",
            messages = listOf(AiChatMessage("user", "help")),
            endpointUrl = endpoint(),
        )
        assertTrue(result is AiChatResult.Ok)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun persistentServerErrorReportsHttpError() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(503))
        val result = AiChatClient().chat(
            apiKey = "test-key",
            messages = listOf(AiChatMessage("user", "help")),
            endpointUrl = endpoint(),
        )
        assertEquals(AiChatResult.HttpError(503), result)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun refusalIsNotRetried() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(400))
        val result = AiChatClient().chat(
            apiKey = "test-key",
            messages = listOf(AiChatMessage("user", "help")),
            endpointUrl = endpoint(),
        )
        assertEquals(AiChatResult.HttpError(400), result)
        assertEquals(1, server.requestCount)
    }
}
