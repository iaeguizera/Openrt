package app.openrt.nativeapp

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.SocketTimeoutException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.util.concurrent.atomic.AtomicBoolean

internal class HttpStatusException(val statusCode: Int, message: String, val retryAfterMs: Long? = null) : IOException(message)

internal data class ToolCallRequest(
    val id: String,
    val name: String,
    val arguments: String,
    val extraContent: String? = null
)

internal data class SseResult(
    val content: String,
    val toolCalls: List<ToolCallRequest>,
    val finishReason: String,
    val model: String = "",
    val upstreamProvider: String? = null
)

internal data class SseMetadata(val model: String = "", val upstreamProvider: String? = null)

/** Reads only explicit string metadata returned by the API; never guesses the upstream route. */
internal fun mergeSseMetadata(data: JSONObject, previous: SseMetadata): SseMetadata {
    val model = data.optString("model").takeIf { it.isNotBlank() && it != "null" } ?: previous.model
    val namedProvider = data.optString("provider_name")
        .takeIf { it.isNotBlank() && it != "null" }
    val provider = namedProvider ?: (data.opt("provider") as? String)
        ?.takeIf { it.isNotBlank() && it != "null" }
        ?: previous.upstreamProvider
    return SseMetadata(model, provider)
}

private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
private const val UI_THROTTLE_MS = 40L

/** Executes a plain SSE chat completion with throttled UI updates and real HTTP cancellation. */
internal suspend fun executeSse(call: Call, provider: String, onText: (String) -> Unit): String {
    val result = executeSseAgent(call, provider, allowToolCalls = false, onText = onText)
    if (result.content.isEmpty()) {
        throw IOException("$provider: o modelo não retornou texto.")
    }
    return result.content
}

/**
 * Executes an OpenAI-compatible SSE stream supporting incremental text and `delta.tool_calls`.
 * Reuses a single Main Looper Handler and throttles UI snapshots (~40 ms) to avoid jank.
 */
