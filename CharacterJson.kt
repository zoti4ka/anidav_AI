package org.example.roleplay

import org.example.ai.Json

/**
 * Serialize/deserialize [Character]s using our dependency-free [Json]. Pure Kotlin -> works on
 * JVM, Android, and can back the web `data/characters.json`. Unknown/missing fields default.
 */
object CharacterJson {

    fun toJson(c: Character): Json = Json.obj(
        "id" to Json.str(c.id),
        "name" to Json.str(c.name),
        "description" to Json.str(c.description),
        "persona" to Json.str(c.persona),
        "backstory" to Json.str(c.backstory),
        "scenario" to Json.str(c.scenario),
        "firstMessage" to Json.str(c.firstMessage),
        "tags" to Json.arr(c.tags.map { Json.str(it) }),
        "role" to Json.str(c.role),
        "systemPromptExtra" to Json.str(c.systemPromptExtra),
        "creator" to Json.str(c.creator),
    )

    fun fromJson(j: Json): Character = Character(
        id = j["id"]?.asString()?.takeIf { it.isNotBlank() } ?: error("Character JSON missing non-blank 'id'"),
        name = j["name"]?.asString()?.takeIf { it.isNotBlank() } ?: error("Character JSON missing non-blank 'name'"),
        description = j["description"]?.asString() ?: "",
        persona = j["persona"]?.asString() ?: "",
        backstory = j["backstory"]?.asString() ?: "",
        scenario = j["scenario"]?.asString() ?: "",
        firstMessage = j["firstMessage"]?.asString() ?: "",
        tags = (j["tags"] as? Json.Arr)?.list?.mapNotNull { it.asString() } ?: emptyList(),
        role = j["role"]?.asString() ?: "",
        systemPromptExtra = j["systemPromptExtra"]?.asString() ?: "",
        creator = j["creator"]?.asString() ?: "",
    )

    fun encode(c: Character): String = toJson(c).stringify()
    fun decode(s: String): Character = fromJson(Json.parse(s))

    fun encodeList(list: List<Character>): String = Json.arr(list.map { toJson(it) }).stringify()
    fun decodeList(s: String): List<Character> =
        (Json.parse(s) as? Json.Arr)?.list?.map { fromJson(it) } ?: emptyList()
}
