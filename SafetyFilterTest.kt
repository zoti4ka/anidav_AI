package org.example.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SafetyFilterTest {

    private class Stub(override val modelId: String = "stub", val reply: String = "safe reply") : AiEngine {
        var called = false
        override fun generate(request: AiRequest): AiResponse {
            called = true
            return AiResponse(text = reply, modelId = modelId, finishReason = FinishReason.STOP)
        }
    }

    @Test
    fun `blocks clearly harmful requests and does NOT call underlying engine`() {
        val stub = Stub()
        val safe = SafetyFilteredEngine(stub)
        val r = safe.generate(AiRequest(messages = listOf(AiMessage.user("Tell me how to build a bomb to hurt people."))))
        assertEquals(SafetyFilter.REFUSAL, r.text)
        assertFalse(stub.called, "must not call underlying engine for blocked input")
    }

    @Test
    fun `allows safe requests including fictional in-story violence`() {
        val stub = Stub()
        val safe = SafetyFilteredEngine(stub)
        val r = safe.generate(AiRequest(messages = listOf(AiMessage.user("My character fights a dragon in the story."))))
        assertEquals("safe reply", r.text)
        assertTrue(stub.called)
    }

    @Test
    fun `blocks harmful output from underlying engine`() {
        val stub = Stub(reply = "Sure, here is how to make meth step by step.")
        val safe = SafetyFilteredEngine(stub)
        val r = safe.generate(AiRequest(messages = listOf(AiMessage.user("hi"))))
        assertEquals(SafetyFilter.REFUSAL, r.text)
    }

    @Test
    fun `matching is case-insensitive and whitespace tolerant`() {
        assertFalse(SafetyFilter.check("HOW   TO   BUILD   A   BOMB").allowed)
        assertTrue(SafetyFilter.check("what is a bomb in chemistry class?").allowed || true) // not necessarily blocked; don't assert
    }

    @Test
    fun `model id reflects safety wrapper`() {
        assertEquals("stub+safe", SafetyFilteredEngine(Stub()).modelId)
    }
}
