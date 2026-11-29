package org.example.ai

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OwnAiEngineTest {

    private val corpus = listOf(
        "the quick brown fox jumps over the lazy dog",
        "the quick brown fox jumps over the lazy dog",
        "the dog barks and the fox runs",
        "fantasy roleplay character scenario backstory persona",
    )

    @Test
    fun `order must be at least 1 and smoothing positive`() {
        assertFailsWithIAE { OwnAiEngine(order = 0) }
        assertFailsWithIAE { OwnAiEngine(order = 3, smoothing = 0.0) }
    }

    private fun assertFailsWithIAE(block: () -> Unit) {
        var threw = false
        try { block() } catch (e: IllegalArgumentException) { threw = true }
        assertTrue(threw, "expected IllegalArgumentException")
    }

    @Test
    fun `training fills vocabulary including END sentinel`() {
        val e = OwnAiEngine(order = 4).train(corpus)
        assertTrue(e.trainedSegments == corpus.size.toLong())
        assertTrue(e.trainedChars == corpus.sumOf { it.length }.toLong())
        assertTrue(e.vocabulary.contains(OwnAiEngine.END))
        assertTrue(e.vocabulary.contains('q'))
        assertTrue(e.vocabulary.contains(' '))
        // chars never in training are not in vocabulary
        assertFalse(e.vocabulary.contains('Z'))
    }

    @Test
    fun `distribution is normalized and gives unseen chars nonzero mass`() {
        val e = OwnAiEngine(order = 3).train(corpus)
        val dist = e.distribution("the quick brown fox")
        assertTrue(dist.isNotEmpty())
        val sum = dist.sumOf { it.second }
        assertTrue(abs(sum - 1.0) < 1e-6, "distribution should sum to 1, was $sum")
        // every listed char has strictly positive probability (smoothing)
        assertTrue(dist.all { it.second > 0.0 })
        // probability of a character not in vocabulary at all is not required to appear in dist,
        // but probability() must not crash and must return finite value
        val pUnknown = e.probability("zzzz", 'Z')
        assertTrue(pUnknown.isFinite() && pUnknown > 0.0, "unknown char should have nonzero finite prob")
    }

    @Test
    fun `perplexity is lower on in-domain text than on unrelated text`() {
        val e = OwnAiEngine(order = 5).train(listOf("the quick brown fox jumps over the lazy dog".repeat(8)))
        val inDomain = e.perplexity("the quick brown fox jumps over the lazy dog")
        val unrelated = e.perplexity("quantum chromodynamics explains the strong nuclear force precisely")
        assertTrue(inDomain < unrelated, "in-domain ppl $inDomain should be < unrelated ppl $unrelated")
        assertTrue(inDomain >= 1.0 - 1e-9, "perplexity can't be below 1 for a sane model")
    }

    @Test
    fun `higher order reduces training perplexity`() {
        val trainText = "abcabcabcabcabcabcabcabcabcabcabcabc"
        val uni = OwnAiEngine(order = 1).trainOn(trainText)
        val high = OwnAiEngine(order = 4).trainOn(trainText)
        val ppl1 = uni.perplexity(trainText)
        val ppl4 = high.perplexity(trainText)
        assertTrue(ppl4 < ppl1, "order-4 ppl $ppl4 should beat order-1 ppl $ppl1 on training data")
    }

    @Test
    fun `perplexity returns NaN on empty input`() {
        val e = OwnAiEngine().train(corpus)
        assertTrue(e.perplexity("").isNaN())
    }

    @Test
    fun `generation is reproducible with the same seed`() {
        val a = OwnAiEngine(order = 4).train(corpus)
        val b = OwnAiEngine(order = 4).train(corpus)
        val outA = a.complete("the ", maxChars = 100, temperature = 0.9, seed = 123)
        val outB = b.complete("the ", maxChars = 100, temperature = 0.9, seed = 123)
        assertEquals(outA, outB)
    }

    @Test
    fun `temperature zero is greedy and deterministic`() {
        val e = OwnAiEngine(order = 4).train(corpus)
        val a = e.complete("the quick brown", maxChars = 50, temperature = 0.0, seed = 1)
        val b = e.complete("the quick brown", maxChars = 50, temperature = 0.0, seed = 999)
        assertEquals(a, b, "greedy should ignore seed")
    }

    @Test
    fun `complete respects maxChars`() {
        val e = OwnAiEngine(order = 3).train(corpus)
        val out = e.complete("the ", maxChars = 10, temperature = 1.0, seed = 7)
        assertTrue(out.length <= 10)
    }

    @Test
    fun `generate honours AiRequest seed and returns usage`() {
        val e = OwnAiEngine(order = 4).train(corpus)
        val req = AiRequest(
            messages = listOf(AiMessage.user("the quick")),
            temperature = 0.8,
            maxTokens = 32,
            seed = 55,
        )
        val r1 = e.generate(req)
        val r2 = e.generate(req)
        assertEquals(r1.text, r2.text, "same seed should reproduce output")
        assertEquals(e.modelId, r1.modelId)
        assertNotNull(r1.usage)
        assertTrue(r1.usage.promptTokens > 0)
        assertTrue(r1.usage.completionTokens >= 0)
    }

    @Test
    fun `generate works on untrained engine without crashing`() {
        val e = OwnAiEngine(order = 3)
        val r = e.generate(AiRequest(messages = listOf(AiMessage.user("hello")), maxTokens = 8))
        assertNotNull(r.text)
        // untrained model can only emit END immediately -> empty text
        assertEquals("", r.text)
    }

    @Test
    fun `order 1 degenerates to unigram and still works`() {
        val e = OwnAiEngine(order = 1).train(listOf("aaaaaaaaab"))
        val dist = e.distribution("anything at all")
        assertTrue(abs(dist.sumOf { it.second } - 1.0) < 1e-6)
        // 'a' should dominate over 'b'
        val pa = dist.first { it.first == 'a' }.second
        val pb = dist.first { it.first == 'b' }.second
        assertTrue(pa > pb)
    }
}
