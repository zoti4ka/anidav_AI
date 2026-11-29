# Anubad_AI

**Не просто ИИ, а приложение с выбором персонажей для ролевой игры** (эталон: **Emochi**, FlowGPT).
Целевые платформы: **Android + сайт**. Ядро — **чистый Kotlin, без внешних зависимостей, без секретов**.

> Честность прежде всего. Ниже отделяем **проверенное здесь** от **непроверенного**. Никаких
> выдуманных результатов. Свой ИИ — реальный, но **не** frontier-модель.

---

## Структура (мульти-модуль Gradle)

```
Anubad_AI/
├── settings.gradle                 # pluginManagement + dependencyResolutionManagement + include ':core'
├── build.gradle                    # root app: kotlin-jvm + application + runCompare; зависит от :core
├── gradle/libs.versions.toml       # Gradle Version Catalog (версии в одном месте)
├── gradlew.bat / gradlew           # Gradle Wrapper 9.8.0
├── gradle.properties               # kotlin.code.style=official, android.overridePathCheck=true
├── src/main/kotlin/Main.kt         # org.example.MainKt — демо-приложение
├── src/main/kotlin/org/example/Compare.kt  # org.example.CompareKt — бенчмарк own vs no-key
├── core/                           # :core — ПРОВЕРЕННОЕ ядро (JVM 17, kotlin-test, 58 тестов)
│   ├── build.gradle
│   └── src/main/kotlin/org/example/
│       ├── ai/        AiEngine, OwnAiEngine, RemoteLlmEngine(+HttpTransport/JvmHttpTransport),
│       │              Json, ModelBenchmark, SafetyFilter(SafetyFilteredEngine)
│       └── roleplay/  Character, CharacterRepository, RoleplayEngine, SampleCharacters, CharacterJson
│   (тесты: core/src/test/...)
├── android/                        # Android-скелет (НЕ активирован, НЕ собран здесь; см. android/README.md)
├── web/                            # статический сайт-скелет (web/index.html + app.js + data/characters.json)
└── local.properties.example        # sdk.dir для Android (реальный local.properties НЕ коммитить)
```

---

## Требования

- **JDK 21** (или 17) для Gradle. Проект использует toolchain; у нас **Corretto 21**
  `C:\Users\Кожаная пуля\.jdks\corretto-21.0.13`. Задай `JAVA_HOME`.
- **Gradle Wrapper** уже в репозитории; отдельная установка Gradle не нужна.
- **Windows PowerShell:** аргументы в кавычки; `;`→`/` для пакетов sdkmanager; `gradlew`-флаги
  (`-P...`, `mainClass=...`) в кавычки.
- **Android** дополнительно: Android SDK (см. ниже), `ANDROID_HOME`, `minSdk/compileSdk`, эмулятор/устройство.

```powershell
$env:JAVA_HOME = 'C:\Users\Кожаная пуля\.jdks\corretto-21.0.13'
```

---

## Запуск (проверено)

```powershell
./gradlew.bat :core:test        # проверенное ядро: BUILD SUCCESSFUL, 58/58
./gradlew.bat test              # root + :core
./gradlew.bat run               # демо своего ИИ + выбор персонажа + бенчмарк (EXIT=0)
./gradlew.bat runCompare        # честный бенчмарк: свой ИИ vs no-key Pollinations
./gradlew.bat build
```

Своей командой: `./gradlew.bat run '-PmainClass=org.example.CompareKt'` (равносильно `runCompare`).

---

## Свой ИИ (отсюда начинаем) — `:core`, проверено

**`org.example.ai.OwnAiEngine`** — **символьная n-грамм-модель order-N, написанная с нуля на чистом
Kotlin, без внешних зависимостей/сети/готовых весов.**

- **Обучение** на твоём корпусе (`train`), символ `END`, рекурсивный **backoff** + **сглаживание**;
  невиданные символы — ненулевая вероятность.
- **Генерация** с **temperature** (`0`=greedy) + **seed** (детерминизм); `maxTokens`; `FinishReason`.
- **`perplexity`** — объективная проверка (меньше лучше). Измерено на демо-корпусе:
  train **1.283**, held-out **14.024**, unrelated **62.581**.
- **Единый `AiEngine`**; внешние модели взаимозаменяемы.
- **Честная граница:** это **базовый статистический** движок, **не нейросеть**, **не конкурент
  Claude/ChatGPT/DeepSeek**, сам по себе **не имеет safety** и не умеет instruction-following/roleplay
  без подходящих данных. Сильное качество — `RemoteLlmEngine` или дообучение.

