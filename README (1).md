# Anubad_AI — Android module (scaffold, NOT built/tested here)

This directory is an **honest skeleton** for the Android app. It is **not wired into the root
Gradle build**, because **no Android SDK is installed in this environment** and it therefore
cannot be compiled or tested here. Do not treat it as verified working code.

## Reuses our verified core (`:core`)
The shared AI/roleplay logic lives in the **`:core`** Kotlin module (`core/src/main/kotlin/org/example/...`),
is **pure Kotlin with no external dependencies**, targets **JVM 17**, and has **58 passing tests**
(`gradlew :core:test`). On Android it can be consumed as a JVM library. Key point: `RemoteLlmEngine`
uses a **pluggable `HttpTransport`**; **Android has no `java.net.http`**, so this module provides
`AndroidHttpTransport` (`java.net.HttpURLConnection`). `OwnAiEngine`, `Json`, `ModelBenchmark`,
`AiEngine`, `SafetyFilter`, `CharacterJson`, and `roleplay` need no changes.

## To enable and build (requires Android SDK + network)
1. Install Android SDK (cmdline-tools), set `ANDROID_HOME`, accept licenses.
2. Add to root `settings.gradle`: `include ':android'` (and make root a normal multi-module build;
   keep the JVM `core` logic in a `:core` module or a published jar).
3. Add to `android/build.gradle.kts`: `com.android.application` + `org.jetbrains.kotlin.android`
   plugins, and `implementation(project(":core"))` (or a published `Anubad_AI` jar).
4. `./gradlew :android:assembleDebug` then run on emulator/device.

## AI on Android
- **Own AI (no key, offline):** `OwnAiEngine`. Train on your bundled corpus / character data.
- **Free no-key:** `RemoteLlmEngine.pollinations(transport = AndroidHttpTransport())`
  (free tier has rate limits — handle `RemoteLlmException` HTTP 402 `FREE_LIMIT`).
- **Stronger models:** `RemoteLlmEngine.claude/chatGpt/deepSeek(...)` with a key supplied by the
  user; **never embed a secret in the app**; read from secure storage / user input at runtime.

## Safety
Characters are data, not authority; keep safety on; add moderation; app is for adults if matching
Emochi's 18+ model. No secrets in source. See root README/answer.
