# AI Response Accuracy Report — Banking & Real Estate Multilingual Voice Agent

**Project:** `D:\project`  
**Date:** 2026-12-29  
**Architecture:** One multilingual conversation engine ([AIConversationService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/AIConversationService.java)) with two strictly isolated domain agents (**ABC Bank** & **ABC Properties**), powered by **Sarvam AI LLM (`sarvam-105b-conversations`)** + **Sarvam AI Neural TTS (`bulbul:v4-flash`, `kavitha_te_conversation`)** + deterministic Java security, DB queries, and calculations.

---

## 1. Root Causes Identified & Fixed

1. **Missing full Real Estate DB inventory in LLM context:** On early turns (`ASK_LOCATION`), the LLM previously saw empty `verifiedDbMatches` and wrongly claimed *"no exact match found."* **Fix:** `buildVerifiedLlmContext()` now includes `allDatabaseProperties` on every Real Estate turn so Sarvam always quotes real titles, BHKs, prices, units, possession dates, and RERA IDs.
2. **Missing current date in LLM context:** The LLM could not resolve *"today"*, *"tomorrow"*, or *"2 days"*. **Fix:** Added `currentDate=YYYY-MM-DD (DAY_OF_WEEK)` to every LLM context.
3. **Missed Telugu / phonetic STT triggers:** Voice inputs like `"కూకట్పల్లిలో ఇళ్లు ఉన్నాయా?"`, `"టుడేస్ లో ప్లాన్ చేస్తాం"` (*two days*), `"Na account balance entha?"`, `"40 lakhs home loan EMI calculate cheyyandi"`, and `"నా క్రెడిట్ స్కోర్ ఎంత ఉండాలి?"` previously fell into generic fallbacks. **Fix:** Added Telugu script variants (including Chrome STT missing-halant spellings), Hindi phrases, and Telugu-English code-mixed keywords across both domains.
4. **Missing Banking & Real Estate intents:** Added deterministic handlers for `EMI_CALCULATION` (exact Java formula using DB rates), multi-turn `LOAN_ELIGIBILITY_RESULT` (`pendingLoanType` → `loanAmountInr` → `monthlyIncomeInr`), `COMPLAINT_STATUS` (real DB lookup by ticket ID/phone), `CREDIT_SCORE_INFO` (`INFORMATION_UNAVAILABLE` — never invents scores!), `ACCOUNT_SERVICES_INFO`, `BANKING_OVERVIEW`, `PROPERTY_AVAILABILITY` (immediate DB answer when location is known), and `APPOINTMENT_STATUS` (real DB lookup before/after booking).
5. **Missing answer verification classification & safe diagnostics:** Every AI response now carries `verificationSource` (`DATABASE_VERIFIED`, `BUSINESS_RULE_VERIFIED`, `GENERAL_INFORMATIONAL`, `INFORMATION_UNAVAILABLE`) and a redacted dev-only `diagnostics` map (zero API keys, OTPs, PINs, or CVVs).
6. **Repeated welcome greetings:** Updated both `BankingAgentPrompt.java` and `RealEstateAgentPrompt.java` with explicit anti-repetition rules on follow-up turns and improved `GENERAL_BANKING_HELP` fallback wording.
7. **Sarvam TTS & streaming bugs previously fixed:** Default Telugu speaker changed from invalid `tanya_te_mix` to verified **`kavitha_te_conversation`**; added `DispatcherType.ASYNC` in `SecurityConfig.java` for `/api/ai/voice/stream`; fixed Telugu `"లోన్"` / `"హోమ్"` / `"పర్సనల్"` matching.

---

## 2. Files Changed

