package org.example.ai

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

/**
 * Serve ANY [AiEngine] (e.g. our own [OwnAiEngine], or a [SafetyFilteredEngine]-wrapped one) as a
 * **local, free, no-key OpenAI-compatible HTTP server** on `localhost`.
 *
 * Why: put "our AI" on a local host without cloud, keys, cost, or network egress. Then call it from
 * our own `RemoteLlmEngine` (`localOpenWeight`/`localOllama`-style `requireKey=false`), from `web/`,
 * from Android (against a JVM backend), or any OpenAI-compatible client.
 *
 * Endpoints (OpenAI-compatible):
 *  - `POST /v1/chat/completions` (also `/chat/completions`) -> chat completion
 *  - `GET  /v1/models`           -> list with one model
 *  - `OPTIONS *`                 -> CORS preflight (204); `Access-Control-Allow-Origin: *`
 *
 * Request JSON: `{"model":..., "messages":[{"role":"system|user|assistant","content":...}],
 * "temperature":0.7, "max_tokens":256, "seed":null}`. Response:
 * `{"id","object":"chat.completion","created","model","choices":[{"index":0,"message":
 * {"role":"assistant","content"},"finish_reason"}],"usage":{"prompt_tokens","completion_tokens",
 * "total_tokens"}}`.
 *
 * HONEST LIMITS:
 *  - **JVM-only** (`com.sun.net.httpserver`, JDK `jdk.httpserver`); NOT for Android device itself;
 *    use it as a backend. Binds `127.0.0.1` by default (local only); **no auth** because local;
 *    **do NOT expose to a network without adding auth + safety + rate limiting**.
 *  - **No secrets.** Quality = whatever the wrapped [AiEngine] produces; our [OwnAiEngine] is a
 *    weak statistical baseline. `max_tokens`/`temperature`/`seed` passed through. Thread-safe via
 *    `synchronized`. This does NOT make our own model smart; it just hosts it locally.
 */
