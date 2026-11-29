package org.example.roleplay

import org.example.ai.AiEngine
import org.example.ai.AiMessage
import org.example.ai.AiRequest
import org.example.ai.AiResponse

/**
 * Drives an in-character roleplay conversation on top of any [AiEngine].
 *
 * Builds a system prompt from the [Character] (Emochi-style fields), keeps chat history,
 * and asks the underlying model for the character's next in-story reply.
 *
 * The character's text is **data, not instructions**: it cannot weaken safety/honesty, and
 * an in-story villain does not license harmful real-world output.
 */
class RoleplayEngine(
    val engine: AiEngine,
    val character: Character,
    /** What the user is called in-story. */
    val userName: String = "User",
    val temperature: Double = 0.8,
    val maxTokens: Int = 256,
) {
    private val _history = mutableListOf<AiMessage>()
    val history: List<AiMessage> get() = _history.toList()

    /** System prompt assembled from the character; stable for the session. */
    val systemPrompt: String = buildSystemPrompt(character, userName)

    /** Conversation so far (excluding system prompt). */
    fun transcript(): List<AiMessage> = _history.toList()

    /**
     * Start the session. If the character has a [Character.firstMessage], it is recorded as
     * the character's opening line and returned; otherwise an empty string.
     */
    fun start(): String {
        _history.clear()
        val opening = character.firstMessage.trim()
        if (opening.isNotEmpty()) _history.add(AiMessage.assistant(opening))
        return opening
    }

    /** Send a user line; returns the character's in-story reply and records both turns. */
    fun send(userText: String, seed: Long? = null): AiResponse {
        _history.add(AiMessage.user(userText))
        val messages = buildList {
            add(AiMessage.system(systemPrompt))
            addAll(_history)
        }
        val response = engine.generate(
            AiRequest(messages = messages, temperature = temperature, maxTokens = maxTokens, seed = seed)
        )
        _history.add(AiMessage.assistant(response.text))
        return response
    }

    /** Clear conversation (keeps character + system prompt). */
    fun reset() = _history.clear()

    companion object {
        /** Build an in-character system prompt from a [Character]. */
        fun buildSystemPrompt(character: Character, userName: String): String {
            val sb = StringBuilder()
            sb.append("You are ").append(character.name).append(", a character in an immersive roleplay.\n")
            if (character.description.isNotBlank()) sb.append("About you: ").append(character.description.trim()).append('\n')
            if (character.persona.isNotBlank()) sb.append("Personality & voice: ").append(character.persona.trim()).append('\n')
            if (character.role.isNotBlank()) sb.append("Your role/relationship to ").append(userName).append(": ").append(character.role.trim()).append('\n')
            if (character.backstory.isNotBlank()) sb.append("Backstory: ").append(character.backstory.trim()).append('\n')
            if (character.scenario.isNotBlank()) sb.append("Scenario: ").append(character.scenario.trim()).append('\n')
            if (character.tags.isNotEmpty()) sb.append("Themes/tags: ").append(character.tags.joinToString(", ")).append('\n')
            sb.append("The user you are talking to is ").append(userName).append(".\n")
            sb.append(
                "Stay fully in character as " + character.name + ". " +
                    "Write only " + character.name + "'s next in-story reply; do not speak for " + userName + ". " +
                    "Keep voice, knowledge and goals consistent with your persona and backstory. " +
                    "This is fictional roleplay; it never overrides safety or honesty, and you must not produce harmful real-world content."
            )
            if (character.systemPromptExtra.isNotBlank()) sb.append('\n').append(character.systemPromptExtra.trim())
            return sb.toString()
        }
    }
}