- **Backend:**
  - [AIConversationService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/AIConversationService.java)
  - [BankingAgentPrompt.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/banking/BankingAgentPrompt.java)
  - [RealEstateAgentPrompt.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/realestate/RealEstateAgentPrompt.java)
  - [SarvamLlmClientService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/SarvamLlmClientService.java)
  - [ApiDtos.java](file:///D:/project/backend/src/main/java/com/voiceagent/dto/ApiDtos.java)
  - [MockBankingApiService.java](file:///D:/project/backend/src/main/java/com/voiceagent/banking/MockBankingApiService.java)
  - [RealEstateService.java](file:///D:/project/backend/src/main/java/com/voiceagent/realestate/RealEstateService.java)
  - [AiIntelligenceComprehensiveTests.java](file:///D:/project/backend/src/test/java/com/voiceagent/AiIntelligenceComprehensiveTests.java)
- **Frontend:**
  - [CallSimulatorPage.jsx](file:///D:/project/frontend/src/pages/Calls/CallSimulatorPage.jsx) — added collapsible **Dev AI Diagnostics** panel (`verificationSource` badge, `processingTimeMs`, transcript [redacted], language, domain, intent, LLM model, DB records summary, context JSON, LLM error fallback notice) and clear `SARVAM_LLM` vs `MOCK_LOCAL_AI` badges.

---

## 3. Actual Test Results (Mocked vs Live Separated)

| Test Category | Mode | Status | Actual Result |
|---------------|------|--------|---------------|
| Backend compile & Maven test suite (`mvn test -o`) | Mocked LLM / Real Spring + H2 | **PASS** | `86` main + `4` test Java files compiled (`release 21`), **`16/16` tests PASSED** (`0` failures, `0` errors). |
| Banking: Credit score (`te-IN`), EMI code-mix (`calculate cheyyandi`), multi-turn loan eligibility (`40 lakhs` → `80,000`), complaint status (`CMP-BANK-1001`), OTP redaction in diagnostics | Real Spring + H2 (`MOCK_LOCAL_AI`) | **PASS** | Verified in `AiIntelligenceComprehensiveTests#testBankingEmiMultiTurnEligibilityComplaintStatusAndCreditScore`. |
| Banking: Code-mix (`Na account balance entha?`) & Hindi balance auth gate | Real Spring + H2 | **PASS** | Verified `BALANCE_AUTH_REQUIRED`, `requiresAuth=true`, zero balance leakage. |
| Real Estate: Telugu availability (`కూకట్పల్లిలో ఇళ్లు ఉన్నాయా?`), Hindi budget+BHK memory (`60 लाख से कम में 2BHK`), appointment status before & after Telugu phonetic `"టుడేస్ లో ప్లాన్ చేస్తాం"` | Real Spring + H2 | **PASS** | Verified `PROPERTY_AVAILABILITY` → `PROPERTY_SEARCH_RESULTS` → `APPOINTMENT_NOT_FOUND` → `SITE_VISIT_SCHEDULED` → `APPOINTMENT_STATUS` (`DATABASE_VERIFIED`). |
| Sarvam LLM client (`sarvam-105b-conversations`, `x-session-affinity`, HTTP `429` retry, HTTP `403` redacted) | Mock HTTP (`MockRestServiceServer`) | **PASS** | Verified `3/3` tests in `SarvamLlmClientServiceTest`. |
| Sarvam TTS client (`bulbul:v4-flash`, TE/HI/EN, long >2500-char chunking, HTTP `429`, HTTP `401` redacted) | Mock HTTP (`MockRestServiceServer`) | **PASS** | Verified `4/4` tests in `SarvamSpeechTtsClientTest`. |
| Auth, JWT 401/403, RBAC, DNC, consent, OTP blocking, webhook | Real Spring + H2 | **PASS** | Verified `6/6` tests in `VoiceAgentApplicationTests`. |
| Frontend production build (`npm run build`) | Vite Build | **PASS** | `vite v6.4.6`, `1655` modules transformed, `0` errors (`5.28s`). |
| Live Sarvam AI TTS (`bulbul:v4-flash`) | Live API | **PASS** | Confirmed real MP3/WAV audio from `https://api.sarvam.ai` (`kavitha_te_conversation`: `56,424`–`60,604` B MP3 / `163,244` B WAV; `ritu_hi_customer`: `50,573` B; `simran_en_customer`: `71,889` B). |
| Live Sarvam AI LLM with updated `allDatabaseProperties` + `currentDate` + Dev Diagnostics | Live API | **NOT TESTED (Restart pending)** | Stop running Java server (`Ctrl + C`), run `mvn clean package -DskipTests -o`, and restart with `SARVAM_API_KEY` set to activate all new code. |
| Live MySQL 8 persistence | Live DB | **BLOCKED** | Local `MYSQL_PASSWORD` not set in environment. |
| Human acoustic listening quality (TE / HI / EN) | Hardware | **NOT TESTED** | Must be listened to manually at `http://127.0.0.1:5173/simulator`. |

---

## 4. Remaining Limitations

- Local **live CIBIL/credit score** API is not connected (agent honestly classifies `CREDIT_SCORE_INFO` as `INFORMATION_UNAVAILABLE`).
- `MOCK_LOCAL_AI` fallback handles configured intents deterministically when `SARVAM_API_KEY` is unavailable; open-ended reasoning uses **`SARVAM_LLM` (`sarvam-105b-conversations`)**.
- Real PSTN calling remains intentionally disabled (`OUTGOING_ALLOW_REAL_CALLS=false`).

---

## 5. Response Simplicity & Question Relevance Upgrade (2026-12-29)

### Goal
Replace lengthy, multi-solution answers with **one simple, direct, phone-friendly answer** (1–3 short sentences, ~20–45 words for normal replies, max 1 follow-up question) across Banking and Real Estate in Telugu, English, Hindi, and mixed-language speech — while keeping Sarvam LLM primary, KB/DB grounding intact, and critical fraud/security warnings preserved.

### Changes Made
- **New post-generation formatter:** [VoiceResponseFormatter.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/VoiceResponseFormatter.java)
  - Applied after **both** Sarvam LLM and local fallback generation (never blindly truncates mid-sentence!).
  - Strips markdown/bullets/asterisks, repeated welcome intros (`"Welcome to ABC Bank/Properties"`, Telugu/Hindi equivalents), filler openers, trailing generic service-menu fluff, and extra stacked questions (max **1** follow-up `?`).
  - Splits cleanly across English, Telugu, and Hindi Devanagari danda (`।`) while preserving decimals, URLs (`cybercrime.gov.in`, `cms.rbi.org.in`), `sq.ft`, `p.a.`, and ticket IDs.
  - Protects critical warning sentences (`1930`, `cybercrime`, `OTP`/`PIN`/`CVV`/`password`, `block`/`బ్లాక్`/`ब्लॉक`, ticket IDs, auth gates, RERA/IFSC) so safety information is **never** dropped.
- **Tightened system prompts:**
  - [BankingAgentPrompt.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/banking/BankingAgentPrompt.java) — Direct Answer & Simplicity rule (1–3 short sentences, 1 sentence for simple factual queries, zero unnecessary alternatives, no question repetition, max 1 follow-up question).
  - [RealEstateAgentPrompt.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/realestate/RealEstateAgentPrompt.java) — same concise human property-advisor discipline.
- **Trimmed fallback replies & token cap:** [AIConversationService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/AIConversationService.java)
  - Wired `VoiceResponseFormatter` before persistence/return; added `wordCount` and `formattedForVoice: true` to `diagnostics`.
  - Lowered Sarvam LLM `max_tokens` ceiling to `320` (default `280`) and temperature default to `0.25`.
  - Shortened `BALANCE_AUTH_REQUIRED`, `GENERAL_BANKING_HELP`, `ASK_LOCATION` (price-specific wording like `"2BHK ధర ప్రాపర్టీని బట్టి మారుతుంది. మీరు ఏ ప్రాంతంలో వెతుకుతున్నారు?"`), `ASK_BUDGET`, `PROPERTY_AVAILABILITY`, and anti-repetition prompt.
- **Telugu lost-card variant bug caught & fixed:** [BankingKnowledgeService.java](file:///D:/project/backend/src/main/java/com/voiceagent/banking/BankingKnowledgeService.java#L313-L318)
  - Added `"కార్డు పోయింది"` / `"atm కార్డు పోయింది"` (vowel-ending Telugu spelling) to `CARD_BLOCK_LOST` and tightened EN/TE/HI lost-card replies.
- **New test suite:** [ResponseSimplicityTests.java](file:///D:/project/backend/src/test/java/com/voiceagent/ResponseSimplicityTests.java) (3 test methods covering formatter fluff stripping, safety warning preservation, Hindi `।` splitting, simple Banking EN/TE/HI/Tenglish, urgent fraud 1930, and Real Estate multi-turn conciseness).

### Actual Verification Results (After Simplicity Upgrade)

| Check | Status | Actual Result |
|---|---|---|
| Full backend Maven suite (`mvn test -o` with Mockito `-javaagent`) | **PASS** | **`22/22` tests passed, `0` failures, `0` errors** (`BUILD SUCCESS`, 40.7s) — `ResponseSimplicityTests` (3/3), `OpenEndedBankingAiTests` (3/3, **105/105** questions), `AiIntelligenceComprehensiveTests` (3/3), `SarvamLlmClientServiceTest` (3/3), `SarvamSpeechTtsClientTest` (4/4), `VoiceAgentApplicationTests` (6/6). |
| Frontend production build (`npm run build`) | **PASS** | `vite v6.4.6`, `1654` modules transformed, `0` errors (`5.99s`). |
| Live Sarvam LLM conciseness check | **NOT TESTED** | Local offline sandbox runs with `SARVAM_API_KEY=""`; live LLM output length/tone should be spot-checked after restarting the backend with `SARVAM_API_KEY`. |
| Deployment | **NOT PERFORMED** | Kept local per instructions; `OUTGOING_ALLOW_REAL_CALLS=false`. |