class LocalLlmServer(
    val engine: AiEngine,
    val host: String = "127.0.0.1",
    val port: Int = DEFAULT_PORT,
    /**
     * Optional shared secret for PUBLIC hosting. `null` (default) = no auth (safe on localhost,
     * NOT safe on `0.0.0.0`/public). When set, requires `Authorization: Bearer <token>` (or
     * `X-Api-Key`). This is YOUR generated token, NOT a provider key; never commit/log it.
     * CORS preflight (`OPTIONS`) is allowed unauthenticated. This reduces risk; still add
     * rate-limiting + safety + moderation in front for production.
     */
    val authToken: String? = null,
) {
    private var server: HttpServer? = null
    private val lock = Any()

    /** Actual bound port (== requested `port`, or the ephemeral chosen when `port == 0`). */
    val boundPort: Int get() = server?.address?.port ?: port

    /** OpenAI-compatible base URL including `/v1`, for `RemoteLlmEngine`. */
    val baseUrlV1: String get() = "http://$host:$boundPort/v1"

    /** Start listening. Returns `this`. Throws if port unavailable. */
    fun start(): LocalLlmServer {
        val s = HttpServer.create(InetSocketAddress(host, port), 0)
        s.createContext("/v1/chat/completions", ::handleChat)
        s.createContext("/chat/completions", ::handleChat)
        s.createContext("/v1/models", ::handleModels)
        s.createContext("/", ::handleRoot)
        s.executor = null
        s.start()
        server = s
        return this
    }

    /** Stop listening. */
    fun stop() {
        server?.stop(0)
        server = null
    }

    private fun handleRoot(exchange: HttpExchange) {
        if (exchange.requestMethod == "OPTIONS") return respond(exchange, 204, "", cors = true)
        respond(exchange, 200, Json.obj("name" to Json.str("Anubad_AI LocalLlmServer"), "endpoints" to Json.arr(listOf(Json.str("/v1/chat/completions"), Json.str("/v1/models")))).stringify(), cors = true)
    }

    private fun handleModels(exchange: HttpExchange) {
        if (exchange.requestMethod == "OPTIONS") return respond(exchange, 204, "", cors = true)
        if (!authorized(exchange)) return respond(exchange, 401, errorJson("unauthorized"), cors = true)
        val body = Json.obj(
            "object" to Json.str("list"),
            "data" to Json.arr(listOf(Json.obj("id" to Json.str(engine.modelId), "object" to Json.str("model"), "owned_by" to Json.str("anubad")))),
        ).stringify()
        respond(exchange, 200, body, cors = true)
    }

    private fun handleChat(exchange: HttpExchange) {
        if (exchange.requestMethod == "OPTIONS") return respond(exchange, 204, "", cors = true)
        if (!authorized(exchange)) return respond(exchange, 401, errorJson("unauthorized"), cors = true)
        if (exchange.requestMethod != "POST") return respond(exchange, 405, errorJson("method not allowed"), cors = true)
        val raw = try { exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8) } catch (e: Exception) { "" }
        try {
            val request = parseRequest(raw)
            val response = synchronized(lock) { engine.generate(request) }
            respond(exchange, 200, chatCompletionJson(response), cors = true)
        } catch (e: Exception) {
            respond(exchange, 400, errorJson(e.message ?: "bad request"), cors = true)
        }
    }

    private fun parseRequest(raw: String): AiRequest {
        val j = if (raw.isBlank()) Json.obj() else Json.parse(raw)
        val messages = (j["messages"] as? Json.Arr)?.list?.mapNotNull { m ->
            val content = m["content"]?.asString() ?: return@mapNotNull null
            AiMessage(roleWire(m["role"]?.asString()), content)
        } ?: emptyList()
        val temperature = j["temperature"]?.asDouble() ?: 0.7
        val maxTokens = (j["max_tokens"]?.asInt() ?: j["maxTokens"]?.asInt() ?: 256).coerceAtLeast(1)
        val seed = j["seed"]?.asDouble()?.toLong()
        return AiRequest(messages = messages.ifEmpty { listOf(AiMessage.user("")) }, temperature = temperature, maxTokens = maxTokens, seed = seed)
    }

    private fun roleWire(s: String?): Role = when (s?.lowercase()) {
        "system" -> Role.SYSTEM
        "assistant" -> Role.ASSISTANT
        else -> Role.USER
    }

    private fun chatCompletionJson(r: AiResponse): String {
        val pt = r.usage?.promptTokens ?: 0
        val ct = r.usage?.completionTokens ?: 0
        val finish = when (r.finishReason) { FinishReason.LENGTH -> "length"; else -> "stop" }
        return Json.obj(
            "id" to Json.str("chatcmpl-local-" + System.nanoTime()),
            "object" to Json.str("chat.completion"),
            "created" to Json.num(System.currentTimeMillis() / 1000),
            "model" to Json.str(r.modelId),
            "choices" to Json.arr(listOf(Json.obj(
                "index" to Json.num(0),
                "message" to Json.obj("role" to Json.str("assistant"), "content" to Json.str(r.text)),
                "finish_reason" to Json.str(finish),
            ))),
            "usage" to Json.obj(
                "prompt_tokens" to Json.num(pt),
                "completion_tokens" to Json.num(ct),
                "total_tokens" to Json.num(pt + ct),
            ),
        ).stringify()
    }

    private fun authorized(exchange: HttpExchange): Boolean {
        val token = authToken?.takeIf { it.isNotBlank() } ?: return true
        val auth = exchange.requestHeaders.getFirst("Authorization") ?: ""
        val apiKey = exchange.requestHeaders.getFirst("X-Api-Key") ?: ""
        return auth == "Bearer $token" || apiKey == token
    }

    private fun errorJson(msg: String): String = Json.obj("error" to Json.obj("message" to Json.str(msg), "type" to Json.str("local_error"))).stringify()

    private fun respond(exchange: HttpExchange, status: Int, body: String, cors: Boolean) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        try {
            if (cors) {
                exchange.responseHeaders.add("Access-Control-Allow-Origin", "*")
                exchange.responseHeaders.add("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
                exchange.responseHeaders.add("Access-Control-Allow-Headers", "Content-Type, Authorization")
            }
            if (status != 204) exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(status, if (status == 204) -1L else bytes.size.toLong())
            if (status != 204) exchange.responseBody.use { it.write(bytes) } else exchange.responseBody.close()
        } catch (e: Exception) { /* client went away */ } finally { exchange.close() }
    }

    companion object { const val DEFAULT_PORT: Int = 11435 }
}
