package org.example.ai

/**
 * Pointers to **open-weight** models found on GitHub / Hugging Face / ModelScope / Ollama.
 *
 * HONESTY: names/repos/licenses are researched from public sources; **not downloaded or run here**;
 * verify exact current ids, licenses, sizes, and hardware requirements yourself. Large models
 * (DeepSeek-V3 671B; Qwen 235B) need serious GPUs; small Qwen (4B/8B) can run locally CPU/GPU via
 * Ollama/llama.cpp. We do NOT bundle weights; no secrets. Feed a served OpenAI-compatible endpoint
 * into [RemoteLlmEngine] (`localOllama`, `localOpenWeight`, `qwen`, `deepSeekV3`, ...).
 */
object OpenModels {

    // ---- DeepSeek V3 ----
    const val DEEPSEEK_V3_GITHUB: String = "https://github.com/deepseek-ai/DeepSeek-V3"
    const val DEEPSEEK_V3_HF: String = "deepseek-ai/DeepSeek-V3"
    const val DEEPSEEK_V3_BASE_HF: String = "deepseek-ai/DeepSeek-V3-Base"
    /** DeepSeek official OpenAI-compatible API base; key env `DEEPSEEK_API_KEY`. */
    const val DEEPSEEK_API_BASE: String = "https://api.deepseek.com/v1"
    /** DeepSeek API chat model id (maps to DeepSeek-V3 per upstream); verify current id. */
    const val DEEPSEEK_V3_API_MODEL: String = "deepseek-chat"
    const val DEEPSEEK_REASONER_API_MODEL: String = "deepseek-reasoner"
    /** Open-weight model id for self-hosting; ~671B MoE (37B active), 128K ctx, FP8; needs serious GPUs. */
    const val DEEPSEEK_V3_WEIGHTS_MODEL: String = "deepseek-ai/DeepSeek-V3"
    const val DEEPSEEK_V3_TOTAL_PARAMS: String = "671B"
    const val DEEPSEEK_V3_ACTIVATED_PARAMS: String = "37B"

    // ---- Qwen ----
    const val QWEN_GITHUB: String = "https://github.com/QwenLM/Qwen"
    const val QWEN3_GITHUB: String = "https://github.com/QwenLM/Qwen3"
    const val QWEN_HF_ORG: String = "Qwen"
    const val QWEN_MODELSCOPE_ORG: String = "qwen"
    /** Qwen cloud OpenAI-compatible API (Alibaba Cloud Model Studio / DashScope); key env `DASHSCOPE_API_KEY`. */
    const val QWEN_DASHSCOPE_BASE: String = "https://dashscope.aliyuncs.com/compatible-mode/v1"

    /** Ollama local OpenAI-compatible base (`ollama serve`; pull first). No key. */
    const val OLLAMA_BASE: String = "http://localhost:11434/v1"

    // Common Ollama model tags for Qwen (verify https://ollama.com/library/qwen3/tags; naming may vary).
    const val QWEN3_4B_OLLAMA: String = "qwen3:4b"
    const val QWEN3_8B_OLLAMA: String = "qwen3:8b"
    const val QWEN3_14B_OLLAMA: String = "qwen3:14b"
    const val QWEN3_30B_A3B_OLLAMA: String = "qwen3:30b-a3b"
    const val QWEN3_32B_OLLAMA: String = "qwen3:32b"
    const val QWEN25_OLLAMA: String = "qwen2.5"
    const val QWEN25_7B_OLLAMA: String = "qwen2.5:7b"
    const val QWEN25_72B_OLLAMA: String = "qwen2.5:72b"
    const val QWEN3_VL_OLLAMA: String = "qwen3-vl"

    // HF ids (self-host vLLM/SGLang/llama.cpp GGUF/etc.).
    const val QWEN3_4B_HF: String = "Qwen/Qwen3-4B-Instruct-2507"
    const val QWEN3_8B_HF: String = "Qwen/Qwen3-8B"
    const val QWEN3_14B_HF: String = "Qwen/Qwen3-14B"
    const val QWEN3_30B_A3B_HF: String = "Qwen/Qwen3-30B-A3B"
    const val QWEN3_32B_HF: String = "Qwen/Qwen3-32B"
    const val QWEN3_235B_A22B_HF: String = "Qwen/Qwen3-235B-A22B"
    const val QWEN25_7B_HF: String = "Qwen/Qwen2.5-7B-Instruct"
    const val QWEN25_72B_HF: String = "Qwen/Qwen2.5-72B-Instruct"
    const val QWEN3_8B_GGUF_HF: String = "Qwen/Qwen3-8B-GGUF"

    // Licensing notes (verify; not legal advice).
    const val DEEPSEEK_V3_LICENSE_NOTE: String = "Code MIT (LICENSE-CODE); model DeepSeek Model License (LICENSE-MODEL); commercial use per upstream; verify."
    const val QWEN_LICENSE_NOTE: String = "Open-weight models Apache-2.0 per upstream; verify per model."

    /** Android/mobile note from Qwen docs: Qwen3 via MNN / ExecuTorch on Android; not integrated here. */
    const val QWEN_ANDROID_NOTE: String = "Qwen3 on Android via alibaba/MNN or ExecuTorch; not verified in this project."
}
