package com.portal.tv.search

import com.portal.tv.R
import org.json.JSONArray
import com.portal.tv.search.Sse.text
import com.portal.tv.text.str
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Talks to an OpenAI-compatible chat server and streams the answer as it is written. The hosted services in
 * [AiProvider] are reached through their own OpenAI-compatible addresses, so one client covers them all.
 */
object LlmClient {

    private const val CONNECT_TIMEOUT_MS = 15_000

    /** Google's documented stand-in for a missing thought signature. */
    internal const val GEMINI_SKIP_SIGNATURE = "skip_thought_signature_validator"
    /**
     * How long to wait in silence for the server. A local model can take a while to start answering:
     * it may be loading, working through a long chat, or thinking before its first word.
     */
    private const val READ_TIMEOUT_MS = 180_000

    /**
     * A healthy server ends an answer with a finish reason, [DONE] and a closed connection, but some stop after the last
     * word and send none of them, which left the answer looking unfinished until the long wait above ran out. So once an
     * answer has begun and the server goes quiet for [statusAfterMs], Portal asks the server (see [ServerStatus]) whether
     * it is still working. Idle twice running means the answer is over; busy means keep waiting. A server that can't be
     * asked is taken to be finished after [silenceEndsAnswerMs] of silence. Reasoning and keep-alive lines count as the
     * server still being there. Tests shorten these.
     */
    @Volatile internal var statusAfterMs = 4_000L
    @Volatile internal var statusPollMs = 2_000L
    @Volatile internal var silenceEndsAnswerMs = 15_000L

    /** Thrown with a short, user-readable reason. */
    open class LlmException(message: String) : Exception(message)

    /** The request was bigger than the model's context. */
    class ContextTooLongException(message: String) : LlmException(message)

    /** What the model said, and any tools it asked to run instead of (or after) saying it. */
    data class Reply(val text: String, val toolCalls: List<ToolCall>)

    /** The server doesn't support tools (llama.cpp, for one, needs to be started with --jinja). */
    class ToolsNotSupportedException(message: String) : LlmException(message)

    /**
     * Sends [messages] and calls [onText] with each piece of the answer. Blocks, so call it off the
     * main thread. Returns the whole answer. Throws [LlmException] with a short reason on failure.
     */
    fun stream(
        base: String,
        model: String,
        apiKey: String?,
        messages: List<ChatMessage>,
        onText: (String) -> Unit
    ): String = streamWithTools(base, model, apiKey, messages, null, onText).text

    /**
     * Like [stream], but offers the model [tools]. If it decides to use one, the reply carries
     * [Reply.toolCalls] and usually no text. Throws [ToolsNotSupportedException] when the server
     * refuses a request that includes tools.
     */
    fun streamWithTools(
        base: String,
        model: String,
        apiKey: String?,
        messages: List<ChatMessage>,
        tools: org.json.JSONArray?,
        onText: (String) -> Unit
    ): Reply {
        Endpoint.problem(base)?.let { throw LlmException(it) }
        val body = requestBody(model, messages, tools, AiProvider.forBase(base))
        // A failure before anything came back (a stale connection, a server that was busy or still
        // waking up) is tried once more on a fresh connection; asking again usually just works.
        var lastFailure: LlmException? = null
        repeat(2) { attempt ->
            val sentAnything = booleanArrayOf(false)
            try {
                return exchange(base, apiKey, body, tools != null, sentAnything) { piece ->
                    sentAnything[0] = true
                    onText(piece)
                }
            } catch (e: RetryableFailure) {
                lastFailure = e.failure
                if (sentAnything[0]) throw e.failure
            }
        }
        throw lastFailure ?: LlmException(str(R.string.couldnt_reach_server))
    }

    /**
     * The finished reply. A model that wrote its tool call as text, <tool_call>{...}</tool_call>,
     * instead of a structured call still gets its tool run, and the tags stay out of the answer.
     */
    private fun finish(text: String, structured: List<ToolCall>): Reply {
        val found = ToolCallText.extract(text)
        return Reply(found.text, structured.ifEmpty { found.calls })
    }

    /**
     * [reply], unless it carries nothing: no words and no tool call. A model can end its turn properly having written
     * nothing (all of it spent thinking, say), and showing that as an answer leaves an empty bubble, so it counts as a
     * failure before anything was said, and is asked once more.
     */
    private fun nonEmpty(reply: Reply): Reply {
        if (reply.text.isBlank() && reply.toolCalls.isEmpty()) throw RetryableFailure(LlmException(str(R.string.ai_sent_no_answer)))
        return reply
    }

