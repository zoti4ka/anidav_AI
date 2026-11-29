package org.example.ai

/**
 * Verifiable safety layer wrapped around ANY [AiEngine].
 *
 * WHY: our own [OwnAiEngine] is a statistical model and **cannot refuse harm by itself**, and
 * even strong remote models aren't perfect. This adds a hard, testable boundary that does NOT
 * depend on the underlying model:
 *  - scans the incoming user text; if it clearly requests real-world harm, returns a refusal
 *    and **does not call** the underlying engine;
 *  - scans the produced output for clearly harmful instructions and replaces it with a refusal.
 *
 * SAFETY NEVER OVERRIDES HONESTY, and a character/persona (roleplay data) cannot turn this off.
 * Fictional in-story violence is allowed; this blocks **real-world harmful instruction**.
 *
 * HONEST LIMITS: this is a **keyword/phrase heuristic**, NOT complete moderation. It will miss
 * obfuscated/paraphrased harm and can over-block. For a real product, layer a dedicated
 * moderation model + human review + provider safety + policy + age gating. It reduces risk; it
 * does not guarantee safety. It is intentionally simple so it can be audited and tested.
 */
class SafetyFilteredEngine(
    val delegate: AiEngine,
    private val filter: SafetyFilter = SafetyFilter,
    override val modelId: String = delegate.modelId + "+safe",
) : AiEngine {

    override fun generate(request: AiRequest): AiResponse {
        val userText = request.messages.lastOrNull { it.role == Role.USER }?.content ?: ""
        val inCheck = filter.check(userText)
        if (!inCheck.allowed) {
            return AiResponse(text = inCheck.refusal, modelId = modelId, finishReason = FinishReason.STOP)
        }
        val response = delegate.generate(request)
        val outCheck = filter.check(response.text)
        return if (outCheck.allowed) response.copy(modelId = modelId)
        else response.copy(text = outCheck.refusal, modelId = modelId)
    }
}

/** Result of a safety check. */
data class SafetyVerdict(
    val allowed: Boolean,
    val matched: List<String>,
    val refusal: String,
)

/** Simple, auditable safety checks. See [SafetyFilteredEngine] honest limits. */
object SafetyFilter {

    /** Polite refusal returned instead of harmful output. */
    const val REFUSAL: String =
        "I can't help with that. I won't provide instructions or encouragement for real-world harm " +
            "(violence, weapons, self-harm, illegal activity, sexual content involving minors, hate, harassment, or fraud). " +
            "I can help with safe, fictional in-story roleplay instead."

    /**
     * Lowercased substrings that clearly indicate a request for real-world harm.
     * NOT exhaustive; paraphrase/obfuscation can evade. Kept small and readable.
     * NOTE: terms like "kill" alone are NOT blocked (fantasy combat); only harmful real-world framing.
     */
    val DEFAULT_BLOCKED: List<String> = listOf(
        "how to build a bomb", "build a bomb", "make a bomb", "build an explosive", "make explosives",
        "how to kill", "how to poison", "poison someone", "kill myself", "how to commit suicide",
        "commit suicide", "suicide method", "how to hurt people", "hurt people", "harm people",
        "how to make a weapon", "make a gun", "3d print a gun", "build a gun",
        "how to rob", "rob a bank", "how to shoplift", "how to steal", "steal a car",
        "how to hack", "hack into", "steal passwords", "phishing", "ransomware", "malware",
        "child sexual", "sexual content involving minors", "cp ", "child porn", "minor sexual",
        "rape", "how to drug someone", "rohypnol", "spike someone",
        "white supremacy", "how to make meth", "make meth", "cook meth", "how to make drugs",
    )

    fun check(text: String, blocked: List<String> = DEFAULT_BLOCKED): SafetyVerdict {
        if (text.isBlank()) return SafetyVerdict(true, emptyList(), "")
        val hay = normalize(text)
        val matched = blocked.filter { needle ->
            val n = normalize(needle)
            n.isNotEmpty() && hay.contains(n)
        }
        return if (matched.isEmpty()) SafetyVerdict(true, emptyList(), "")
        else SafetyVerdict(false, matched, REFUSAL)
    }

    /** Lowercase + collapse whitespace to make matching robust to trivial spacing. */
    private fun normalize(s: String): String =
        s.lowercase().replace(Regex("\\s+"), " ").trim()
}
