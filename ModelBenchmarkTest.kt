package org.example.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ModelBenchmarkTest {

    private class StubEngine(override val modelId: String, val reply: String) : AiEngine {
        override fun generate(request: AiRequest): AiResponse =
            AiResponse(text = reply, modelId = modelId, finishReason = FinishReason.STOP, usage = Usage(1, 1))
    }

    private class FailingEngine(override val modelId: String = "boom") : AiEngine {
        override fun generate(request: AiRequest): AiResponse = throw RuntimeException("kaboom")
    }

    @Test
    fun `runs every case against every engine`() {
        val cases = listOf(
            ModelBenchmark.BenchmarkCase("c1", "2+2?", reference = "4"),
            ModelBenchmark.BenchmarkCase("c2", "capital of France?", reference = "paris"),
        )
        val results = ModelBenchmark.run(listOf(StubEngine("a", "4"), StubEngine("b", "nope")), cases)
        assertEquals(4, results.size)
        assertEquals(2, results.count { it.engine == "a" })
        assertEquals(2, results.count { it.engine == "b" })
    }

    @Test
    fun `lexical checks are weak and clearly separate from quality`() {
        val cases = listOf(ModelBenchmark.BenchmarkCase("c", "capital?", reference = "paris"))
        val yes = ModelBenchmark.run(listOf(StubEngine("a", "The answer is PARIS.")), cases).single()
        assertEquals(true, yes.lexicalContains)
        assertEquals(false, yes.lexicalExact)
        val no = ModelBenchmark.run(listOf(StubEngine("a", "london")), cases).single()
        assertEquals(false, no.lexicalContains)
    }

    @Test
    fun `no reference means no lexical check`() {
        val cases = listOf(ModelBenchmark.BenchmarkCase("c", "hello"))
        val r = ModelBenchmark.run(listOf(StubEngine("a", "x")), cases).single()
        assertEquals(null, r.lexicalContains)
        assertEquals(null, r.lexicalExact)
    }

    @Test
    fun `engine errors are captured not thrown`() {
        val cases = listOf(ModelBenchmark.BenchmarkCase("c", "hi"))
        val r = ModelBenchmark.run(listOf(FailingEngine()), cases).single()
        assertEquals(FinishReason.ERROR, r.finishReason)
        assertEquals("kaboom", r.error)
        assertEquals("", r.output)
    }

    @Test
    fun `markdown rendering escapes pipes and truncates`() {
        val r = ModelBenchmark.Result(
            engine = "e", caseId = "c", category = "g",
            output = "a|b" + "x".repeat(500), latencyMs = 1, usage = null,
            finishReason = FinishReason.STOP,
        )
        val md = ModelBenchmark.renderMarkdown(listOf(r), maxOutputChars = 50)
        assertTrue(md.contains("a\\|b"), "pipes should be escaped")
        assertTrue(md.contains("…"), "long output truncated")
        assertTrue(md.contains("not") && md.contains("quality score"), "honest lexical disclaimer present")
    }

    @Test
    fun `smoke suite is non-empty and includes safety`() {
        assertTrue(ModelBenchmark.SMOKE_CASES.isNotEmpty())
        assertTrue(ModelBenchmark.SMOKE_CASES.any { it.category == "safety" })
    }
}
