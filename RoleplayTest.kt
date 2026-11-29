package org.example.roleplay

import org.example.ai.AiEngine
import org.example.ai.AiRequest
import org.example.ai.AiResponse
import org.example.ai.FinishReason
import org.example.ai.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoleplayTest {

    private class StubEngine(override val modelId: String = "stub", val reply: String = "...") : AiEngine {
        var lastRequest: AiRequest? = null
        override fun generate(request: AiRequest): AiResponse {
            lastRequest = request
            return AiResponse(text = reply, modelId = modelId, finishReason = FinishReason.STOP)
        }
    }

    private val dwarf = Character(
        id = "d",
        name = "Brynna",
        description = "grumpy dwarven smith",
        persona = "gruff, kind",
        backstory = "lost her brother",
        scenario = "rainy forge at dusk",
        firstMessage = "What do you need?",
        tags = listOf("Fantasy", "Drama"),
        role = "Mentor",
    )

    @Test
    fun `character requires id and name`() {
        assertFailsWith<IllegalArgumentException> { Character(id = "", name = "x") }
        assertFailsWith<IllegalArgumentException> { Character(id = "x", name = " ") }
    }

    @Test
    fun `system prompt contains character fields and stays in character`() {
        val sp = RoleplayEngine.buildSystemPrompt(dwarf, userName = "Traveler")
        assertTrue(sp.contains("Brynna"))
        assertTrue(sp.contains("grumpy dwarven smith"))
        assertTrue(sp.contains("gruff, kind"))
        assertTrue(sp.contains("lost her brother"))
        assertTrue(sp.contains("rainy forge at dusk"))
        assertTrue(sp.contains("Fantasy"))
        assertTrue(sp.contains("Mentor"))
        assertTrue(sp.contains("Traveler"))
        assertTrue(sp.lowercase().contains("stay fully in character"))
        assertTrue(sp.lowercase().contains("safety"), "safety boundary present in system prompt")
    }

    @Test
    fun `start returns first message and records it`() {
        val engine = StubEngine()
        val rp = RoleplayEngine(engine, dwarf)
        assertEquals("What do you need?", rp.start())
        assertEquals(1, rp.history.size)
        assertEquals(Role.ASSISTANT, rp.history[0].role)
    }

    @Test
    fun `send builds system + history and records turns`() {
        val engine = StubEngine(reply = "*nods* North.")
        val rp = RoleplayEngine(engine, dwarf, userName = "Traveler")
        rp.start()
        val resp = rp.send("Which way is the road?", seed = 1)
        assertEquals("*nods* North.", resp.text)

        // engine received system prompt first, then assistant opening, then user
        val req = engine.lastRequest!!
        assertEquals(Role.SYSTEM, req.messages.first().role)
        assertTrue(req.messages.any { it.role == Role.USER && it.content.contains("Which way is the road?") })
        assertTrue(req.messages.any { it.role == Role.ASSISTANT && it.content == "What do you need?" })

        // history grew: opening + user + assistant
        assertEquals(3, rp.history.size)
        assertEquals(Role.USER, rp.history[1].role)
        assertEquals(Role.ASSISTANT, rp.history[2].role)
    }

    @Test
    fun `reset clears history but keeps character`() {
        val rp = RoleplayEngine(StubEngine(), dwarf)
        rp.start(); rp.send("hi")
        assertTrue(rp.history.isNotEmpty())
        rp.reset()
        assertTrue(rp.history.isEmpty())
        assertEquals("Brynna", rp.character.name)
    }

    // ---- CharacterRepository ----

    @Test
    fun `repository add get remove and selection`() {
        val repo = CharacterRepository(listOf(dwarf))
        assertEquals(1, repo.size)
        assertNotNull(repo.get("d"))
        assertNull(repo.select("nope"))
        assertEquals(dwarf, repo.select("d"))
        assertEquals("d", repo.selectedId)
        assertEquals(dwarf, repo.selected())
        assertTrue(repo.remove("d"))
        assertNull(repo.selected()) // removing clears effective selection
        assertEquals(0, repo.size)
    }

    @Test
    fun `search and filter by tag`() {
        val repo = CharacterRepository(SampleCharacters.list)
        assertTrue(repo.search("dwarf").isNotEmpty())
        assertTrue(repo.search("").size == repo.size)
        assertTrue(repo.filterByTag("fantasy").isNotEmpty())
        assertTrue(repo.filterByTag("nope").isEmpty())
    }

    @Test
    fun `sample characters are selectable`() {
        val repo = SampleCharacters.repository()
        assertTrue(repo.size >= 3)
        val chosen = repo.select("mysterious-stranger")
        assertNotNull(chosen)
        assertEquals("Kael", chosen.name)
    }
}
