package com.music.sonariq.data.aifix

import com.music.sonariq.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * One message in a chat exchange with the AI service: a [role] ("system",
 * "user" or "assistant", in the service's own vocabulary) and its text.
 */
data class AiChatMessage(val role: String, val content: String)

/**
 * How one [AiChatClient.chat] call ended.
 *
 * The outcomes are kept distinct because the fixer UI answers each one
 * differently: [Ok] carries a plan to show the user, [NoKey] means this
 * build has no AI credential and the feature is dormant, [HttpError] is
 * the service refusing or failing with a status worth reporting, and
 * [NetworkError] is the request never getting an answer at all.
 */
sealed interface AiChatResult {
    /** The assistant's reply text, exactly as the service returned it. */
    data class Ok(val content: String) : AiChatResult

    /** No credential was handed in, so no request was made. */
    data object NoKey : AiChatResult

    /** The service answered with a non-success HTTP status. */
    data class HttpError(val code: Int) : AiChatResult

    /** The request could not be completed, or its answer did not parse. */
    data object NetworkError : AiChatResult
}

/**
 * A minimal chat-completions client for the AI service, shaped after
 * [com.music.sonariq.data.lyrics.TranscriptionClient]: the same OkHttp
 * stack, the same asynchronous cancellable call, the same rule that the
 * credential is handed in by the caller and never appears in source, in
 * Settings, or in a log line.
 *
 * The credential is the owner's one key, injected into the app at build
 * time. A build without it passes a blank key and gets
 * [AiChatResult.NoKey] back without a request being made — the fixer is
 * dormant, exactly as though it did not exist.
 *
 * The request is a single JSON POST: the model, the caller's messages,
 * and a low temperature (0.2), because the fixer is asked for one strict
 * JSON plan (see [AiFixPrompt]) and creativity is the opposite of what a
 * repair plan wants. No response format is forced on the service: the
 * plan parser downstream is defensive about fences and prose, and
 * demanding a format some deployments reject would trade a parseable
 * answer for an error.
 *
 * Transient failures — a dropped connection, a rate limit, a server
 * error — are retried once inside a call, after a short wait: they are
 * the far side having a moment, and the user should not have to ask
 * twice for the same diagnosis. Any other refusal is final, and a
 * successful answer whose body does not parse is final too: asking
 * again would get the same answer slower.
 *
 * The request runs as an asynchronous call tied to the caller's
 * coroutine, so cancelling the caller cancels the request on the wire —
 * a fixer screen closed mid-thought does not keep a request nobody is
 * waiting for alive.
 */
class AiChatClient {

    private val client by lazy {
        // Derived from the shared client, so the connection pool and DNS
        // stay common — only the deadlines differ. A chat answer is a
        // whole diagnosis thought through on the far side, so the read
        // deadline is sized for thinking, not for a lookup.
        Http.client.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Sends [messages] to the chat endpoint under [apiKey] and returns
     * the assistant's reply, or the reason there is none.
     *
     * [endpointUrl] and [model] exist so tests can point the client at a
     * local server; every real caller takes the defaults. Never logs
     * [apiKey], the request headers, or the message contents.
     */
    suspend fun chat(
        apiKey: String,
        messages: List<AiChatMessage>,
        endpointUrl: String = DEFAULT_ENDPOINT,
        model: String = DEFAULT_MODEL,
    ): AiChatResult {
        if (apiKey.isBlank()) return AiChatResult.NoKey
        return withContext(Dispatchers.IO) {
            var attempt = 0
            var result: AiChatResult = AiChatResult.NetworkError
            var settled = false
            while (!settled) {
                when (val outcome = requestOnce(apiKey, messages, endpointUrl, model)) {
                    is Attempt.Answered -> {
                        result = outcome.result
                        settled = true
                    }
                    is Attempt.Retryable -> {
                        result = outcome.asResult
                        if (attempt < RETRY_DELAYS_MS.size) {
                            delay(RETRY_DELAYS_MS[attempt])
                            attempt += 1
                        } else {
                            settled = true
                        }
                    }
                }
            }
            result
        }
    }

    /** How one chat request ended, for [chat]'s retry policy. */
    private sealed interface Attempt {
        /** A final answer, success or refusal: not retried. */
        data class Answered(val result: AiChatResult) : Attempt

        /**
         * A dropped connection, a rate limit, or a server error: worth
         * one more ask. [asResult] is what the caller gets if the retry
         * budget runs out first.
         */
        data class Retryable(val asResult: AiChatResult) : Attempt
    }

    /**
     * One request, run as an asynchronous call bound to the caller's
     * coroutine: cancelling the caller cancels the call on the wire (see
     * the class doc). The JSON body is built per attempt — a body is
     * consumed by being sent, and a retry must send a whole one.
     */
    private suspend fun requestOnce(
        apiKey: String,
        messages: List<AiChatMessage>,
        endpointUrl: String,
        model: String,
    ): Attempt = suspendCancellableCoroutine { continuation ->
        val payload = buildJsonObject {
            put("model", model)
            put(
                "messages",
                buildJsonArray {
                    messages.forEach { message ->
                        add(
                            buildJsonObject {
                                put("role", message.role)
                                put("content", message.content)
                            },
                        )
                    }
                },
            )
            put("temperature", TEMPERATURE)
        }
        val request = Request.Builder()
            .url(endpointUrl)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (continuation.isActive) {
                    continuation.resume(Attempt.Retryable(AiChatResult.NetworkError))
                }
            }

            override fun onResponse(call: Call, response: okhttp3.Response) {
                val outcome = response.use {
                    when {
                        it.isSuccessful -> it.body?.string()
                            ?.let { text -> parseChatContent(text) }
                            ?.let { content -> Attempt.Answered(AiChatResult.Ok(content)) }
                            // A success status with a body that does not
                            // parse is not transient: the same ask would
                            // be answered the same way.
                            ?: Attempt.Answered(AiChatResult.NetworkError)
                        it.code == 429 || it.code >= 500 ->
                            Attempt.Retryable(AiChatResult.HttpError(it.code))
                        else -> Attempt.Answered(AiChatResult.HttpError(it.code))
                    }
                }
                if (continuation.isActive) continuation.resume(outcome)
            }
        })
    }

    companion object {
        /** The chat endpoint this build talks to. */
        const val DEFAULT_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"

        /** The chat model asked for, named by the service's catalogue. */
        const val DEFAULT_MODEL = "openai/gpt-oss-120b"

        private const val CONNECT_TIMEOUT_SECONDS = 15L
        private const val READ_TIMEOUT_SECONDS = 45L

        /**
         * How creative the service may be. Low on purpose: the reply is
         * a repair plan in a strict shape, not prose to be savoured.
         */
        private const val TEMPERATURE = 0.2

        /**
         * The wait before the one retry of a [chat] call, in
         * milliseconds — its length is the retry count. A `var` so tests
         * can run the policy at full speed.
         */
        internal var RETRY_DELAYS_MS: List<Long> = listOf(750L)

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val chatJson = Json { ignoreUnknownKeys = true; isLenient = true }

        /**
         * The assistant's text out of a chat-completions answer: the
         * `content` of the first entry of `choices`, read as its
         * message's content.
         *
         * Null for anything else — a body that is not JSON, an error
         * payload, a missing or empty choices list, a message with no
         * usable content. Pure and internal so the shape of the answer
         * is testable without a network.
         */
        internal fun parseChatContent(body: String): String? {
            val root = runCatching { chatJson.parseToJsonElement(body).jsonObject }
                .getOrNull() ?: return null
            val choices = runCatching { root["choices"]?.jsonArray }.getOrNull()
                ?: return null
            val first = choices.firstOrNull() ?: return null
            val message = runCatching { first.jsonObject["message"]?.jsonObject }
                .getOrNull() ?: return null
            return message["content"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
        }
    }
}
