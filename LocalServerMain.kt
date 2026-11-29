package org.example.anubad

import org.example.ai.LocalLlmServer
import org.example.ai.OwnAiEngine
import org.example.ai.SafetyFilteredEngine
import java.io.File

// Original sample corpus (written for this project; used if no CORPUS/CORPUS_FILE provided).
private val SAMPLE_CORPUS = listOf(
    "The dwarf smith hammers steel while the rain falls on the forge roof.",
    "A quiet stranger sits at the inn and speaks in riddles about roads and memory.",
    "Steel sings under the hammer. Fire turns stone to blade. The smith does not rush.",
    "Fantasy roleplay begins with a character, a scenario, and a first message.",
    "The traveler asks for directions. The smith answers gruffly and points north.",
)

/**
 * Serve OUR OWN AI on the internet for free, no provider key.
 *
 * Binds [HOST] (default `0.0.0.0` for public hosting) + [PORT]. Wraps [OwnAiEngine] in
 * [SafetyFilteredEngine] and serves via [LocalLlmServer] (OpenAI-compatible `/v1/chat/completions`).
 *
 * SECURITY: [LocalLlmServer] has NO AUTH. Fine on localhost; on PUBLIC free hosting you MUST add
 * auth + rate-limit + safety + moderation in front (reverse proxy / your own token), NOT no-key.
 * No secrets are read/printed. Training corpus comes from env/file (no network fetch).
 */
fun main() {
    val host = System.getenv("HOST")?.takeIf { it.isNotBlank() } ?: "0.0.0.0"
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val order = System.getenv("ORDER")?.toIntOrNull() ?: 5

    val corpus = loadCorpus()
    val engine = OwnAiEngine(order = order).train(corpus)
    val safe = SafetyFilteredEngine(engine)

    val authToken = System.getenv("ANUBAD_SERVER_TOKEN")?.takeIf { it.isNotBlank() }
    val server = LocalLlmServer(engine = safe, host = host, port = port, authToken = authToken).start()
    println("Anubad_AI LocalLlmServer listening on ${server.baseUrlV1}  (model=${engine.modelId}, +safe)")
    println(if (authToken != null) "POST /v1/chat/completions ; GET /v1/models ; AUTH=Bearer token (set; not printed)." else "POST /v1/chat/completions ; GET /v1/models ; NO AUTH -> set ANUBAD_SERVER_TOKEN + rate-limit/safety before PUBLIC hosting.")

    Runtime.getRuntime().addShutdownHook(Thread { server.stop() })
    // block forever
    Thread.currentThread().join()
}

private fun loadCorpus(): List<String> {
    val fromEnv = System.getenv("CORPUS")?.takeIf { it.isNotBlank() }
    if (fromEnv != null) return fromEnv.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

    val filePath = System.getenv("CORPUS_FILE")?.takeIf { it.isNotBlank() }
    if (filePath != null) {
        val f = File(filePath)
        if (f.isFile) return f.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { SAMPLE_CORPUS }
    }
    return SAMPLE_CORPUS
}
