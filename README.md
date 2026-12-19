# Cura — مساعد طبي ذكي (Android Native)

**Cura** (`com.cura.medicalai`) is a native Android application built with
**Kotlin + Jetpack Compose + Material 3**. It is a multimodal medical reference
assistant that runs entirely on free cloud APIs — no personal servers and no
heavy on-device models.

> ⚠️ **إخلاء مسؤولية طبي:** Cura أداة تعليمية ومرجعية ولا تُغني عن الطبيب
> المختص، ولا تقدّم تشخيصًا نهائيًا أو وصفة ملزمة.

## Tech stack

| Layer | Technology |
| --- | --- |
| UI | Kotlin, Jetpack Compose, Material 3, RTL-first Arabic |
| minSdk / targetSdk | 26 / 35 |
| Networking | Retrofit 2 + OkHttp 4 (incl. WebSocket) + Kotlinx Serialization |
| Local data | Room (chat history, flashcards, lab results, library) |
| Secrets | `EncryptedSharedPreferences` (Android Keystore) — BYOK |
| Camera / OCR | CameraX + `PdfRenderer` + Gemini Vision OCR |
| Extras | Coil, BiometricPrompt, `android.graphics.pdf.PdfDocument`, Android TTS |

## Screens (6)

1. **Onboarding wizard** — interactive first-run setup with direct links to the
   free key consoles and a *«ابدأ الآن بمفتاح Gemini فقط»* fast start.
2. **Smart medical chat** — 5 modes, clickable citation chips
   (`[book_title | صـ page_number]`) that open the exact retrieved Qdrant
   passage, tap-to-explain medical dictionary with TTS, full attachments
   (camera, gallery, short video, PDF with automatic Vision OCR, voice note)
   and one-tap live call.
3. **Live call** — Gemini Live API over WebSocket with true barge-in
   (`AcousticEchoCanceler` + energy VAD), 1 FPS CameraX streaming, live
   captions, and an alternate voice mode (Groq Whisper + LLM + Android TTS).
4. **Lab / Rx analyzer** — colored classification cards
   (طبيعي / مرتفع / منخفض / حرج / غير قابل للتقييم) plus the OpenFDA
   **bidirectional** interaction checker that never claims "safe" on an empty
   result.
5. **Library & tools** — Qdrant filtering by `specialty` / `book_title`,
   PubMed & OpenFDA toggles, offline flashcards + MCQ, and offline clinical
   calculators (BMI, eGFR CKD-EPI, Anion Gap, Corrected Calcium, MAP, GCS,
   Wells) with *send-to-chat*.
6. **Settings & key vault** — encrypted BYOK entry with per-provider
   connection tests, optional local profile, dialect + detail level,
   optional biometric lock, quick data wipe and JSON backup export/import.

## Phase 1 cloud contract (v1.0.0)

Everything in [`cloud_phase1/`](cloud_phase1/) is the reference copy of the
cloud infrastructure contract:

- `cura_colab_indexer.py` — batch indexer (`:batchEmbedContents`, 100 chunks
  per call) that populates the Qdrant collection **`cura_medical_refs`** with
  the fixed **7-field payload** (`book_title`, `specialty`, `page_number`,
  `chunk_index`, `text`, `language`, `source_file`).
- `.github/workflows/keep_qdrant_alive.yml` — 5-day Qdrant health check.
- `cura_system_prompts.json` — the six mode prompts (the app ships the same
  texts in `app/src/main/assets/cura_system_prompts.json`).
- `cura_api_contract.md` — the machine-readable contract constants.

App-side enforcement:

- `gemini-embedding-2`, **768** dimensions, query prefix
  `"task: search result | query: "` and **L2 normalization** before search.
- `POST {QDRANT_URL}/collections/cura_medical_refs/points/query` with
  `points/search` fallback, `limit = 5`, `hnsw_ef = 128`, `rescore = true`,
  `oversampling = 2.0`.
- **STRICT_RAG_ONLY (صفر هلوسة):** if Qdrant returns no supporting passages
  the fixed refusal string is shown *without* calling any LLM, and every
  citation `[book_title | صـ page]` is programmatically verified against the
  retrieved payloads.
- Graceful degradation: no Qdrant keys yet → Gemini + PubMed + OpenFDA with a
  gentle "مكتبة الـ 200 مرجع غير مربوطة بعد" notice.

## AI router

`CuraAiRouter` unifies three providers with instant **auto-failover**
(on `429`/`5xx`, max 3 retries, exponential backoff 1s → 2s → 4s + jitter):

1. **Google Gemini** — `gemini-3.8-flash` (default), `gemini-3.5-flash-lite`,
   `gemma-4-31b-it`.
2. **GroqCloud** — `openai/gpt-oss-120b`, `qwen-3.8-27b` +
   `whisper-large-v3-turbo` transcription.
3. **OpenRouter** — `nvidia/nemotron-3.5-super-vl:free`,
   `nvidia/nemotron-3-ultra-550b-a55b:free`.

Plus a smart context trimmer (last 8 messages + compressed summary) and a
live provider/quota pill in the chat header.

## Security rules

- **Zero API keys inside the code** — every credential comes from the
  encrypted vault at runtime.
- **Zero PHI / key leakage in Logcat** — all logging goes through
  `CuraLog`, which redacts anything that looks like a credential and never
  prints message content.
- Backups of the secure vault and the Room DB are excluded from Auto Backup;
  the user exports an explicit JSON file instead.

## Build

```bash
./gradlew assembleDebug     # → app/build/outputs/apk/debug/app-debug.apk
./gradlew lintDebug         # → app/build/reports/lint-results-debug.html
```

CI (`.github/workflows/build-apk.yml`) runs both tasks on every push and
commits the artifact as **`Cura-v1.0.apk`** at the repository root.

## Repository layout

```
├── app/                      # Android application (Kotlin + Compose)
├── cloud_phase1/             # Phase 1 contract reference (indexer, workflow, prompts)
├── gradle/wrapper/           # Gradle wrapper
└── .github/workflows/        # CI: assembleDebug + lintDebug + APK publish
```
