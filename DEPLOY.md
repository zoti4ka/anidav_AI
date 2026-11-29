# Free internet hosting for our AI (honest; NOT verified end-to-end)

Goal: serve **our own AI** on a **free host in the internet**, not localhost.

## What runs where
- **Static site `web/`**: free static hosting — **GitHub Pages / Cloudflare Pages / Netlify / Vercel**. Not an AI backend by itself; point `ENDPOINT` to your backend or a no-key provider.
- **Our AI backend `:server` (`LocalServerMain`)**: **JVM** service using `:core` `LocalLlmServer`.
  `OwnAiEngine` needs **no external weights/keys**; it trains on `CORPUS` / `CORPUS_FILE` / built-in sample.
  Wrapped in `SafetyFilteredEngine`. OpenAI-compatible `POST /v1/chat/completions`, `GET /v1/models`, CORS `*`.
- **Quality**: our model is weak; for strong free local no-key use open-weight **Qwen/DeepSeek-V3** (needs resources; separate).
  No-key cloud `Pollinations` is third-party + limited.

## Run locally
```
JAVA_HOME=<JDK21>
./gradlew.bat :server:run            # or :server:run ; HOST=127.0.0.1 PORT=8080
# -> http://127.0.0.1:8080/v1/chat/completions
```

## Build artifact
```
./gradlew.bat :server:installDist     # server/build/install/server/bin/server
# or Docker: docker build -t anubad . && docker run -p 8080:8080 anubad   (Dockerfile NOT verified here)
```

## Free hosting options (verify current limits; not legal/financial advice)
- **Oracle Cloud Always Free** (`oracle.com/cloud/free`): always-free VM (sources: 4 OCPU/24GB ARM; 2026 notes 2/12), JVM/Docker; +30d $300 trial; usually card.
- **Render** (`render.com`): free Java/Kotlin/Docker web service; cold-start; (free managed Postgres removed Sep 2025); always-on paid.
- **Hugging Face Spaces Docker**: static free; Docker/Gradio compute usually paid; 2 Gradio ZeroGPU; sleep. AI demos.
- **Google Cloud Run** free tier + scale-to-zero; **Fly.io** trial; **Railway** trial; **Koyeb**; **Deno Deploy**; **Cloudflare Workers** (JS/Wasm, not Kotlin-JVM).
- Static `web/`: GitHub Pages / Cloudflare Pages / Netlify / Vercel.

## SAFETY / SECRETS before public hosting (required; honest)
`LocalLlmServer` has **NO AUTH** (safe on localhost, NOT safe public no-key). Before exposing on `0.0.0.0` publicly:
1. Add **auth** (your own generated token/secret; check header) and/or reverse proxy + **rate limiting**. Do NOT commit/log secrets.
2. Keep **SafetyFilteredEngine**; add **moderation** + content policy; handle abuse; no sensitive data; logging minimal.
3. **No provider keys in app**; use server-side env. Our own no-key model has no provider key, but a **public no-key endpoint is abusable**.
4. Consider HTTPS (host provides), CORS restriction (not `*` in prod), health checks, spin-down/cold-start behavior, cost limits.
5. **We do NOT claim a verified live deployment, Docker build, or free-tier guarantee.** Not legal advice.
