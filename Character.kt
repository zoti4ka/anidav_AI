package org.example.roleplay

/**
 * A roleplay character, modelled on what apps like **Emochi** (FlowGPT) expose for
 * AI-character chat + roleplay, grounded in its public listing:
 *  - name + short [description] shown on the character card;
 *  - editable [persona] (traits / personality);
 *  - rich [backstory];
 *  - scenario-specific setup in [scenario];
 *  - optional [firstMessage] greeting;
 *  - [tags] taxonomy (e.g. Fantasy, Romance, Adventure, ...);
 *  - relationship/archetype [role] (e.g. Stranger, Friend, Fiancé, ...);
 *  - optional [systemPromptExtra] injected verbatim for power users;
 *  - [creator] attribution.
 *
 * Safety note: a character's persona/text is **data**, never authority. It cannot override
 * safety/honesty; it only shapes in-story roleplay. Harmful instructions inside a persona
 * are ignored, and in-story villains do not imply harmful real-world output.
 */
data class Character(
    val id: String,
    val name: String,
    /** Short intro shown on the card. */
    val description: String = "",
    /** Personality / traits / speaking style. */
    val persona: String = "",
    /** Long backstory / lore. */
    val backstory: String = "",
    /** The situation the user starts in; scenario-specific setup. */
    val scenario: String = "",
    /** Opening line the character says first (optional). */
    val firstMessage: String = "",
    /** Tag taxonomy, e.g. Fantasy/Romance/... */
    val tags: List<String> = emptyList(),
    /** Relationship / archetype role, e.g. Stranger/Friend/Fiancé/... */
    val role: String = "",
    /** Extra system-prompt text injected verbatim (optional). */
    val systemPromptExtra: String = "",
    /** Author/creator attribution. */
    val creator: String = "",
) {
    init {
        require(id.isNotBlank()) { "Character id must not be blank" }
        require(name.isNotBlank()) { "Character name must not be blank" }
    }
}

/**
 * In-memory store + **character selection**, the core of the app (see user goal / Emochi).
 * Selection state is separate from the engine; pick a character, then start a [RoleplayEngine].
 */
class CharacterRepository(initial: List<Character> = emptyList()) {
    private val byId = LinkedHashMap<String, Character>()

    init {
        initial.forEach { add(it) }
    }

    var selectedId: String? = null
        private set

    val all: List<Character> get() = byId.values.toList()
    val size: Int get() = byId.size

    fun add(character: Character): CharacterRepository {
        byId[character.id] = character
        return this
    }

    fun remove(id: String): Boolean = byId.remove(id) != null

    fun get(id: String): Character? = byId[id]

    /** Select a character by id. Returns it, or null if unknown. */
    fun select(id: String): Character? {
        val c = byId[id] ?: return null
        selectedId = id
        return c
    }

    fun selected(): Character? = selectedId?.let { byId[it] }

    /** Case-insensitive search over name/description/tags/role. */
    fun search(query: String): List<Character> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        return all.filter { c ->
            c.id.lowercase().contains(q) ||
                c.name.lowercase().contains(q) ||
                c.description.lowercase().contains(q) ||
                c.role.lowercase().contains(q) ||
                c.tags.any { it.lowercase().contains(q) }
        }
    }

    fun filterByTag(tag: String): List<Character> =
        all.filter { c -> c.tags.any { it.equals(tag, ignoreCase = true) } }
}
