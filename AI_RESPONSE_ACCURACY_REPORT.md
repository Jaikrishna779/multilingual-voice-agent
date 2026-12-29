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
- Restart required for the running backend JAR to pick up the newly compiled classes.

