package org.example.roleplay

import kotlin.test.Test
import kotlin.test.assertEquals

class CharacterJsonTest {

    private val c = Character(
        id = "d",
        name = "Brynna",
        description = "smith",
        persona = "gruff",
        backstory = "lost brother",
        scenario = "rainy forge",
        firstMessage = "What do you need?",
        tags = listOf("Fantasy", "Drama"),
        role = "Mentor",
        systemPromptExtra = "Speak shortly.",
        creator = "anubad",
    )

    @Test
    fun `round trip single character`() {
        val decoded = CharacterJson.decode(CharacterJson.encode(c))
        assertEquals(c, decoded)
    }

    @Test
    fun `round trip list`() {
        val list = listOf(c, c.copy(id = "x", name = "Kael", tags = emptyList()))
        val decoded = CharacterJson.decodeList(CharacterJson.encodeList(list))
        assertEquals(list, decoded)
    }

    @Test
    fun `missing optional fields default`() {
        val decoded = CharacterJson.decode("""{"id":"a","name":"A"}""")
        assertEquals(Character(id = "a", name = "A"), decoded)
    }

    @Test
    fun `matches web data shape`() {
        // same field names as web/data/characters.json
        val json = """
            {"id":"dwarf-blacksmith","name":"Brynna Ironhand","description":"x","persona":"y",
             "backstory":"z","scenario":"s","firstMessage":"hi","tags":["Fantasy"],"role":"Mentor","creator":"anubad"}
        """.trimIndent()
        val decoded = CharacterJson.decode(json)
        assertEquals("Brynna Ironhand", decoded.name)
        assertEquals(listOf("Fantasy"), decoded.tags)
    }
}
