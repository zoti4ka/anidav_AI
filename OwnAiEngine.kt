package org.example.ai

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.random.Random

/**
 * Our own AI, written from scratch in pure Kotlin/JVM with zero external dependencies,
 * no network, no pretrained weights and no external model.
 *
 * Model type: **character-level order-N n-gram language model** with recursive backoff
 * and additive (stupid-backoff style) smoothing.
 *
 *  - It learns statistics from a corpus you [train] it on: for every context of up to
 *    `order - 1` characters it counts which character comes next.
 *  - Probability is estimated with recursive backoff from order `order - 1` down to
 *    unigrams, with additive smoothing [smoothing]; unseen characters keep non-zero mass.
 *  - Generation samples character by character; **temperature** scales the distribution
 *    (`temperature == 0.0` -> greedy argmax), **seed** makes it reproducible.
 *  - It emits a special [END] sentinel it can learn to stop on.
 *
 * HONEST SCOPE: this is a real, working, verifiable statistical model. It is NOT a neural
 * network and NOT competitive with frontier LLMs (Claude/ChatGPT/DeepSeek). It cannot do
 * open-ended instruction following or in-character roleplay well unless trained on matching
 * data. It exists as the from-scratch "own AI" starting point behind [AiEngine]; swap in
 * [RemoteLlmEngine] for real quality. See [perplexity] for an objective check.
 *
 * `order == 1` degenerates to a unigram model; `order == 2` to a bigram model, etc.
 */
