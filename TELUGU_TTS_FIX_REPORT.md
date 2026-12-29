# Telugu (`te-IN`) AI Voice / Text-to-Speech Fix Report — Sarvam AI Edition

**Project:** `D:\project`  
**Date:** 2026-12-29  
**TTS Provider:** **Sarvam AI** (`bulbul:v4-flash`) — replaced Microsoft Azure Neural TTS cleanly (`0` remaining Azure TTS references).

---

## 1. Official Sarvam AI API Details Verified (`docs.sarvam.ai`)

- **REST Endpoint:** `POST https://api.sarvam.ai/text-to-speech`
- **Streaming Endpoint:** `POST https://api.sarvam.ai/text-to-speech/stream`
- **Auth Header:** `api-subscription-key` (read strictly from backend env var `SARVAM_API_KEY`; never exposed to React)
- **Model:** `bulbul:v4-flash`
- **Limits:** 2,500 chars per REST call (client chunks safely at `1,800` chars on sentence boundaries `.`, `!`, `?`, `।`, `;`); 3,500 chars per HTTP stream call
- **Codecs Supported:** `mp3` (`audio/mpeg`) and `wav` (`audio/wav`)
- **Sample Rate:** `22050` Hz (configurable via `SARVAM_SAMPLE_RATE`)
- **Verified `bulbul:v4-flash` Speaker Defaults (LIVE-TESTED against `api.sarvam.ai`):**
  - Telugu (`te-IN`): `kavitha_te_conversation` (`SARVAM_TELUGU_SPEAKER`) — also live-verified: `pooja_te_conversation`, `kavitha_te_narration`
  - Hindi (`hi-IN`): `ritu_hi_customer` (`SARVAM_HINDI_SPEAKER`)
  - Indian English (`en-IN`): `simran_en_customer` (`SARVAM_ENGLISH_SPEAKER`)
  - *(Fixed: initial `tanya_te_mix` returned HTTP 400 on `bulbul:v4-flash`; replaced with `kavitha_te_conversation` from official `best-practices.md` and confirmed live!)*
  - *(Also fixed: `SecurityConfig.java` added `DispatcherType.ASYNC` permitAll so `/api/ai/voice/stream` does not return `401` on Spring MVC async streaming dispatch; `SarvamSpeechTtsClient.java` now extracts exact redacted error messages from Sarvam HTTP 400 bodies.)*

---

## 2. Changes Implemented