internal suspend fun executeSseAgent(
    call: Call,
    provider: String,
    allowToolCalls: Boolean = true,
    firstTokenTimeoutMs: Long = 17_000L,
    onText: (String) -> Unit
): SseResult = suspendCancellableCoroutine { continuation ->
    val cancelled = AtomicBoolean(false)
    val closed = AtomicBoolean(false)
    val resumed = AtomicBoolean(false)
    val waitingForFirstToken = AtomicBoolean(firstTokenTimeoutMs > 0L)
    val firstTokenTimeout = Runnable {
        if (waitingForFirstToken.compareAndSet(true, false) && resumed.compareAndSet(false, true)) {
            cancelled.set(true)
            continuation.resumeWithException(
                SocketTimeoutException("$provider: nenhum conteúdo recebido em ${firstTokenTimeoutMs} ms.")
            )
            call.cancel()
        }
    }
    fun markFirstTokenReceived() {
        if (waitingForFirstToken.compareAndSet(true, false)) {
            mainHandler.removeCallbacks(firstTokenTimeout)
        }
    }
    if (firstTokenTimeoutMs > 0L) mainHandler.postDelayed(firstTokenTimeout, firstTokenTimeoutMs)
    continuation.invokeOnCancellation {
        resumed.set(true)
        waitingForFirstToken.set(false)
        mainHandler.removeCallbacks(firstTokenTimeout)
        cancelled.set(true)
        call.cancel()
    }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            waitingForFirstToken.set(false)
            mainHandler.removeCallbacks(firstTokenTimeout)
            if (resumed.compareAndSet(false, true)) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                response.use {
                    if (!it.isSuccessful) {
                        waitingForFirstToken.set(false)
                        mainHandler.removeCallbacks(firstTokenTimeout)
                        val full = it.body?.string().orEmpty()
                        val detail = full.take(500)
                        throw HttpStatusException(
                            it.code,
                            "$provider: HTTP ${it.code}${if (detail.isNotBlank()) " — $detail" else ""}",
                            if (it.code == 429) retryAfterMs(it.headers, full, provider) else null
                        )
                    }
                    val body = it.body ?: throw IOException("$provider: resposta vazia")
                    val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                    val answer = StringBuilder()
                    val toolBuffers = linkedMapOf<Int, MutableToolCall>()
                    var finishReason = ""
                    var metadata = SseMetadata()
                    var looseExtra: String? = null
                    var done = false
                    var lastEmitMs = 0L

                    fun emitSnapshot(force: Boolean) {
                        if (answer.isEmpty()) return
                        val now = SystemClock.uptimeMillis()
                        if (!force && now - lastEmitMs < UI_THROTTLE_MS) return
                        lastEmitMs = now
                        val snapshot = answer.toString()
                        mainHandler.post {
                            // Partial snapshots are valid only while this response is still open.
                            if (!cancelled.get() && !closed.get()) onText(snapshot)
                        }
                    }

                    val nonSseBuffer = StringBuilder()

                    while (continuation.isActive) {
                        val line = reader.readLine() ?: break
                        if (!line.startsWith("data:")) {
                            if (answer.isEmpty() && toolBuffers.isEmpty() && nonSseBuffer.length < 4_000) {
                                nonSseBuffer.append(line).append('\n')
                            }
                            continue
                        }
                        val raw = line.removePrefix("data:").trim()
                        if (raw == "[DONE]") {
                            done = true
                            break
                        }
                        val data = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                        metadata = mergeSseMetadata(data, metadata)
                        data.optJSONObject("error")?.let { err ->
                            val message = "$provider: ${err.optString("message", "erro de geração")}"
                            if (err.optInt("code") == 429 || err.optString("code") == "429" || err.optString("type").contains("rate_limit", true)) {
                                throw HttpStatusException(429, message, retryAfterMs(it.headers, raw, provider))
                            }
                            throw IllegalStateException(message)
                        }
                        val choice = data.optJSONArray("choices")?.optJSONObject(0) ?: continue
                        val reason = choice.optString("finish_reason", "")
                        if (reason.isNotBlank() && reason != "null") finishReason = reason

                        val delta = choice.optJSONObject("delta") ?: continue
                        delta.optJSONObject("extra_content")?.let { extra -> looseExtra = extra.toString() }
                        // Hidden reasoning is meaningful activity: do not switch providers while a
                        // reasoning model is actively generating before its visible answer.
                        val reasoningChunk = delta.optString("reasoning", "")
                            .ifBlank { delta.optString("reasoning_content", "") }
                        if (reasoningChunk.isNotBlank()) markFirstTokenReceived()
                        val chunk = delta.optString("content", "")
                        if (chunk.isNotEmpty() && chunk != "null") {
                            markFirstTokenReceived()
                            answer.append(chunk)
                            emitSnapshot(force = false)
                        }

                        if (allowToolCalls) {
                            val calls = delta.optJSONArray("tool_calls")
                            if (calls != null && calls.length() > 0) {
                                markFirstTokenReceived()
                                for (i in 0 until calls.length()) {
                                    val tc = calls.optJSONObject(i) ?: continue
                                    val callId = tc.optString("id", "").takeUnless { s -> s == "null" }.orEmpty()
                                    var index = tc.optInt("index", if (callId.isNotBlank()) ((toolBuffers.keys.maxOrNull() ?: -1) + 1) else (toolBuffers.keys.lastOrNull() ?: 0))
                                    val current = toolBuffers[index]
                                    // chamadas paralelas não podem se fundir na mesma posição
                                    if (callId.isNotBlank() && current != null && current.id.isNotBlank() && current.id != callId) {
                                        index = (toolBuffers.keys.maxOrNull() ?: -1) + 1
                                    }
                                    val entry = toolBuffers.getOrPut(index) { MutableToolCall() }
                                    val id = tc.optString("id", "").takeUnless { s -> s == "null" }.orEmpty()
                                    if (id.isNotBlank()) entry.id = id
                                    // Preserve Gemini thought_signature inside extra_content.google.thought_signature
                                    tc.optJSONObject("extra_content")?.let { extra ->
                                        entry.extraContent = extra.toString()
                                    }
                                    val fn = tc.optJSONObject("function")
                                    if (fn != null) {
                                        val name = fn.optString("name", "").takeUnless { s -> s == "null" }.orEmpty()
                                        if (name.isNotBlank()) entry.name.append(name)
                                        val args = fn.optString("arguments", "").takeUnless { s -> s == "null" }.orEmpty()
                                        if (args.isNotEmpty()) entry.arguments.append(args)
                                    }
                                }
                            }
                        }
                    }

                    if (!continuation.isActive) return
                    toolBuffers.values.firstOrNull()?.let { if (it.extraContent == null) it.extraContent = looseExtra }
                    val toolCalls = toolBuffers.values
                        .filter { it.name.isNotBlank() }
                        .mapIndexed { idx, entry ->
                            ToolCallRequest(
                                id = entry.id.ifBlank { "call_${System.currentTimeMillis()}_$idx" },
                                name = entry.name.toString().trim(),
                                arguments = entry.arguments.toString().ifBlank { "{}" },
                                extraContent = entry.extraContent
                            )
                        }

                    val completed = done || finishReason in setOf("tool_calls", "stop", "length", "content_filter")
                    if (!completed && answer.isEmpty() && toolCalls.isEmpty() && nonSseBuffer.isNotBlank()) {
                        val rawNonSse = nonSseBuffer.toString().trim()
                        val errObj = runCatching { JSONObject(rawNonSse).optJSONObject("error") }.getOrNull()
                        if (errObj != null) {
                            val msg = "$provider: ${errObj.optString("message", "erro de geração")}"
                            val isRate = errObj.optInt("code") == 429 || errObj.optString("code") == "429" ||
                                errObj.optString("type").contains("rate_limit", true)
                            if (isRate) throw HttpStatusException(429, msg, retryAfterMs(it.headers, rawNonSse, provider))
                            throw IllegalStateException(msg)
                        }
                    }
                    if (!completed) {
                        throw IOException("$provider: conexão encerrada antes da conclusão; resposta incompleta descartada.")
                    }
                    if (answer.isEmpty() && toolCalls.isEmpty()) {
                        throw IOException("$provider: o modelo não retornou texto nem chamadas de ferramenta.")
                    }
                    val completedResult = SseResult(
                        answer.toString(), toolCalls, finishReason, metadata.model, metadata.upstreamProvider
                    )
                    // Deliver the final snapshot before resuming the caller. Intermediate callbacks
                    // queued on the main looper are suppressed after close; this final one must not be.
                    if (completedResult.content.isNotEmpty()) {
                        mainHandler.post {
                            if (!cancelled.get()) runCatching { onText(completedResult.content) }
                            if (resumed.compareAndSet(false, true)) continuation.resume(completedResult)
                        }
                    } else if (resumed.compareAndSet(false, true)) {
                        continuation.resume(completedResult)
                    }
                }
            } catch (e: Exception) {
                if (resumed.compareAndSet(false, true)) continuation.resumeWithException(e)
            } finally {
                waitingForFirstToken.set(false)
                mainHandler.removeCallbacks(firstTokenTimeout)
                closed.set(true)
            }
        }
    })
}

private class MutableToolCall(
    var id: String = "",
    val name: StringBuilder = StringBuilder(),
    val arguments: StringBuilder = StringBuilder(),
    var extraContent: String? = null
)
