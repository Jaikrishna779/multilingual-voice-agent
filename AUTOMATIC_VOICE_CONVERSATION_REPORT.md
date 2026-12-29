# Automatic Voice Conversation & Continuous Listening Report

**Project:** `D:\project` — Multilingual AI Voice Calling Platform (ABC Bank & ABC Properties)  
**Date:** 2026-12-29  
**Deployment / Calls Constraint:** Not deployed; `OUTGOING_ALLOW_REAL_CALLS=false` preserved.

---

## 1. Architecture Implemented

### A. Explicit 8-State Voice Call State Machine
Created [voiceCallStateMachine.js](file:///D:/project/frontend/src/utils/voiceCallStateMachine.js):
- States: `IDLE`, `LISTENING`, `CUSTOMER_SPEAKING`, `PROCESSING`, `AI_SPEAKING`, `WAITING_FOR_CUSTOMER`, `TRANSFERRED`, `COMPLETED`.
- Enforces valid transitions only (terminal states `TRANSFERRED` / `COMPLETED` reject listening/speaking transitions until a new call begins).
- `canResumeListening(...)` guarantees the microphone NEVER turns on while `AI_SPEAKING`, `PROCESSING`, `autoListen=false`, `micPermission` is `DENIED`/`UNAVAILABLE`, or call is no longer `IN_PROGRESS`.
- `shouldAcceptTranscript(...)` blocks empty/short noise, AI-busy emissions, recent duplicates (3.5s window), and **AI-echo feedback** (rejects captured substrings of the AI's last spoken reply).

### B. Continuous Hands-Free Microphone Listener + VAD
Created [autoVoiceListener.js](file:///D:/project/frontend/src/utils/autoVoiceListener.js):
- Requests microphone permission **once** per call via `navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true } })` and releases all audio tracks cleanly on call end, transfer, or component unmount.
- Uses a **single** `SpeechRecognition` instance (`continuous: true`, `interimResults: true`, `maxAlternatives: 1`) — never spawns competing listeners.
- **End-of-speech silence endpointing (1,500 ms):** buffers finalized + interim segments so short mid-sentence pauses do not prematurely split turns, then submits the complete utterance once.
- **Zero audio feedback:** pauses and aborts recognition **before** AI TTS starts (`AI_SPEAKING`), ignoring any late `onresult` callbacks, then automatically resumes listening after TTS `onEnd` / `onError` / `onBlocked`.
- Auto-restarts after periodic browser `onend` events while the call stays active; handles `no-speech`, `aborted`, `not-allowed`, and `audio-capture` errors gracefully; updates language dynamically on mid-call switches.
- Shows a clear fallback warning when Web Speech API is unavailable (text input remains fully usable).

### C. Hands-Free Call Simulator UI
Updated [CallSimulatorPage.jsx](file:///D:/project/frontend/src/pages/Calls/CallSimulatorPage.jsx):
- Live status badges: **AI Speaking**, **Listening to Customer**, **Customer Speaking**, **Processing Question**, **Waiting for Customer**, **Transferred**, **Completed**, **Idle**.
- Added **Automatic Listening: ON/OFF** toggle & badge, **Mic Permission** status badge (`GRANTED` / `DENIED` / `PROMPT` / `UNAVAILABLE`), **Current Language** badge, live interim transcript bubble, **Start Listening / Stop Listening** test controls, and prominent **End Call** buttons (sidebar + header).
- Gentle silence prompt timer (`18s`, max 2 polite reminders) keeps the call active and continues listening **without ever auto-ending**.
- Full cleanup of recognition, audio streams, timers, and TTS playback on End Call, Transfer Human, and unmount.
- Note for real telephony: Twilio/Exotel adapters remain server-side provider integrations and do not depend on browser microphone APIs.

### D. Backend Sequential Slots, Silence Handling & Honest Transfer
Updated [AIConversationService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/AIConversationService.java):
- **Sequential one-question-at-a-time loan flow:** `HOME`/`PERSONAL` loan → amount (`loanAmountInr`) → `ASK_MONTHLY_INCOME` (`monthlyIncomeInr`) → preliminary `LOAN_ELIGIBILITY_RESULT` asking credit score (only if within indicative income limit!) → score-adjusted `LOAN_ELIGIBILITY_RESULT` remembering `creditScore` (`300–900`) across turns and language switches without re-asking already-provided slots.
- **Never auto-ends or auto-transfers on silence:** Replaced `SILENCE_ESCALATION` with gentle `WAITING_FOR_CUSTOMER` prompts (`shouldEndCall=false`, `requiresHumanTransfer=false`). Calls remain open until manually ended or explicitly transferred.
- **Honest simulator transfer:** In `SIMULATOR` mode, `handleHumanTransfer(...)` explicitly states that the transfer request is **logged** and no live human agent is connected.

---

## 2. Verification Results

| Test / Check | Type | Status | Actual Result |
|---|---|---|---|
| Backend Maven suite (`mvn test -o` with Mockito `-javaagent`) | Automated | **PASS** | **`23/23` tests passed, `0` failures, `0` errors** (`BUILD SUCCESS`, 28.7s) |
| Sequential 4-turn Banking loan flow (`30L` → `55,000` → `720`) | Automated (`ResponseSimplicityTests`) | **PASS** | `LOAN_INFORMATION` → `ASK_MONTHLY_INCOME` → `LOAN_ELIGIBILITY_RESULT` (asks credit score) → `LOAN_ELIGIBILITY_RESULT` (`creditScore=720`, `preliminaryEligible=true`) |
| Repeated silence (`[silence]` × 4) keeps call active | Automated (`ResponseSimplicityTests`) | **PASS** | All 4 returned `WAITING_FOR_CUSTOMER`, `shouldEndCall=false`, `requiresHumanTransfer=false` |
| Manual End Call & honest simulator transfer | Automated (`ResponseSimplicityTests`) | **PASS** | Active call transitioned to `COMPLETED` on `/end`; separate transfer call returned `HUMAN_TRANSFER` with `"simulator mode"` disclosure |
| Open-ended Banking AI (105 diverse questions) | Automated (`OpenEndedBankingAiTests`) | **PASS** | `105/105` passed semantic relevance & guardrail checks |
| Existing Banking, Real Estate, Sarvam LLM, Sarvam TTS, Auth/DNC suites | Automated | **PASS** | `AiIntelligenceComprehensiveTests` (3/3), `SarvamLlmClientServiceTest` (3/3), `SarvamSpeechTtsClientTest` (4/4), `VoiceAgentApplicationTests` (6/6) |
| Frontend voice state machine & transcript guard unit tests | Automated (`node --test`) | **PASS** | `3/3` passed (`voiceCallStateMachine.test.mjs`, `215ms`) — transitions, illegal-state blocking, empty/busy/duplicate/AI-echo filtering |
| Frontend production build (`npm run build`) | Build | **PASS** | `vite v6.4.6`, `1656` modules transformed, `0` errors (`6.52s`) |
| Real browser physical microphone permission, live VAD timing, speaker acoustic echo test (TE / EN / HI) | Hardware / Live Browser | **NOT TESTED** | Must be verified manually in Chrome/Edge at `http://127.0.0.1:5173/simulator` with a physical microphone and speakers |
| Live Sarvam LLM + TTS continuous voice loop | Live External API | **NOT TESTED** | Local offline sandbox runs with `SARVAM_API_KEY=""`; test after restarting backend with `SARVAM_API_KEY` set |

---

## 3. Manual Browser Checklist (Physical Mic Test)

1. Rebuild and restart your local backend JAR with `SARVAM_API_KEY` (and `APP_REQUIRE_AUTH=false`, `OUTGOING_ALLOW_REAL_CALLS=false`) so the newly compiled sequential-slot and silence logic is active.
2. Open **http://127.0.0.1:5173/simulator** in Chrome or Edge.
3. Select **ABC Bank** or **ABC Properties** and click **Start Incoming**.
4. Approve the **one-time browser microphone prompt** (`Mic Permission` badge turns `GRANTED`).
5. Verify the status transitions automatically: **`AI Speaking`** → **`Listening to Customer`** (no click on Speak needed!).
6. Speak in **Telugu**, pause ~1.5s, verify it sends once → **`Processing Question`** → **`AI Speaking`** → automatically returns to **`Listening to Customer`**.
7. Switch to **English**, then **Hindi**, verify language follows and listening resumes automatically.
8. Stay silent ~18s and confirm the gentle prompt plays **without ending the call**.
9. Click **End Call** and verify the call & full transcript appear in **Call History**.

---

## 4. Known Limitations
- Browser `SpeechRecognition` is supported primarily in Chromium browsers (Chrome/Edge); Firefox/Safari users automatically receive a clear fallback notice and can continue via text input.
- Real PSTN calling remains disabled (`OUTGOING_ALLOW_REAL_CALLS=false`), and live human agent bridging is not connected in `SIMULATOR` mode (honestly disclosed in the UI and backend response).
- Deployment was NOT performed per instructions.