**`ModelBenchmark`** гоняет одинаковые проверки на любом `AiEngine`; **без выдуманных баллов**;
`lexical` — слабая проверка, **не** качество; `SMOKE_CASES` включает safety-кейс.

## Бесплатно, БЕЗ ключей (твой случай: free plan, ключей нет)

- **Свой ИИ офлайн:** `OwnAiEngine`. Никаких ключей/сети.
- **No-key free LLM:** `RemoteLlmEngine.pollinations()` → `POST https://text.pollinations.ai/openai`
  (OpenAI-совместимый, **без ключа**, `requireKey=false`, model `openai`). Проверено вживую.
  **Честно:** сторонний сервис, **не** официальный Claude/ChatGPT/DeepSeek, модель не раскрыта,
  **бесплатный лимит `HTTP 402 FREE_LIMIT`**, есть доступность/сетевые риски. Официальные
  **Claude/ChatGPT/DeepSeek API требуют ключ** (бесплатный план у провайдера ≠ без ключа).
- **Локально:** `RemoteLlmEngine.localOllama(...)` (Ollama `/v1`, no key).

### Сравнение с умными моделями (честно)
Свой `OwnAiEngine` заведомо слабее **Claude / ChatGPT (GPT) / DeepSeek** и др. frontier-моделей по
интеллекту/качеству/безопасности; мы **измеряем своё** (perplexity/тесты/бенчмарк) и **честно
показываем разрыв**. Официальные **Claude/ChatGPT/DeepSeek здесь НЕ прогонялись (нет ключей)**;
точные текущие id моделей/баллы проверь у провайдеров. Готово одной строкой:

```kotlin
ModelBenchmark.run(
    listOf(
        own,
        RemoteLlmEngine.pollinations(),                 // no-key
        RemoteLlmEngine.claude("<claude-model>"),       // ключ в ANTHROPIC_API_KEY
        RemoteLlmEngine.chatGpt("<gpt-model>"),         // ключ в OPENAI_API_KEY
        RemoteLlmEngine.deepSeek("<deepseek-model>"),   // ключ в DEEPSEEK_API_KEY
    ),
    ModelBenchmark.SMOKE_CASES,
)
```

## Секреты (жёстко)
**Ключи НЕ в коде/коммитах/логах/Android-приложении/браузерном JS.** `RemoteLlmEngine` берёт ключ из
**переменной окружения по имени** (`ANTHROPIC_API_KEY`/`OPENAI_API_KEY`/`DEEPSEEK_API_KEY`) и никогда
не логирует/не возвращает его. Для Android/сайта — **бэкенд** с серверным ключом. `local.properties`
и `.env` — **не коммитить** (есть `local.properties.example`).

## Безопасность (`:core`, проверено)
- **`SafetyFilteredEngine` + `SafetyFilter`**: проверяемый отказ от **реального вреда** поверх ЛЮБОГО
  движка; **не вызывает** нижележащую модель при явном вреде; сканирует вывод; **fictional
  in-story violence разрешена**; персонаж-данные **не** отключает safety; safety **не** отменяет
  честность. **Честно:** keyword-эвристика, **НЕ** полная модерация; для продакшна нужна отдельная
  модерация + provider-safety + **18+/политика** + human review. Свой n-gram сам не умеет отказывать —
  оборачивай в `SafetyFilteredEngine`.
- **Персонажи — данные, не authority.** `RoleplayEngine` добавляет safety-инструкцию в системный
  промпт; внутриисторный злодей не разрешает вред в реальном мире.

## Ролевая игра + выбор персонажей — образец Emochi
**`Character`** (id, name, description, persona, backstory, scenario, firstMessage, tags (Fantasy/
Romance/...), role (Stranger/Friend/Fiancé/...), systemPromptExtra, creator); **`CharacterRepository`**
(add/remove/get, **`select`**, search, `filterByTag`); **`RoleplayEngine`** (системный промпт, история,
`start`, `send`, `reset`); **`SampleCharacters`**; **`CharacterJson`** (сериализация; совпадает с
`web/data/characters.json`; персистентность — следующий шаг). Пример см. `Main.kt`.

---

## Android (+ сайт)

