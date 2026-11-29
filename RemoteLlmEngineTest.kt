package org.example.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteLlmEngineTest {

    private val engine = RemoteLlmEngine(
        modelId = "test-model",
        baseUrl = "http://localhost:9/v1",
        apiKeyEnv = "ANUBAD_TEST_KEY_THAT_IS_NOT_SET",
        providerLabel = "test",
    )

    @Test
    fun `buildRequestBody produces valid OpenAI-compatible JSON`() {
        val req = AiRequest(
            messages = listOf(
                AiMessage.system("you are a dwarf smith"),
                AiMessage.user("hi \"there\"\nnewline"),
                AiMessage.assistant("hello"),
            ),
            temperature = 0.5,
            maxTokens = 123,
            seed = 99,
        )
        val body = engine.buildRequestBody(req)
        val json = Json.parse(body) // must be valid JSON

        assertEquals("test-model", json["model"]?.asString())
        assertEquals(0.5, json["temperature"]?.asDouble())
        assertEquals(123, json["max_tokens"]?.asInt())
        assertEquals(99, json["seed"]?.asInt())

        val msgs = (json["messages"] as Json.Arr).list
        assertEquals(3, msgs.size)
        assertEquals("system", msgs[0]["role"]?.asString())
        assertEquals("you are a dwarf smith", msgs[0]["content"]?.asString())
        assertEquals("user", msgs[1]["role"]?.asString())
        assertEquals("hi \"there\"\nnewline", msgs[1]["content"]?.asString()) // escaping round-trips
        assertEquals("assistant", msgs[2]["role"]?.asString())
    }

    @Test
    fun `buildRequestBody omits seed when null`() {
        val req = AiRequest(messages = listOf(AiMessage.user("x")), seed = null)
        val json = Json.parse(engine.buildRequestBody(req))
        assertNull(json["seed"])
    }

    @Test
    fun `buildRequestBody contains no secrets`() {
        val req = AiRequest(messages = listOf(AiMessage.user("hello")))
        val body = engine.buildRequestBody(req)
        assertTrue(!body.contains("Authorization"))
        assertTrue(!body.contains("apiKey"))
        assertTrue(!body.contains("api_key"))
    }

    @Test
    fun `parseResponse reads choices, finish_reason and usage`() {
        val body = """
            {
              "id":"chatcmpl-1",
              "model":"test-model",
              "choices":[{"index":0,"message":{"role":"assistant","content":"hello world"},"finish_reason":"stop"}],
              "usage":{"prompt_tokens":5,"completion_tokens":2,"total_tokens":7}
            }
        """.trimIndent()
        val r = engine.parseResponse(body)
        assertEquals("hello world", r.text)
        assertEquals("test-model", r.modelId)
        assertEquals(FinishReason.STOP, r.finishReason)
        assertNotNull(r.usage)
        assertEquals(5, r.usage.promptTokens)
        assertEquals(2, r.usage.completionTokens)
    }

    @Test
    fun `parseResponse maps finish_reason length`() {
        val body = """{"choices":[{"message":{"content":"x"},"finish_reason":"length"}]}"""
        assertEquals(FinishReason.LENGTH, engine.parseResponse(body).finishReason)
    }

    @Test
    fun `parseResponse surfaces provider error node`() {
        val body = """{"error":{"message":"invalid api key","type":"auth"}}"""
        val ex = assertFailsWith<RemoteLlmException> { engine.parseResponse(body) }
        assertTrue(ex.message!!.contains("invalid api key"))
    }

    @Test
    fun `parseResponse throws when no choices`() {
        assertFailsWith<RemoteLlmException> { engine.parseResponse("""{"choices":[]}""") }
    }

    @Test
    fun `parseResponse throws on invalid JSON`() {
        assertFailsWith<RemoteLlmException> { engine.parseResponse("not json") }
    }

    @Test
    fun `generate throws clearly when required key is missing`() {
        // env var named ANUBAD_TEST_KEY_THAT_IS_NOT_SET is not set; requireKey=true
        val ex = assertFailsWith<RemoteLlmException> {
            engine.generate(AiRequest(messages = listOf(AiMessage.user("hi"))))
        }
        assertTrue(ex.message!!.contains("ANUBAD_TEST_KEY_THAT_IS_NOT_SET"))
        assertTrue(!ex.message!!.contains("Bearer"), "must not leak key material")
    }

    @Test
    fun `transport receives correct url, headers and body (no network)`() {
        var seenUrl = ""
        var seenHeaders = mapOf<String, String>()
        var seenBody = ""
        val fake = HttpTransport { url, headers, body, _ ->
            seenUrl = url; seenHeaders = headers; seenBody = body
            HttpResult(200, """{"choices":[{"message":{"content":"OK"},"finish_reason":"stop"}]}""")
        }
        val e = RemoteLlmEngine(
            modelId = "m", baseUrl = "https://example.test/v1/", apiKeyEnv = "", requireKey = false, transport = fake,
        )
        val r = e.generate(AiRequest(messages = listOf(AiMessage.user("hi")), temperature = 0.0, maxTokens = 4))
        assertEquals("OK", r.text)
        assertEquals("https://example.test/v1/chat/completions", seenUrl) // trailing slash handled
        assertTrue(seenHeaders["Content-Type"] == null, "transport adds Content-Type; engine doesn't require it here")
        // valid JSON body
        assertNotNull(Json.parse(seenBody))
    }

    @Test
    fun `custom chatPath is honored`() {
        var seenUrl = ""
        val fake = HttpTransport { url, _, _, _ -> seenUrl = url; HttpResult(200, """{"choices":[{"message":{"content":"x"}}]}""") }
        RemoteLlmEngine("m", "https://example.test", "", requireKey = false, chatPath = "/openai", transport = fake)
            .generate(AiRequest(messages = listOf(AiMessage.user("hi"))))
        assertEquals("https://example.test/openai", seenUrl)
    }

    @Test
    fun `pollinations factory is no-key, correct path, model openai`() {
        var seenUrl = ""
        var seenAuth: String? = "unset"
        val fake = HttpTransport { url, headers, _, _ -> seenUrl = url; seenAuth = headers["Authorization"]; HttpResult(200, """{"choices":[{"message":{"content":"OK"}}]}""") }
        val e = RemoteLlmEngine.pollinations(transport = fake)
        assertEquals("openai", e.modelId)
        e.generate(AiRequest(messages = listOf(AiMessage.user("hi"))))
        assertEquals("https://text.pollinations.ai/openai", seenUrl)
        assertEquals(null, seenAuth) // no key sent
    }

    @Test
    fun `http error status becomes RemoteLlmException`() {
        val fake = HttpTransport { _, _, _, _ -> HttpResult(429, "rate limited") }
        val e = RemoteLlmEngine("m", "https://example.test", "", requireKey = false, transport = fake)
        val ex = assertFailsWith<RemoteLlmException> { e.generate(AiRequest(messages = listOf(AiMessage.user("hi")))) }
        assertEquals(429, ex.httpStatus)
    }

    @Test
    fun `factories construct correctly`() {
        // DeepSeek V3 + Qwen + local open-weight
        val v3 = RemoteLlmEngine.deepSeekV3()
        assertEquals("deepseek-chat", v3.modelId)
        val qwen = RemoteLlmEngine.qwen("qwen3-8b")
        assertEquals("qwen3-8b", qwen.modelId)
        val localOW = RemoteLlmEngine.localOpenWeight("deepseek-ai/DeepSeek-V3", "http://localhost:8000/v1")
        assertEquals("deepseek-ai/DeepSeek-V3", localOW.modelId)
        val claude = RemoteLlmEngine.claude("some-claude-model")
        val gpt = RemoteLlmEngine.chatGpt("some-gpt-model")
        val ds = RemoteLlmEngine.deepSeek("some-deepseek-model")
        val local = RemoteLlmEngine.localOllama("llama3")
        assertEquals("some-claude-model", claude.modelId)
        assertEquals("some-gpt-model", gpt.modelId)
        assertEquals("some-deepseek-model", ds.modelId)
        assertEquals("llama3", local.modelId)
    }
}
