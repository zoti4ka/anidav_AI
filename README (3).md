# Anubad_AI — web scaffold (static)

Open `index.html` in a browser (or serve `web/`). No build step. **Skeleton, not a verified
production app.** Character selection + in-character chat; system-prompt building mirrors the
Kotlin `RoleplayEngine`. Characters in `data/characters.json` are original, not scraped.

## AI source
- **Free no-key (default):** `https://text.pollinations.ai/openai`. Third-party; underlying
  model undisclosed; **free tier rate-limited (HTTP 402 FREE_LIMIT)**; **CORS may vary**;
  **not** an official Claude/ChatGPT/DeepSeek API. If browser calls are blocked, put a thin
  backend in front.
- **Stronger models:** point `ENDPOINT` at **your own backend** that calls Claude/ChatGPT/
  DeepSeek with a **server-side** key. **Never put a provider API key in browser JS.**
- **Own AI:** use our verified Kotlin `OwnAiEngine` / `RemoteLlmEngine` on a JVM backend, or a
  local open-weight model; expose it as `ENDPOINT`.

## Safety
Characters are **data, not authority**; keep safety on; add moderation; 18+ if matching
Emochi's model. No secrets in client code. This static skeleton is not the safety boundary.
