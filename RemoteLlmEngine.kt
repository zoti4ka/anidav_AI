package org.example.ai

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Raw HTTP result from a transport. */
data class HttpResult(val status: Int, val body: String)

/**
 * Pluggable HTTP POST transport.
 *
 * The default [JvmHttpTransport] uses `java.net.http.HttpClient` (JDK 11+ / JVM).
 * **Android does NOT ship `java.net.http`**, so Android supplies its own transport
 * (e.g. `java.net.HttpURLConnection` or OkHttp). Keeping transport pluggable lets the
 * whole [RemoteLlmEngine] work unchanged across JVM, Android, and tests (a fake transport
 * can return canned responses with no network).
 */
fun interface HttpTransport {
    /** POST [body] to [url] with [headers]; returns status + response body. Throws on transport error. */
    fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Long): HttpResult
}

/** Default JVM transport using `java.net.http.HttpClient`. */
class JvmHttpTransport(
    private val connectTimeoutMs: Long = 15_000,
) : HttpTransport {
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(connectTimeoutMs))
        .build()

    override fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Long): HttpResult {
        val builder = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofMillis(timeoutMs))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
        for ((k, v) in headers) builder.header(k, v)
        val response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        return HttpResult(response.statusCode(), response.body() ?: "")
    }
}

/**
 * Adapter that turns any **OpenAI-compatible** chat-completions HTTP API into an [AiEngine].
 *
 * One implementation covers several providers, because Claude (Anthropic OpenAI-compat layer),
 * ChatGPT (OpenAI), DeepSeek, **Pollinations (no-key, free)** and many local servers
 * (Ollama, llama.cpp, vLLM) all expose chat-completions. The endpoint path is configurable
 * ([chatPath]); default `/chat/completions`. See factories: [claude], [chatGpt], [deepSeek],
 * [pollinations], [localOllama], or construct directly.
 *
 * SECURITY / HONESTY:
 *  - The API key is read from an environment variable **by name** ([apiKeyEnv]) at call time;
 *    never hardcoded, stored, logged, or echoed. Nothing is sent anywhere except to [baseUrl].
 *  - [apiKey] exists for tests/local injection; prefer env. If no key is found and [requireKey]
 *    is true, a clear exception is thrown. No-key providers set [requireKey] = false.
 *  - Verified here: request-building/response-parsing ([Json]) via unit tests, AND — for the
 *    no-key [pollinations] provider — a live round trip. NOT verified here: providers that
 *    require keys (no keys in this environment), rate limits, or long-term availability.
 *  - Model names you pass must match the provider's current ids.
 *
 * @param modelId model name the provider expects.
 * @param baseUrl API root; [chatPath] is appended (no trailing-slash issues handled).
 * @param apiKeyEnv name of the environment variable holding the secret key (not the key itself); blank allowed if [requireKey] = false.
 * @param providerLabel human label for diagnostics; does not affect requests.
 * @param chatPath endpoint path appended to [baseUrl]; default "/chat/completions"; Pollinations uses "/openai".
 * @param requireKey if false, requests are sent without an Authorization header when no key exists.
 */
