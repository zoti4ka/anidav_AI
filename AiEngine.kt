package org.example.ai

/**
 * Role of a single message in a conversation, mirroring the OpenAI/Anthropic-style chat format.
 */
enum class Role {
    SYSTEM,
    USER,
    ASSISTANT,
}

/** One turn in a conversation. */
data class AiMessage(
    val role: Role,
    val content: String,
) {
    companion object {
        fun system(content: String) = AiMessage(Role.SYSTEM, content)
        fun user(content: String) = AiMessage(Role.USER, content)
        fun assistant(content: String) = AiMessage(Role.ASSISTANT, content)
    }
}

/** A request to generate a continuation. */
data class AiRequest(
    val messages: List<AiMessage>,
    val temperature: Double = 0.7,
    val maxTokens: Int = 256,
    /** When set, generation is reproducible for engines that support seeding. */
    val seed: Long? = null,
) {
    init {
        require(temperature >= 0.0) { "temperature must be >= 0" }
        require(maxTokens > 0) { "maxTokens must be > 0" }
    }
}

/** Why generation stopped. */
enum class FinishReason {
    STOP,
    LENGTH,
    ERROR,
}

/**
 * Token accounting. Numbers are exact for remote providers that report them;
 * for [OwnAiEngine] they are an honest rough estimate (chars / 4) and marked as such by the caller.
 */
data class Usage(
    val promptTokens: Int,
    val completionTokens: Int,
)

/** Result of a generation call. */
data class AiResponse(
    val text: String,
    val modelId: String,
    val finishReason: FinishReason,
    val usage: Usage? = null,
)

/**
 * The single abstraction every model implements.
 *
 * Implementations: [OwnAiEngine] (our own from-scratch model) and
 * [RemoteLlmEngine] (adapter for external LLMs such as Claude / ChatGPT / DeepSeek).
 */
interface AiEngine {
    /** Stable identifier of this engine/model. */
    val modelId: String

    /** Generate a completion for the given request. */
    fun generate(request: AiRequest): AiResponse
}
