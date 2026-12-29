# ABC Bank — Banking-Only Implementation Report (Phase 1)

**Project:** `D:\project`  
**Date:** 2026-12-29  
**Active AI Domain:** `ABC_BANK` (`BANKING_ONLY_MODE=true` by default; reversible to `false` for Phase 2 Real Estate)  
**Deployment / Calls / Git Constraints:** Not deployed, not committed, not pushed; `OUTGOING_ALLOW_REAL_CALLS=false` preserved; all Real Estate source files, DB tables, services, APIs, and frontend pages preserved intact for Phase 2.

---

## 1. Architecture Changes Implemented

### A. Strict Banking-Only Domain Isolation
- [application.yml](file:///D:/project/backend/src/main/resources/application.yml#L35-L45) — added:
  - `app.ai.banking-only-mode: ${BANKING_ONLY_MODE:true}` (Phase 1 default)
  - `app.banking.auth-session-ttl-minutes: ${BANKING_AUTH_SESSION_TTL_MINUTES:15}`
- [AIConversationService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/AIConversationService.java):
  - **Pre-LLM validation:** When `bankingOnlyMode=true`, active domain is forced to `BANKING`; property inventory, leads, appointments, budgets, and locations are **never** loaded into Banking prompts or LLM context; explicit `REAL_ESTATE` requests return `BANKING_ONLY_MODE_ACTIVE` with zero property data.
  - **Post-generation contamination guard:** `REAL_ESTATE_CONTAMINATION` regex scans every outgoing Banking reply and blocks/replaces accidental non-banking terms (`abc properties`, `2bhk`/`3bhk`, `site visit`, `rera`, `skyline towers`, etc.) while allowing legitimate home-loan banking replies.
  - **Domain-isolated anti-repetition:** Banking fallback only suggests banking topics; Real Estate fallback (for Phase 2) only asks for location/budget — zero cross-domain leakage.
- [AiVoiceController.java](file:///D:/project/backend/src/main/java/com/voiceagent/controller/AiVoiceController.java#L81-L86) — `GET /api/ai/voice/status` now exposes `bankingOnlyMode` and `activeDomain` (`ABC_BANK` vs `MULTI_DOMAIN`).
- Legacy multi-domain regression tests (`AiIntelligenceComprehensiveTests`, `ResponseSimplicityTests`, `VoiceAgentApplicationTests`) explicitly pass `@TestPropertySource(properties = "app.ai.banking-only-mode=false")` to confirm Phase 2 Real Estate remains preserved and unbroken.

### B. Banking Knowledge Base (40 Verified Entries + Confidence Threshold)
- [BankingKnowledgeService.java](file:///D:/project/backend/src/main/java/com/voiceagent/banking/BankingKnowledgeService.java):
  - Raised minimum match threshold to **`MIN_CONFIDENCE_SCORE = 6`** (`ScoredEntry` now returns `confidence` and `sourceType`: **`BANK_SPECIFIC`** vs **`GENERAL_BANKING`**).
  - Exact whole-token matching for banking acronyms (`upi`, `kyc`, `fd`, `rd`, `emi`, `ifsc`, `micr`, `pin`, `otp`, `cvv`, `neft`, `rtgs`, `imps`, `tds`, `atm`, `pan`, `ecs`, `bsbda`, `cibil`, `dicgc`) to stop unrelated partial-word matches.
  - Added 3 new entries (**40 total**): `ACC_TYPES_OVERVIEW`, `CARD_ATM_TXN_FAILURE`, `CARD_BILL_PAYMENT`.
  - Expanded Telugu, Hindi, Tenglish, and Hinglish keywords across all categories (including `"కార్డు పోయింది"`, `"డెబిట్ కార్డ్ ఎలా బ్లాక్"`, `"एटीएम पिन कैसे बदलें"`, `"एफडी समय से पहले निकाल"`, `"ఫేక్ sms"`, `"stop a cheque"`).

### C. Security, Auth Session Expiry & Transcript Redaction
- **Session expiry:** `authVerifiedAt` older than `BANKING_AUTH_SESSION_TTL_MINUTES` (`15` min default) automatically resets `authVerified=false`, sets `authStatus=EXPIRED`, logs `BANKING_AUTH_EXPIRED` in audit logs, and blocks balance/transaction/account-status access.
- **Database transcript redaction:** Raw OTP/PIN/CVV/password/full card numbers are replaced with **`[REDACTED_SENSITIVE_INPUT]`** before saving incoming `CUSTOMER` rows in `conversation_messages` (never persisted in DB transcripts or diagnostics).
- **Urgent fraud priority:** Runs at top of `handleBankingTurn(...)` without auth delay, registers a `HIGH`-priority ticket, returns `1930` / `cybercrime.gov.in` guidance, and never leaks private balances.

### D. Natural Sequential Conversation & Multilingual Fixes
- **One-question-at-a-time state:**
  - **Loans:** type → amount (`loanAmountInr`) → `ASK_MONTHLY_INCOME` (`monthlyIncomeInr`) → preliminary `LOAN_ELIGIBILITY_RESULT` asking credit score (when within indicative limit) → score-adjusted `LOAN_ELIGIBILITY_RESULT` (`creditScore`, surviving EN→TE→HI switches).
  - **Complaints:** generic `"I want to file a complaint"` asks `ASK_COMPLAINT_DETAILS` (*"Which banking issue would you like to report?"*) → registers ticket on the next turn.
- **Real bugs caught by the 210-question suite and fixed:**
  - **Critical Telugu bug:** `"మొబైల్ బ్యాంకింగ్ యాప్ ఎలా వాడాలి?"` matched substring `"బై"` (*bye*) inside `"మొబైల్"` (*mobile*) and triggered `END_CALL`! Fixed with Unicode boundary regex.
  - `"Change my bank communication address"` triggered `BRANCH_INFO` → excluded address-change requests.
  - `"FD interest rate confirmation"` triggered `LOAN_INFORMATION` → excluded deposit terms from loan matcher.
  - `"What happens on ECS EMI bounce?"` triggered `EMI_CALCULATION` → excluded bounce/ECS/foreclosure from EMI calculator.
  - `"Is ITR required for self employed loan?"` triggered `LOAN_INFORMATION` → routed to `LOAN_DOCUMENTS` KB.
  - `"How do I add a nominee to my account?"` triggered `ACCOUNT_SERVICES_INFO` → excluded specific account sub-topics.
  - `"ATM withdrawal problem"` / `"money transfer problem"` registered unwanted tickets → excluded from generic `"problem"` ticket creation.
  - `"What is the MICR code for your branch?"` hit hardcoded `BRANCH_INFO` → routed cleanly to `SRV_IFSC_MICR_BRANCH` KB.
  - `"na account balance entha?"` → added `"na account"` to `TELUGU_TRANSLIT` in [LanguageDetectionService.java](file:///D:/project/backend/src/main/java/com/voiceagent/voice/conversation/LanguageDetectionService.java#L16).
  - `"ఉంది"` / `"అవును"` / `"yes"` / `"हाँ"` after greeting → handled naturally via `AFFIRMATIVE_CONTINUE`.

### E. Dedicated ABC Bank Banking-Only Simulator UI
- [CallSimulatorPage.jsx](file:///D:/project/frontend/src/pages/Calls/CallSimulatorPage.jsx):
  - **ABC Bank Controls** with **`BANKING-ONLY`** badge; Real Estate selector and property quick actions removed from the active simulator (*preserved for Phase 2*).
  - Live **Auto-Listen ON/OFF**, **Mic Permission**, **Current Language**, **Auth Status** (`VERIFIED` / `EXPIRED` / `NOT_VERIFIED`), **Collected Information** progress chips, **KB Sources** in diagnostics, **Transfer Human**, and **Manual End Call**.

---

## 2. Verification Results (Mocked vs Live Clearly Separated)

> **Important Honesty Notice:** The automated 210-question suite and 105-question suite ran in the offline sandbox with `SARVAM_API_KEY=""` (**`MOCK_LOCAL_AI` + deterministic KB/guardrails**). Do **not** treat mocked test pass rates as live Sarvam LLM accuracy — live LLM evaluation must be run separately with an active `SARVAM_API_KEY`.

| Check / Test | Mode | Status | Actual Result |
|---|---|---|---|
| `BankingOnlyAgentTests` — **210 diverse Banking questions** (EN, TE, HI, Tenglish, Hinglish across A–G) | Mocked LLM / Real Spring + H2 (`BANKING_ONLY_MODE=true`) | **PASS** | **`210/210`** passed relevance, Banking-Only flag, and zero Real Estate contamination (improved from 185/210 → 206/210 → **210/210**) |
| `BankingOnlyAgentTests` — `REAL_ESTATE` blocking, auth expiry (`EXPIRED`), DB OTP redaction, sequential complaint & loan (EN→TE→HI), KB threshold rejecting weather query, Telugu `"ఉంది"` affirmative, urgent fraud `1930` | Real Spring + H2 (`BANKING_ONLY_MODE=true`) | **PASS** | All 9 assertions passed |
| `OpenEndedBankingAiTests` (105 Banking questions + KB Admin CRUD/RBAC + anti-repetition) | Real Spring + H2 | **PASS** | **`3/3`** test methods (**`105/105`** questions) passed |
| `ResponseSimplicityTests` (formatter, safety preservation, Telugu lost card, sequential slots, 4× silence no-end, honest transfer, RE non-mixing) | Real Spring + H2 (`banking-only-mode=false` for Phase 2 RE check) | **PASS** | **`4/4`** passed |
| `AiIntelligenceComprehensiveTests` | Real Spring + H2 (`banking-only-mode=false`) | **PASS** | **`3/3`** passed |
| `SarvamLlmClientServiceTest` | Mock HTTP (`MockRestServiceServer`) | **PASS** | **`3/3`** passed |
| `SarvamSpeechTtsClientTest` | Mock HTTP (`MockRestServiceServer`) | **PASS** | **`4/4`** passed |
| `VoiceAgentApplicationTests` | Real Spring + H2 (`banking-only-mode=false`) | **PASS** | **`6/6`** passed |
| **Total Backend Maven Suite** | `mvn test -o` (Mockito `-javaagent`) | **PASS** | **`25/25` tests passed, `0` failures, `0` errors (`BUILD SUCCESS`, 36.3s)** |
| Frontend Voice State Machine Unit Tests | `node --test` | **PASS** | **`3/3`** passed (`146ms`) |
| Frontend Production Build | `npm run build` | **PASS** | `vite v6.4.6`, **`1656` modules**, `0` errors (`5.72s`) |
| Physical Browser Mic (Telugu hands-free `"ఉంది"`) | Real User Chrome/Edge Mic (earlier screenshot) | **PASS (partial)** | Confirmed `Mic Permission: GRANTED`, `Auto-Listen: ON`, `Listening to Customer`, automatic capture of `"ఉంది"` without clicking Speak |
| Live Sarvam AI LLM (`sarvam-105b-conversations`) accuracy on 210 questions | Live API | **NOT TESTED** | Offline sandbox has no network; user's earlier local shell had a 23-char placeholder key causing HTTP `403` |
| Live Sarvam AI TTS (`bulbul:v4-flash`) human acoustic quality | Live API + Hardware | **NOT TESTED** | Requires valid `SARVAM_API_KEY` + manual listening |
| Standalone JAR restart E2E probe on port `8080` | Local Runtime | **BLOCKED** | User's running backend holds `target/multilingual-voice-agent-backend-1.0.0.jar` lock until stopped with `Ctrl + C` |
| Live MySQL 8 DDL apply | Live DB | **BLOCKED** | `MYSQL_PASSWORD` not set in environment |
| Deployment / Git commit / Push | — | **NOT PERFORMED** | Kept local per instructions; `OUTGOING_ALLOW_REAL_CALLS=false` |

---

## 3. Known Limitations & Next Step
1. **Valid `SARVAM_API_KEY` required for live AI & Telugu voice:** Stop the running backend (`Ctrl + C`), rebuild the JAR (`mvn package -DskipTests -o`), and start it with a real `sk_...` key from `https://dashboard.sarvam.ai` (never commit or paste keys in chat).
2. **Real OTP provider & core-banking API:** Authentication verification is simulated (`BANKING_AUTH_VERIFIED_SIMULATED`); live core-banking balances, loan application status, and CIBIL scores are intentionally **not** fabricated.
3. **Real Estate Phase 2:** All Real Estate code, DB tables, APIs, and pages remain intact; simply set `BANKING_ONLY_MODE=false` when Phase 2 begins.