    /** A failure that happened before the model had answered, so asking again is safe. */
    private class RetryableFailure(val failure: LlmException) : Exception()

    private fun exchange(
        base: String, apiKey: String?, body: String, toolsSent: Boolean,
        sentAnything: BooleanArray, onText: (String) -> Unit
    ): Reply {
        val connection = URL(Endpoint.chatUrl(base)).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "text/event-stream")
            // A new connection every time: a kept-alive one the server has already closed fails on its first use.
            connection.setRequestProperty("Connection", "close")
            if (!apiKey.isNullOrEmpty()) connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.outputStream.use { it.write(body.toByteArray()) }

            val code = connection.responseCode
            if (code !in 200..299) throw describe(code, connection, toolsSent = toolsSent, provider = AiProvider.forBase(base))

            val answer = StringBuilder()
            val calls = ToolCallAccumulator()
            // A watchdog: if the server goes quiet after the answer has begun, find out whether it is still working, and
            // if it isn't close the connection, which ends the read. Hosted services end their answers properly and have
            // no status to ask for, so for them silence alone decides.
            val askStatus = AiProvider.forBase(base).reportsStatus
            val lastData = java.util.concurrent.atomic.AtomicLong(System.nanoTime())
            val begun = java.util.concurrent.atomic.AtomicBoolean(false)
            val silent = java.util.concurrent.atomic.AtomicBoolean(false)
            val watchdog = Thread {
                try {
                    var idleSeen = 0
                    var seenAt = 0L
                    while (true) {
                        Thread.sleep(minOf(250L, statusPollMs))
                        val lastNanos = lastData.get()
                        val quietMs = (System.nanoTime() - lastNanos) / 1_000_000
                        if (!begun.get() || quietMs < statusAfterMs) { idleSeen = 0; continue }
                        // Ask now and then, not on every tick.
                        val sinceAsk = (System.nanoTime() - seenAt) / 1_000_000
                        val askNow = seenAt == 0L || sinceAsk >= statusPollMs
                        var ended = false
                        if (askNow) {
                            seenAt = System.nanoTime()
                            when (if (askStatus) ServerStatus.idle(base, apiKey) else null) {
                                // Idle on two asks in a row, with nothing arriving between: it is over, not between words.
                                true -> { idleSeen++; if (idleSeen >= 2 && lastData.get() == lastNanos) ended = true }
                                false -> idleSeen = 0
                                null -> if (quietMs > silenceEndsAnswerMs) ended = true
                            }
                        }
                        if (ended) {
                            silent.set(true)
                            connection.disconnect()
                            return@Thread
                        }
                    }
                } catch (e: InterruptedException) {
                    // the answer finished by itself
                }
            }.apply { isDaemon = true; start() }
            try {
                connection.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        lastData.set(System.nanoTime())
                        when (val event = Sse.parse(line)) {
                            is Sse.Event.Text -> { begun.set(true); answer.append(event.text); onText(event.text) }
                            is Sse.Event.ToolDeltas -> { begun.set(true); sentAnything[0] = true; calls.add(event.deltas) }
                            is Sse.Event.Error -> throw LlmException(event.message.take(120))
                            Sse.Event.Done -> return nonEmpty(finish(answer.toString(), calls.calls()))
                            null -> {}
                        }
                        // The finish reason is the end of the answer, whether or not [DONE] and a closed connection follow.
                        if (Sse.isFinal(line)) return nonEmpty(finish(answer.toString(), calls.calls()))
                    }
                }
            } catch (e: java.io.IOException) {
                // The watchdog closed the connection on a server that had finished without saying so.
                if (silent.get()) return nonEmpty(finish(answer.toString(), calls.calls()))
                throw e
            } finally {
                watchdog.interrupt()
            }
            return nonEmpty(finish(answer.toString(), calls.calls()))
        } catch (e: LlmException) {
            throw e
        } catch (e: RetryableFailure) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw RetryableFailure(LlmException(str(R.string.server_took_too_long_answer)))
        } catch (e: java.io.IOException) {
            throw RetryableFailure(LlmException(str(R.string.couldnt_reach_server)))
        } finally {
            connection.disconnect()
        }
    }

    /** The JSON for a chat request, including the tool calls and tool answers of an in-progress question. */
    internal fun requestBody(
        model: String, messages: List<ChatMessage>, tools: org.json.JSONArray?, provider: AiProvider = AiProvider.CUSTOM
    ): String {
        val json = JSONObject()
            .put("model", Endpoint.modelFor(model))
            .put("stream", true)
            .put("messages", JSONArray().also { array ->
                messages.forEach { m ->
                    val o = JSONObject().put("role", m.role).put("content", m.content)
                    if (m.toolCalls.isNotEmpty()) {
                        o.put("tool_calls", JSONArray().also { calls ->
                            m.toolCalls.forEachIndexed { i, c ->
                                val call = JSONObject()
                                    .put("id", c.id)
                                    .put("type", "function")
                                    .put("function", JSONObject().put("name", c.name).put("arguments", c.arguments))
                                val extra = c.extra?.let { try { JSONObject(it) } catch (e: Exception) { null } }
                                when {
                                    extra != null -> call.put("extra_content", extra)
                                    // Gemini 3 and later refuse a step whose first call has no thought signature. One
                                    // that came back without any (a call Portal read from the text, say) gets the value
                                    // Google documents for skipping the check.
                                    provider == AiProvider.GEMINI && i == 0 -> call.put("extra_content", JSONObject()
                                        .put("google", JSONObject().put("thought_signature", GEMINI_SKIP_SIGNATURE)))
                                }
                                calls.put(call)
                            }
                        })
                    }
                    m.toolCallId?.let { o.put("tool_call_id", it) }
                    array.put(o)
                }
            })
        if (tools != null) json.put("tools", tools)
        return json.toString()
    }

    /** The models the server offers, or null if it can't be asked. Blocks, so call it off the main thread. */
    fun listModels(base: String, apiKey: String?): List<String>? {
        if (Endpoint.problem(base) != null) return null
        val provider = AiProvider.forBase(base)
        val connection = URL(ModelList.url(base, provider)).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            ModelList.headers(provider, apiKey).forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (connection.responseCode !in 200..299) null
            else ModelList.parse(connection.inputStream.bufferedReader().readText(), provider)
        } catch (e: java.io.IOException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    /** A one-line check that the address, model and key work: asks for a single word. */
    fun test(base: String, model: String, apiKey: String?): String? = try {
        stream(base, model, apiKey, listOf(ChatMessage("user", "Reply with the word ok.")), {})
        null
    } catch (e: LlmException) {
        e.message ?: str(R.string.couldnt_connect)
    }

    private fun describe(code: Int, connection: HttpURLConnection, toolsSent: Boolean, provider: AiProvider): LlmException {
        val detail = try {
            JSONObject(connection.errorStream?.bufferedReader()?.readText() ?: "")
                .optJSONObject("error")?.text("message").orEmpty()
        } catch (e: Exception) { "" }
        if (Compaction.isContextError(code, detail)) return ContextTooLongException(str(R.string.chat_too_long_for_model))
        if (toolsSent && isToolsError(code, detail)) return ToolsNotSupportedException(str(R.string.server_doesnt_support_tools))
        return LlmException(errorText(code, detail, provider))
    }

    /** The short reason to show for an error [code], naming the service it came from. */
    internal fun errorText(code: Int, detail: String, provider: AiProvider): String {
        val who = provider.speaker
        return when (code) {
            // The service's own words say why (a mistyped key, no credit, a model the key may not use), so keep them.
            401, 403 -> str(R.string.rejected_api_key, who) + detail.trim().take(120).let { if (it.isEmpty()) "" else ": $it" }
            404 -> if (provider == AiProvider.CUSTOM) str(R.string.server_doesnt_know_address_or_model)
                else str(R.string.doesnt_know_model_pick_one_from_list, who)
            // A hosted service also says this when the account is out of credit or over a free tier's limit.
            429 -> if (provider == AiProvider.CUSTOM) str(R.string.server_says_slow_down_try_again_soon)
                else str(R.string.says_slow_down_or_account_out_credit_try, who)
            in 500..599 -> str(R.string.had_problem, who, code)
            else -> detail.take(100).ifEmpty { str(R.string.answered_with_error, who, code) }
        }
    }

    /** True when an error from a request that included tools says the server can't handle them. */
    internal fun isToolsError(status: Int, message: String): Boolean {
        if (status < 400) return false
        val text = message.lowercase()
        // Gemini's "Function call … is missing a thought_signature" is about one call, not tools as a whole.
        if (text.contains("thought_signature") || text.contains("thought signature")) return false
        return listOf("tool", "function call", "function_call", "jinja").any { text.contains(it) }
    }
}