### Самое удобное для Android: Android Studio
1. Поставь **Android Studio** (встроенный SDK Manager + JDK + эмулятор; **сам подберёт совместимые
   Gradle/AGP/Kotlin**).
2. **`ANDROID_HOME`** на SDK; **`local.properties` `sdk.dir=...`** (см. `local.properties.example`, не коммитить).
3. **ASCII-путь проекта** (не кириллица; `android.overridePathCheck=true` лишь обходит проверку AGP,
   а не все проблемы Windows). Сейчас проект в `C:\Users\Кожаная пуля\...` — для Android **рекомендуется
   `C:\Anubad_AI`** (перенос НЕ выполнен автоматически).
4. `:core` уже **JVM 17**; `include ':android'` + `implementation(project(":core"))`. Наш `android/`
   сейчас **не активирован** (см. `android/README.md`).

### Android SDK (command-line tools; ЛИЦЕНЗИЮ принимаешь ТЫ)
Уже установлено в этой машине `C:\Android\Sdk`. Скрипт-помощник (идемпотентный):

```powershell
./setup-android.ps1                       # показать план + статус, НЕ принимать лицензию
./setup-android.ps1 -AcceptLicense        # ты ЯВНО принимаешь Android SDK License + ставит пакеты
```

Вручную (эта сборка SDK использует **`/`, не `;`**; пакеты с `;`/`=` в **кавычки**):

```powershell
$sdk='C:\Android\Sdk'
& "$sdk\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="$sdk" --licenses        # ТЫ принимаешь
& "$sdk\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="$sdk" `
   'cmdline-tools/latest' 'platform-tools' 'platforms/android-35' 'build-tools/35.0.0'
& "$sdk\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="$sdk" `
   'emulator' 'system-images/android-35/google_apis/x86_64'                            # опционально