class RemoteLlmEngine(
    override val modelId: String,
    private val baseUrl: String,
    private val apiKeyEnv: String,
    private val providerLabel: String = "openai-compatible",
    private val apiKey: String? = null,
    private val requireKey: Boolean = true,
    private val chatPath: String = DEFAULT_CHAT_PATH,
    private val timeoutMs: Long = 60_000,
    private val transport: HttpTransport = JvmHttpTransport(),
) : AiEngine {

    override fun generate(request: AiRequest): AiResponse {
        val key = resolveApiKey()
        val body = buildRequestBody(request)
        val url = baseUrl.trimEnd('/') + "/" + chatPath.trimStart('/')

        val headers = LinkedHashMap<String, String>()
        if (key != null) headers["Authorization"] = "Bearer $key"

        val response = try {
            transport.post(url, headers, body, timeoutMs)
        } catch (e: Exception) {
            throw RemoteLlmException("Network error calling $providerLabel at $url: ${e.message}", null, e)
        }

        if (response.status !in 200..299) {
            // Body is provider error text; it does not contain our key. Truncate defensively.
            throw RemoteLlmException("$providerLabel returned HTTP ${response.status}: ${response.body.take(500)}", response.status, null)
        }
        return parseResponse(response.body)
    }

    /** Build the JSON request body. Public for testability; contains no secrets. */
    fun buildRequestBody(request: AiRequest): String {
        val messages = request.messages.map { m ->
            Json.obj(
                "role" to Json.str(roleWire(m.role)),
                "content" to Json.str(m.content),
            )
        }
        val fields = LinkedHashMap<String, Json>()
        fields["model"] = Json.str(modelId)
        fields["messages"] = Json.arr(messages)
        fields["temperature"] = Json.num(request.temperature)
        fields["max_tokens"] = Json.num(request.maxTokens)
        if (request.seed != null) fields["seed"] = Json.num(request.seed)
        return Json.obj(fields).stringify()
    }

    /** Parse an OpenAI-compatible chat-completions response. Public for testability. */
    fun parseResponse(body: String): AiResponse {
        val root = try {
            Json.parse(body)
        } catch (e: JsonException) {
            throw RemoteLlmException("Could not parse $providerLabel response JSON: ${e.message}", null, e)
        }
        root["error"]?.let { err ->
            val msg = err["message"]?.asString() ?: err.stringify()
            throw RemoteLlmException("$providerLabel error: $msg", null, null)
        }
        val choice = root["choices"]?.get(0)
            ?: throw RemoteLlmException("$providerLabel response has no choices: ${body.take(300)}", null, null)
        val text = choice["message"]?.get("content")?.asString()
            ?: choice["text"]?.asString()
            ?: ""
        val finish = when (choice["finish_reason"]?.asString()) {
            "length" -> FinishReason.LENGTH
            "stop", null -> FinishReason.STOP
            else -> FinishReason.STOP
        }
        val usageJson = root["usage"]
        val usage = usageJson?.let {
            Usage(
                promptTokens = it["prompt_tokens"]?.asInt() ?: 0,
                completionTokens = it["completion_tokens"]?.asInt() ?: 0,
            )
        }
        return AiResponse(text = text, modelId = modelId, finishReason = finish, usage = usage)
    }

    private fun resolveApiKey(): String? {
        val explicit = apiKey?.takeIf { it.isNotBlank() }
        if (explicit != null) return explicit
        val fromEnv = if (apiKeyEnv.isNotBlank()) System.getenv(apiKeyEnv)?.takeIf { it.isNotBlank() } else null
        if (fromEnv != null) return fromEnv
        if (requireKey) {
            throw RemoteLlmException(
                "No API key for $providerLabel: set environment variable '$apiKeyEnv' (value is never logged).",
                null, null,
            )
        }
        return null
    }

    private fun roleWire(role: Role): String = when (role) {
        Role.SYSTEM -> "system"
        Role.USER -> "user"
        Role.ASSISTANT -> "assistant"
    }

    companion object {
        const val DEFAULT_CHAT_PATH: String = "/chat/completions"

        /** Claude via Anthropic's OpenAI-compatible endpoint. Key env: ANTHROPIC_API_KEY. */
        fun claude(
            model: String,
            apiKeyEnv: String = "ANTHROPIC_API_KEY",
            baseUrl: String = "https://api.anthropic.com/v1",
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(model, baseUrl, apiKeyEnv, providerLabel = "claude", transport = transport)

        /** ChatGPT via OpenAI API. Key env: OPENAI_API_KEY. */
        fun chatGpt(
            model: String,
            apiKeyEnv: String = "OPENAI_API_KEY",
            baseUrl: String = "https://api.openai.com/v1",
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(model, baseUrl, apiKeyEnv, providerLabel = "chatgpt", transport = transport)

        /** DeepSeek API. Key env: DEEPSEEK_API_KEY. */
        fun deepSeek(
            model: String,
            apiKeyEnv: String = "DEEPSEEK_API_KEY",
            baseUrl: String = "https://api.deepseek.com/v1",
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(model, baseUrl, apiKeyEnv, providerLabel = "deepseek", transport = transport)

        /**
         * Pollinations — **free, no API key**, OpenAI-compatible. Third-party public service;
         * underlying model is not disclosed; availability/rate limits apply; not an official
         * Claude/ChatGPT/DeepSeek API. Verified live here with no key.
         */
        fun pollinations(
            model: String = "openai",
            baseUrl: String = "https://text.pollinations.ai",
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(
            modelId = model,
            baseUrl = baseUrl,
            apiKeyEnv = "",
            providerLabel = "pollinations",
            requireKey = false,
            chatPath = "/openai",
            transport = transport,
        )

        /**
         * DeepSeek V3. Official OpenAI-compatible API (key env `DEEPSEEK_API_KEY`; model `deepseek-chat`
         * maps to DeepSeek-V3 per upstream) OR self-hosted open-weight `deepseek-ai/DeepSeek-V3`
         * (MIT code + Model License; OpenAI-compatible via vLLM/SGLang/...; NOT runnable on CPU here).
         * See https://github.com/deepseek-ai/DeepSeek-V3 and OpenModels.DEEPSEEK_V3_*.
         */
        fun deepSeekV3(
            model: String = "deepseek-chat",
            apiKeyEnv: String = "DEEPSEEK_API_KEY",
            baseUrl: String = "https://api.deepseek.com/v1",
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(model, baseUrl, apiKeyEnv, providerLabel = "deepseek-v3", transport = transport)

        /**
         * Qwen (Apache-2.0 open-weight + Alibaba Cloud Model Studio / DashScope OpenAI-compatible API).
         * `model` e.g. `qwen3-8b`, `qwen2.5-7b-instruct`, `qwen-max`, ... (must match provider).
         * Official cloud needs `DASHSCOPE_API_KEY`. For local no-key, use [localOllama] with `qwen3:8b`
         * / `qwen2.5` / `qwen3-vl`, or self-hosted vLLM/SGLang. See https://github.com/QwenLM/Qwen3
         * and OpenModels.QWEN_*.
         */
        fun qwen(
            model: String,
            apiKeyEnv: String = "DASHSCOPE_API_KEY",
            baseUrl: String = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(model, baseUrl, apiKeyEnv, providerLabel = "qwen", transport = transport)

        /** Local self-hosted open-weight OpenAI-compatible server (vLLM/SGLang/llama.cpp/Ollama). No key. */
        fun localOpenWeight(
            model: String,
            baseUrl: String,
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(model, baseUrl, apiKeyEnv = "", providerLabel = "local-open-weight", requireKey = false, transport = transport)

        /** Local OpenAI-compatible server (e.g. Ollama at /v1). No key required. */
        fun localOllama(
            model: String,
            baseUrl: String = "http://localhost:11434/v1",
            transport: HttpTransport = JvmHttpTransport(),
        ) = RemoteLlmEngine(model, baseUrl, apiKeyEnv = "", providerLabel = "local", requireKey = false, transport = transport)
    }
}

class RemoteLlmException(
    message: String,
    val httpStatus: Int?,
    cause: Throwable?,
) : RuntimeException(message, cause)