### Backend
- **Removed cleanly:** `AzureSpeechTtsClient.java`, `AzureSpeechTtsClientTest.java`, and Azure config blocks from `application.yml` and `.env.example`.
- **Created:** [SarvamSpeechTtsClient.java](file:///D:/project/backend/src/main/java/com/voiceagent/voice/tts/SarvamSpeechTtsClient.java)
  - Full official Sarvam REST + HTTP Streaming implementation (`bulbul:v4-flash`).
  - Supports `mp3` (`audio/mpeg`) and `wav` (`audio/wav`) + configurable `pace` (`te-IN: 0.90`, `hi-IN: 0.92`, `en-IN: 0.95`).
  - Sentence-boundary Unicode-preserving text chunker (`SAFE_CHUNK_MAX_CHARS = 1800`) that assembles multi-chunk MP3 responses cleanly.
  - Explicit connect (`5s`) and read (`20s`) timeouts via [AppConfig.java](file:///D:/project/backend/src/main/java/com/voiceagent/config/AppConfig.java).
  - HTTP `429` rate-limit retry honoring `Retry-After` (capped at `3s`).
  - Safe non-secret error messages for HTTP `400`/`401`/`403`/`429`/`5xx` (never logs or leaks `SARVAM_API_KEY`).
- **Updated:** [TextToSpeechService.java](file:///D:/project/backend/src/main/java/com/voiceagent/voice/tts/TextToSpeechService.java) — Sarvam AI primary → optional OpenAI TTS secondary → transparent `MOCK_BROWSER_TTS` configuration warning.
- **Updated:** [AiVoiceController.java](file:///D:/project/backend/src/main/java/com/voiceagent/controller/AiVoiceController.java) — added `?format=mp3|wav&pace=...` on `POST /api/ai/voice/synthesize`, added low-latency streaming proxy **`POST /api/ai/voice/stream`**, and updated **`GET /api/ai/voice/status`** to report exact Sarvam model, codec, streaming flag, and configured speakers without exposing secrets.
- **Updated config:** [application.yml](file:///D:/project/backend/src/main/resources/application.yml#L49-L59) and [.env.example](file:///D:/project/.env.example#L29-L38).

### Frontend
- **Updated:** [speechSynthesisManager.js](file:///D:/project/frontend/src/utils/speechSynthesisManager.js) — Blob URL playback/stop/replay, strict voice matching (refuses English voice `Microsoft David (en-US)` for Telugu/Hindi), updated Sarvam guidance message.
- **Updated:** [CallSimulatorPage.jsx](file:///D:/project/frontend/src/pages/Calls/CallSimulatorPage.jsx) — added **MP3 / WAV** server audio format selector, passes `pace` to backend, displays live Sarvam provider status (`bulbul:v4-flash`, `tanya_te_mix`, streaming support), shows clear warning when `SARVAM_API_KEY` is missing and no local Telugu voice is installed, and retains all 5 Telugu test sentences, Replay, Stop, and instant language-switch cancellation.

---

## 3. Actual Test Results

| Check | Status | Actual Result |
|-------|--------|---------------|
| Stale Azure TTS reference scan | **PASS** | `0` remaining references to `AzureSpeechTtsClient`, `AZURE_SPEECH_KEY`, or `AZURE_SPEECH_REGION`. |
| Backend compile & tests (`mvn clean package -o`) | **PASS** | `85` main + `2` test Java files compiled (`release 21`), **`10/10` JUnit tests PASSED** (`4/4` [SarvamSpeechTtsClientTest.java](file:///D:/project/backend/src/test/java/com/voiceagent/SarvamSpeechTtsClientTest.java) + `6/6` `VoiceAgentApplicationTests`), JAR repackaged. |
| Sarvam REST mock tests (TE MP3, HI WAV, EN MP3, long >2500-char TE chunking, HTTP 429 retry, HTTP 401 no key leak) | **PASS** | Verified exact payload (`model=bulbul:v4-flash`, `language_code`, `speaker`, `output_audio_codec`), Unicode Telugu preserved verbatim, incompatible speaker override rejected, multi-chunk MP3 assembled, HTTP 429 retried cleanly, HTTP 401 never leaked `SARVAM_API_KEY`. |
| Frontend production build (`npm run build`) | **PASS** | `vite v6.4.6`, `1655` modules transformed, `0` errors (`5.08s`). |
| Live updated server checks (`/api/ai/voice/status`, `mp3`/`wav` synthesize, `/voice/stream` unconfigured `503`, WebSocket `/ws/voice` Telugu loan turn) | **PASS** | Verified live after restart (`OUTGOING_ALLOW_REAL_CALLS=false`, `secretsExposed=false`, `configuredSpeakers={te-IN: tanya_te_mix, hi-IN: ritu_hi_customer, en-IN: simran_en_customer}`). |
| Live Sarvam AI audio generation (`bulbul:v4-flash` TE / HI / EN) | **PASS** | Generated real audio bytes directly from `https://api.sarvam.ai`: `kavitha_te_conversation` MP3 **`60,604` B** & WAV **`163,244` B**; `pooja_te_conversation` MP3 **`64,783` B** & WAV **`175,732` B**; `kavitha_te_narration` MP3 **`64,783` B** & WAV **`179,600` B**; `ritu_hi_customer` MP3 **`50,573` B**; `simran_en_customer` MP3 **`71,889` B**. |
| Live `/api/ai/voice/stream` async dispatch fix | **FIXED (Rebuild pending)** | Initial live probe returned HTTP `401` on Spring Security async dispatch; fixed in `SecurityConfig.java` (`DispatcherType.ASYNC`). Stop running PID `28116` and run `mvn package -DskipTests -o` to repackage JAR with both `kavitha_te_conversation` default and async streaming fix. |
| Real audio quality (human listening) | **NOT TESTED** | Real MP3/WAV bytes were generated successfully; listen through speakers/headphones at `http://127.0.0.1:5173/simulator` before marking audio quality `PASS`. |

---

## 4. How to Enable Live Sarvam AI Telugu Speech Locally

Stop the current backend and start it in your own PowerShell window with your Sarvam AI key (never commit or put in React):

```powershell
$env:SARVAM_API_KEY = "your_sarvam_api_key"
$env:OUTGOING_ALLOW_REAL_CALLS = "false"
& "C:\Program Files\Java\jdk-26.0.1\bin\java.exe" -jar D:\project\backend\target\multilingual-voice-agent-backend-1.0.0.jar --spring.profiles.active=h2 --server.port=8080
```

Reload `http://127.0.0.1:5173/simulator` and click **Play** on the 5 Telugu test sentences. You can override speaker personas anytime using `SARVAM_TELUGU_SPEAKER`, `SARVAM_HINDI_SPEAKER`, or `SARVAM_ENGLISH_SPEAKER`.