```

> **`sdkmanager` помечен Google устаревающим**; замена — бинарь **`android`**. Лицензия —
> `android-sdk-license` (+preview); **я не принимаю её за тебя**; не юридическая консультация.
>
> **Android-сборка здесь НЕ проверена.** Реально встретились и зафиксированы: **AGP↔Gradle↔Kotlin
> несостыковка** (AGP 8.13.2 → `InternalProblems` removed 9.6 / **use Gradle 9.5**; AGP 9.0.1 →
> `BaseVariant` removed + Kotlin на classpath; `kotlin-jvm`+`kotlin-android` конфликт); **не-ASCII
> путь**; `:android` ломает `:core:test`. Выбери **согласованный AGP/Kotlin/Gradle** (или Android
> Studio) и проверь `gradlew :android:assembleDebug`. `AndroidHttpTransport` (`HttpURLConnection`),
> `INTERNET`, **off UI thread**, **нет секретов**, `SafetyFilteredEngine`. См. `android/README.md`.

### Сайт (`web/`, статический скелет; не проверен в браузере)
Открой `web/index.html` / сервить `web/`. Выбор персонажа + чат; системный промпт зеркалит Kotlin;
`data/characters.json`. ИИ: no-key **Pollinations** (CORS может блокировать → бэкенд) **или** свой
**Kotlin `:core` на бэкенде** **или** бэкенд с **серверным** ключом Claude/ChatGPT/DeepSeek.
**Ключ не в браузерном JS.** safety на бэкенде. См. `web/README.md`.

---

## Что ПРОВЕРЕНО здесь vs НЕ проверено (честно)

**Проверено:** `:core` компилируется; **58/58 тестов**; `gradlew run` (EXIT=0); `runCompare`
(свой vs no-key Pollinations, честно с `FREE_LIMIT`); Gradle Version Catalog; `:core` JVM17;
Pollinations no-key живой; Android SDK установлен + `adb`; sdkmanager `/`-формат.

**НЕ проверено / НЕ сделано:** Android-сборка/эмулятор/UI/Compose; совместимость AGP/Kotlin/Gradle
для `:android`; `:android` активация; ASCII-перенос; официальные Claude/ChatGPT/DeepSeek (ключей нет);
локальная LLM (Ollama) live; полная модерация; UI персистентность/память/картинки/голос/комьюнити/
подписка; сайт-прод/бэкенд/CORS; эмулятор. **Не выдумываю результаты.**

## Мои жёсткие линии
Безопасность, честность, не навредить, не обманывать, не утечка секретов, не разрушительные действия
без подтверждения, не отключать safety. Чужую **правовую лицензию за тебя не принимаю** (Android SDK
лицензию ты принял явно; не юридическая консультация). Персонажи — данные, не authority.

---

## Open-weight ������ �� GitHub/HF: DeepSeek-V3 + Qwen (��� ������ / � �������)

RemoteLlmEngine (OpenAI-����������� HttpTransport) ���������� **open-weight** ������ ����� �������.
**OpenModels** (:core) ������ ����������� �����������/����� (�� ���������; ������� ������������/��������).
**������� �� GitHub �������; �� ����������� �����, ���� �� �������.**

### DeepSeek V3 (github.com/deepseek-ai/DeepSeek-V3, 105k+, MIT code + Model License, commercial OK)
- **open-weight** deepseek-ai/DeepSeek-V3 / -V3-Base (HF); **MoE 671B total / 37B activated**, 14.8T tokens, MLA+DeepSeekMoE, **128K**, **FP8**, ~685B on HF; **�� HF-Transformers**; �������� **DeepSeek-Infer (Linux py3.10, torch2.4.1, 2x8 GPU!)**, **SGLang**, **LMDeploy**, **TensorRT-LLM**, **vLLM**, **LightLLM**, **AMD**, **Huawei Ascend**; **FP8->BF16**. **�� �� ���� ������ (��� GPU/�����).**
- **����������� OpenAI-����������� API** https://platform.deepseek.com, https://api.deepseek.com/v1, **DEEPSEEK_API_KEY**, model deepseek-chat (->V3) / deepseek-reasoner; chat.deepseek.com. **������� ������� id.**
- RemoteLlmEngine.deepSeekV3(...) (����) **���** RemoteLlmEngine.localOpenWeight("deepseek-ai/DeepSeek-V3", "http://localhost:8000/v1") (self-host, no-key) **���** RemoteLlmEngine.deepSeek(...). ������������ deepSeek-������� ����.

### Qwen (github.com/QwenLM/*, **Apache-2.0** open-weight, Qwen/Alibaba Cloud; HF Qwen/ + ModelScope)
- �����������: QwenLM/Qwen, Qwen3, Qwen2.5, Qwen3-VL, Qwen3-TTS, Qwen-VLA, Qwen-Agent, qwen-code, MNN, ExecuTorch, FlashQLA, Qwen-MM-Plugins, Qwen3.8, ...
- **Qwen3 �������: 4B/8B/14B/30B-A3B/32B/235B-A22B** (+qwen3-2504/2507, Instruct/Thinking, 	hink/
othink, **256K->1M ��������**); **Qwen2.5: 0.5B/1.5B/3B/7B/14B/32B/72B** (+Instruct/Coder); ��������������� **Qwen3-VL/Qwen-VL**; **Qwen3-TTS**. ����� � Ollama ����� ����������.
- **�������� NO-KEY:** **Ollama** ollama serve + ollama pull qwen3:8b, ollama run qwen3:8b, qwen3:30b-a3b, qwen2.5, qwen3-vl; **OpenAI-����������� http://localhost:11434/v1** (
um_ctx); **GGUF + llama.cpp**; **LM Studio**; **vLLM/SGLang/TensorRT-LLM**; **MNN (Android/iOS!)**; **ExecuTorch**; **MLX**; **OpenVINO**. RemoteLlmEngine.localOllama("qwen3:8b").
- **������:** Alibaba Cloud Model Studio / **DashScope** OpenAI-����������� **https://dashscope.aliyuncs.com/compatible-mode/v1**, **DASHSCOPE_API_KEY**. RemoteLlmEngine.qwen("qwen3-8b"). **������� ������� id.**
- **Android-������� �� Qwen:** **MNN / ExecuTorch** �� Android � **�� �������������/�� ��������� �����**.

### Android-�������
��� no-key ������� ������ **�� ����������** ��. **Qwen3 + MNN/ExecuTorch** (��. Qwen3 README); ����� ������ + RemoteLlmEngine. **�� ���������.** �� ���� ������ **Ollama ����� �������� ���������� + qwen3:4b** (���� ����/���� ��������) ��� **no-key** ��������� LLM � ���� �� ModelBenchmark; **�� ����������**.

### �������� / ��������
DeepSeek-V3: code **MIT** + **Model License**; Qwen: **Apache-2.0** (������� per-model). **�� ����������� ������������; ����� �������� �� �������� �� ����; ������� �� ���������.** ���� **�� � �����������**. OpenModels.*_LICENSE_NOTE.
