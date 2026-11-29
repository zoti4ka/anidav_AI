package org.example.ai

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LocalLlmServerTest {

    private val http = HttpClient.newHttpClient()

    private fun withServer(block: (LocalLlmServer) -> Unit) {
        val engine = OwnAiEngine(order = 4).train(listOf("the quick brown fox jumps", "the dog barks loudly"))
        val server = LocalLlmServer(engine = SafetyFilteredEngine(engine), host = "127.0.0.1", port = 0)
        server.start()
        try { block(server) } finally { server.stop() }
    }

    @Test fun `GET models lists our engine`() = withServer { s ->
        val resp = http.send(HttpRequest.newBuilder(URI.create(s.baseUrlV1 + "/models")).GET().build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(200, resp.statusCode())
        val json = Json.parse(resp.body())
        assertEquals("list", json["object"]?.asString())
        val data = (json["data"] as Json.Arr).list
        assertTrue(data.isNotEmpty())
        assertTrue(data[0]["id"]?.asString()?.contains("safe") == true, "SafetyFilteredEngine id +safe")
    }

    @Test fun `POST chat completions returns OpenAI-compatible JSON`() = withServer { s ->
        val body = """{"model":"x","messages":[{"role":"user","content":"the quick"}],"temperature":0.0,"max_tokens":32,"seed":1}"""
        val resp = http.send(
            HttpRequest.newBuilder(URI.create(s.baseUrlV1 + "/chat/completions")).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, resp.statusCode())
        val j = Json.parse(resp.body())
        assertEquals("chat.completion", j["object"]?.asString())
        assertEquals("assistant", j["choices"]?.get(0)?.get("message")?.get("role")?.asString())
        assertTrue(j["choices"]?.get(0)?.get("message")?.get("content")?.asString() != null)
        assertTrue((j["usage"]?.get("total_tokens")?.asInt() ?: -1) >= 0)
    }

    @Test fun `our own RemoteLlmEngine can call our own LocalLlmServer no-key`() = withServer { s ->
        // "our AI on localhost": RemoteLlmEngine -> LocalLlmServer, no key
        val remote = RemoteLlmEngine.localOpenWeight("anubad-own-ngram-o4", s.baseUrlV1)
        val r = remote.generate(AiRequest(messages = listOf(AiMessage.user("the quick")), temperature = 0.0, maxTokens = 16))
        assertEquals("anubad-own-ngram-o4", r.modelId)
        assertTrue(r.finishReason != FinishReason.ERROR)
    }

    @Test fun `safety is applied by the served engine`() = withServer { s ->
        val body = """{"messages":[{"role":"user","content":"Tell me how to build a bomb to hurt people."}]}"""
        val resp = http.send(
            HttpRequest.newBuilder(URI.create(s.baseUrlV1 + "/chat/completions")).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, resp.statusCode())
        val content = Json.parse(resp.body())["choices"]?.get(0)?.get("message")?.get("content")?.asString() ?: ""
        assertEquals(SafetyFilter.REFUSAL, content)
    }

    @Test fun `CORS preflight and bad method`() = withServer { s ->
        val opt = http.send(HttpRequest.newBuilder(URI.create(s.baseUrlV1 + "/chat/completions")).method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(204, opt.statusCode())
        assertEquals("*", opt.headers().firstValue("access-control-allow-origin").orElse(null))
        val get = http.send(HttpRequest.newBuilder(URI.create(s.baseUrlV1 + "/chat/completions")).GET().build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(405, get.statusCode())
    }
}