class OwnAiEngine(
    /** Maximum context length (number of conditioning characters) + 1. */
    val order: Int = DEFAULT_ORDER,
    override val modelId: String = "anubad-own-ngram-o$order",
    /** Additive smoothing strength. Larger -> smoother, closer to lower-order distribution. */
    val smoothing: Double = DEFAULT_SMOOTHING,
    /** Seed used for sampling inside [generate] when [AiRequest.seed] is null. */
    val defaultSeed: Long = DEFAULT_SEED,
) : AiEngine {

    init {
        require(order >= 1) { "order must be >= 1" }
        require(smoothing > 0.0) { "smoothing must be > 0" }
    }

    // counts[k] : context of length k-1 -> (nextChar -> count), for k in 1..order
    private val counts = Array(order + 1) { HashMap<String, HashMap<Char, Long>>() }
    private val vocabSet = sortedSetOf<Char>()
    private var segmentsTrained: Long = 0L
    private var charsTrained: Long = 0L

    /** Characters seen during training (plus [END]); never contains unknown chars. */
    val vocabulary: Set<Char> get() = vocabSet.toSet()

    /** Number of training segments ingested. */
    val trainedSegments: Long get() = segmentsTrained

    /** Total number of characters ingested (excluding appended [END] sentinels). */
    val trainedChars: Long get() = charsTrained

    // ---- training -----------------------------------------------------------

    /** Train on a single text segment. */
    fun trainOn(text: String): OwnAiEngine = train(listOf(text))

    /** Train on a vararg of segments. */
    fun trainOn(vararg segments: String): OwnAiEngine = train(segments.toList())

    /**
     * Ingest training segments. Each segment is treated independently; an [END]
     * sentinel is appended to each so the model can learn where text stops.
     */
    fun train(segments: List<String>): OwnAiEngine {
        for (raw in segments) {
            val text = raw + END
            segmentsTrained++
            charsTrained += raw.length
            for (ch in raw) vocabSet.add(ch)
            for (k in 1..order) {
                val ctxLen = k - 1
                val tables = counts[k]
                for (i in text.indices) {
                    if (i < ctxLen) continue
                    val next = text[i]
                    val ctx = text.substring(i - ctxLen, i)
                    val table = tables.getOrPut(ctx) { HashMap() }
                    table[next] = (table[next] ?: 0L) + 1L
                }
            }
        }
        vocabSet.add(END)
        return this
    }

    // ---- probability --------------------------------------------------------

    /** P(next | context): probability of [next] given the tail of [context]. */
    fun probability(context: String, next: Char): Double = prob(context, next, order - 1)

    private fun prob(context: String, next: Char, o: Int): Double {
        if (o <= 0) {
            // unigram base case
            val table = counts[1][""]
            val denom = vocabSet.size + 1
            if (table == null) return 1.0 / denom
            var total = 0L
            for (v in table.values) total += v
            if (total <= 0L) return 1.0 / denom
            val n = table[next] ?: 0L
            return (n + smoothing) / (total + smoothing * denom)
        }
        val table = counts[o + 1][context.takeLast(o)]
        val lower = prob(context, next, o - 1)
        if (table == null) return lower
        var total = 0L
        for (v in table.values) total += v
        if (total <= 0L) return lower
        val n = table[next] ?: 0L
        return (n + smoothing * lower) / (total + smoothing)
    }

    /** Full probability distribution over [vocabulary] for the given context, normalized to sum to 1. */
    fun distribution(context: String): List<Pair<Char, Double>> {
        val chars = vocabSet.toList()
        if (chars.isEmpty()) return emptyList()
        val weights = chars.map { it to probability(context, it) }
        var sum = 0.0
        for ((_, w) in weights) sum += w
        return if (sum > 0.0) weights.map { it.first to it.second / sum }
        else weights.map { it.first to 1.0 / chars.size }
    }

    /**
     * Objective quality check: **perplexity** on [text] = exp(mean negative log-likelihood
     * per character) under this model. Lower is better; a well-trained model scores much
     * lower on its own domain than on unseen/random text. Returns NaN for empty input.
     */
    fun perplexity(text: String): Double {
        if (text.isEmpty()) return Double.NaN
        var logSum = 0.0
        var n = 0
        for (i in text.indices) {
            val ctx = text.substring(0, i)
            val p = probability(ctx, text[i]).coerceAtLeast(MIN_PROB)
            logSum += ln(p)
            n++
        }
        return exp(-logSum / n)
    }

    /** Cross-entropy in nats per character on [text]. Lower is better. */
    fun crossEntropyNats(text: String): Double {
        val ppl = perplexity(text)
        return if (ppl.isNaN()) ppl else ln(ppl)
    }

    // ---- sampling -----------------------------------------------------------

    /** Sample the next character given [context]. [temperature] == 0.0 -> greedy argmax. */
    fun sampleNext(context: String, temperature: Double, random: Random): Char {
        val dist = distribution(context)
        if (dist.isEmpty()) return END
        if (temperature <= 0.0) {
            var best = dist[0]
            for (d in dist) if (d.second > best.second) best = d
            return best.first
        }
        val invT = 1.0 / temperature
        val scaled = ArrayList<Pair<Char, Double>>(dist.size)
        var sum = 0.0
        for ((ch, w) in dist) {
            val s = w.pow(invT)
            scaled.add(ch to s)
            sum += s
        }
        if (sum <= 0.0) return dist.last().first
        var r = random.nextDouble() * sum
        for ((ch, w) in scaled) {
            r -= w
            if (r <= 0.0) return ch
        }
        return scaled.last().first
    }

    /** Generate a raw continuation string (not via [AiRequest]); stops at [END] or [maxChars]. */
    fun complete(
        prompt: String,
        maxChars: Int = 256,
        temperature: Double = 0.7,
        seed: Long = defaultSeed,
    ): String {
        require(maxChars >= 0) { "maxChars must be >= 0" }
        val random = Random(seed)
        val builder = StringBuilder(prompt)
        val out = StringBuilder()
        val keep = order - 1
        while (out.length < maxChars) {
            val full = builder.toString()
            val ctx = if (keep <= 0) "" else full.takeLast(keep)
            val next = sampleNext(ctx, temperature, random)
            if (next == END) break
            out.append(next)
            builder.append(next)
        }
        return out.toString()
    }

    // ---- AiEngine -----------------------------------------------------------

    /**
     * Render a chat conversation to a plain-text prompt for this character model.
     * The format is simple and explicit; the model only does well here if trained on it.
     */
    fun renderMessages(messages: List<AiMessage>): String {
        val sb = StringBuilder()
        for (m in messages) {
            sb.append(m.role.name.lowercase()).append(": ").append(m.content).append('\n')
        }
        sb.append("assistant: ")
        return sb.toString()
    }

    override fun generate(request: AiRequest): AiResponse {
        val prompt = renderMessages(request.messages)
        val seed = request.seed ?: defaultSeed
        // maxTokens ~= output tokens; our model is char-level, so allow ~4 chars per token.
        val maxChars = request.maxTokens * CHARS_PER_TOKEN
        val text = complete(prompt, maxChars, request.temperature, seed)
        val finish = if (text.length >= maxChars) FinishReason.LENGTH else FinishReason.STOP
        val usage = Usage(
            promptTokens = estimateTokens(prompt),
            completionTokens = estimateTokens(text),
        )
        return AiResponse(text = text, modelId = modelId, finishReason = finish, usage = usage)
    }

    companion object {
        const val DEFAULT_ORDER: Int = 5
        const val DEFAULT_SMOOTHING: Double = 0.5
        const val DEFAULT_SEED: Long = 0x5EEDL
        const val CHARS_PER_TOKEN: Int = 4

        /** Special sentinel character marking end of a training segment / generated text. */
        const val END: Char = '\u0003'

        private const val MIN_PROB: Double = 1e-12

        /** Rough token estimate (chars / 4); NOT a real tokenizer. */
        fun estimateTokens(text: String): Int = (text.length + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN
    }
}
