# Open-Ended Banking AI Agent Report

**Project:** `D:\project` — Multilingual AI Voice Calling Platform (ABC Bank & ABC Properties)  
**Date:** 2026-12-29  
**Deployment / Calls Constraint:** Not deployed in this turn; `OUTGOING_ALLOW_REAL_CALLS=false` preserved.

---

## 1. Root Causes Identified

1. **Missing structured banking knowledge base:** Previously `AIConversationService.buildVerifiedLlmContext(...)` only supplied configured loans, 3 hardcoded branch strings, and `liveCreditScoreAvailable=false`. Topics such as savings/current/salary/BSBDA accounts, KYC, nominee, card blocking/PIN/limits, UPI/GPay/PhonePe, NEFT/RTGS/IMPS, failed-transaction refunds, gold/business loans, foreclosure, FD/RD/DICGC, cheque books, passbooks, standing instructions, RBI Ombudsman, and phishing had no grounded bank knowledge entries.
2. **Render deployment running in `MOCK_LOCAL_AI`:** Live probe of `GET /api/ai/voice/status` showed `sarvamLlmConfigured: false` and `sarvamConfigured: false` on Render because `SARVAM_API_KEY` had not yet been set in Render Environment Variables.
3. **Six real intent-precedence & matching bugs caught by the 105-question suite:**
   - **Substring false match on `"rate"`:** `"corporate salary account"` and `"generate a new ATM PIN"` matched `"rate"` and incorrectly returned **Home Loan**. Fixed with word-boundary regex `\\brate(s)?\\b|interest rate|వడ్డీ|ब्याज`.
   - **Urgent fraud hijacked by auth gate:** `"unauthorized fraud transaction"`, `"ఫ్రాడ్ లావాదేవీ"`, and `"अनधिकृत फ्रॉड ट्रांजैक्शन"` triggered `TRANSACTIONS_AUTH_REQUIRED` instead of urgent `FRAUD_REPORTING` (1930 helpline + HIGH-priority ticket). Fixed by elevating fraud detection to the very top of `handleBankingTurn(...)`.
   - **Greedy `"balance"` & `"transaction"` auth gates:** Zero-balance/BSBDA/minimum-balance questions triggered `BALANCE_AUTH_REQUIRED`, and failed UPI / international card transaction questions triggered `TRANSACTIONS_AUTH_REQUIRED`. Fixed with policy-question exemptions.
   - **Greedy `"loan"` matcher:** Gold loans, business loans (no DB product rows), foreclosure charges, loan documents, and Tenglish eligibility questions were hijacked into returning Home Loan. Fixed by falling through to KB when a specific loan type has no DB row or when the question is a loan sub-policy.
   - **Greedy `"complaint"` / `"issue"` matcher:** 30-day Ombudsman escalation questions and mobile banking app login troubleshooting registered unwanted tickets instead of answering RBI Ombudsman (`cms.rbi.org.in`) / digital banking guidance.
   - **Tenglish & KB ranking gaps:** Added `"nenu"` / `"cheyyadaniki"` to `LanguageDetectionService` and boosted specific action keywords for card blocking, card activation, PhonePe/no-PIN refunds, DICGC deposit insurance, ATM PIN generation, foreclosure charges, and Ombudsman escalation.
4. **Repetition on unmatched fallback turns:** Consecutive identical `MOCK_LOCAL_AI` fallback replies are now intercepted by an anti-repetition guard that asks a focused clarifying question.

---

## 2. Architecture Changes

### Backend (`D:\project\backend`)
- **Sarvam AI Chat API (re-verified against `docs.sarvam.ai`):**
  - Endpoint: `POST https://api.sarvam.ai/v2/chat/completions`
  - Model: `sarvam-105b-conversations` (32K context, real-time voice & code-mix tuned)
  - Auth: `api-subscription-key` header reusing `SARVAM_API_KEY` (never exposed to browser or logs)
  - `max_tokens` ceiling raised from `600` to `800` in [SarvamLlmClientService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/SarvamLlmClientService.java#L82) so Telugu/Hindi Unicode responses are not truncated.
- **New Banking Knowledge Base (table #20: `banking_knowledge_entries`):**
  - [BankingKnowledgeEntry.java](file:///D:/project/backend/src/main/java/com/voiceagent/entity/BankingKnowledgeEntry.java)
  - [BankingKnowledgeRepository.java](file:///D:/project/backend/src/main/java/com/voiceagent/repository/BankingKnowledgeRepository.java)
  - [BankingKnowledgeService.java](file:///D:/project/backend/src/main/java/com/voiceagent/banking/BankingKnowledgeService.java) — multilingual token/phrase scorer + admin CRUD + **37 idempotently seeded entries** across all 9 categories.
  - [schema.sql](file:///D:/project/database/schema.sql#L424-L445) — added `banking_knowledge_entries` DDL (20 normalized tables total).
  - [DataSeeder.java](file:///D:/project/backend/src/main/java/com/voiceagent/config/DataSeeder.java#L325-L327) — idempotently seeds all 37 entries on fresh and existing databases.
  - [ApiDtos.java](file:///D:/project/backend/src/main/java/com/voiceagent/dto/ApiDtos.java#L283-L295) — added `BankingKnowledgeRequest`.
  - [BankingController.java](file:///D:/project/backend/src/main/java/com/voiceagent/controller/BankingController.java#L102-L133) — added:
    - `GET /api/banking/knowledge?category=&q=`
    - `GET /api/banking/knowledge/categories`
    - `POST /api/banking/knowledge` (`@PreAuthorize("hasRole('ADMIN')")`)
    - `PUT /api/banking/knowledge/{id}` (`@PreAuthorize("hasRole('ADMIN')")`)
    - `DELETE /api/banking/knowledge/{id}` (`@PreAuthorize("hasRole('ADMIN')")`)
- **Open-Ended Prompt & Engine:**
  - [BankingAgentPrompt.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/banking/BankingAgentPrompt.java) — full open-ended banking support instructions, code-mix understanding, strict anti-hallucination, branch-confirmation labeling, urgent fraud/1930 protocol, anti-repetition, and domain isolation.
  - [AIConversationService.java](file:///D:/project/backend/src/main/java/com/voiceagent/ai/AIConversationService.java) — injects top 5 retrieved KB entries + last 16 messages + `turnCount` + verified DB results into Sarvam LLM context; classifies `KNOWLEDGE_BASE_VERIFIED`; adds `ACCOUNT_STATUS_VERIFIED`, `ACCOUNT_STATUS_AUTH_REQUIRED`, `LOAN_STATUS_UNAVAILABLE`, `FRAUD_REPORTING`, `GOLD`/`BUSINESS` loan filters; adds `retrievedKnowledgeTopics`, `knowledgeCount`, `requiresBranchConfirmation`, and `turnCount` to diagnostics; adds explicit `fallbackReason` when running `MOCK_LOCAL_AI` so fallback never pretends to be `SARVAM_LLM`.
  - [LanguageDetectionService.java](file:///D:/project/backend/src/main/java/com/voiceagent/voice/conversation/LanguageDetectionService.java) — expanded Telugu-English and Hindi-English banking transliteration hints.

### Frontend (`D:\project\frontend`)
- [BankingPage.jsx](file:///D:/project/frontend/src/pages/Banking/BankingPage.jsx) — added **Knowledge Base** tab with category filter (A–I), multilingual search bar, source & flag badges (`RBI_GUIDANCE`, `BANK_POLICY_CONFIG`, `DATABASE_PRODUCT_INFO`, `STANDARD_BANKING_PROCEDURE`, `Confirm at Branch`), and Admin **Add / Edit / Enable-Disable / Delete** controls.
- [CallSimulatorPage.jsx](file:///D:/project/frontend/src/pages/Calls/CallSimulatorPage.jsx#L511-L530) — added `KNOWLEDGE_BASE_VERIFIED` badge and `KB Sources` row inside the collapsible Dev AI Diagnostics panel.

---

## 3. Seeded Knowledge Base Coverage (37 Entries)

| Category | Count | Topics Covered |
|---|---:|---|
| `ACCOUNTS` | 9 | Savings, Current, Salary, Zero-Balance/BSBDA, Account Opening, Closure, KYC/Re-KYC, Nominee, Mobile/Address Update |
| `CARDS` | 6 | Debit/ATM Card, Credit Card, Block Lost/Stolen Card, Activate/Replace Card, PIN Generation (Green PIN), Limits & International Transactions |
| `DIGITAL_BANKING` | 4 | UPI/GPay/PhonePe, Failed/Pending/Refunds (T+1/T+5), NEFT vs RTGS vs IMPS, Internet & Mobile Banking |
| `LOANS` | 5 | Gold Loan, Business/MSME Loan, Vehicle & Education Loans, Repayment/Prepayment/Foreclosure, Required Documents |
| `CREDIT_SCORE` | 2 | CIBIL Overview & Live Check Limit, Improving Low Score & Annual Free Report |
| `DEPOSITS` | 3 | Fixed Deposit (FD) & Premature Withdrawal, Recurring Deposit (RD) & TDS, DICGC ₹5 Lakh Deposit Insurance |
| `TRANSACTIONS` | 2 | Bank Statements & Charges, Customer-Specific Account/Loan/EMI Status |
| `BANK_SERVICES` | 4 | Cheque Book/Passbook/SI, Branch/IFSC/MICR/Hours, Support & RBI Ombudsman, General Account & Eligibility Help |
| `SECURITY` | 2 | Urgent Fraud Reporting & 1930 Helpline, Phishing/Fake Calls/AnyDesk Safety |
| **Total** | **37** | **Zero invented ABC Bank fees/interest rates — unconfigured bank-specific terms are flagged `requiresBranchConfirmation=true`.** |

---

## 4. Test Results & Accuracy Evaluation

### Automated Verification

| Check | Status | Actual Result |
|---|---|---|
| Backend Maven Compile (89 main + 5 test files) | **PASS** | Compiled cleanly with `release 21` (JDK 26.0.1) |
| `OpenEndedBankingAiTests` — 105 diverse banking questions (EN, TE, HI, Tenglish, Hinglish across A–I) | **PASS** | **105/105** passed semantic relevance, anti-greeting, and honest-mode checks (improved from 78/105 on run 1 → 101/105 on run 2 → **105/105** on run 3) |
| `OpenEndedBankingAiTests` — KB Admin CRUD, RBAC (`ROLE_AGENT` → 403), live AI pickup, missing knowledge honesty | **PASS** | Dynamic `SRV_LOCKER_INFO` created by admin immediately returned `KB_SRV_LOCKER_INFO` (`KNOWLEDGE_BASE_VERIFIED`) |
| `OpenEndedBankingAiTests` — Anti-repetition, auth-gated account status, domain isolation | **PASS** | Consecutive identical fallback replies varied; unauthenticated status blocked; Banking refused Real Estate |
| `AiIntelligenceComprehensiveTests` | **PASS** | 3/3 passed (Banking + Real Estate regression check) |
| `SarvamLlmClientServiceTest` | **PASS** | 3/3 passed (mocked `RestClient`, guardrails, 429 retry, redacted errors) |
| `SarvamSpeechTtsClientTest` | **PASS** | 4/4 passed (Sarvam TTS preserved) |
| `VoiceAgentApplicationTests` | **PASS** | 6/6 passed (auth, customers, consent, DNC, OTP blocking, RE) |
| **Total Maven Suite** | **PASS** | **19/19 tests passed, 0 failures, 0 errors** (`BUILD SUCCESS`) |
| Frontend Production Build (`npm run build`) | **PASS** | `vite v6.4.6`, 1654 modules transformed, 0 errors (`5.49s`) |
| Live Sarvam LLM 105-question evaluation | **NOT TESTED** | Local sandbox has no outbound network; tests ran with `SARVAM_API_KEY=""` to test deterministic KB/guardrail layer honestly |
| Live MySQL 8 DDL apply (`banking_knowledge_entries`) | **BLOCKED** | `MYSQL_PASSWORD` not configured in environment (tested against H2 profile; DDL added to `database/schema.sql`) |
| Physical microphone / human listening audio quality | **NOT TESTED** | Not performed inside automated run |

### Sample Question Categories Verified (105 total in `OpenEndedBankingAiTests.java`)
- **A. Accounts (15):** savings, current, salary, zero-balance/BSBDA, min balance, opening, closure, re-KYC, nominee, mobile/address update, Telugu/Hindi/Tenglish queries (`"naa bank details telusukovacha?"`).
- **B. Cards (12):** debit card, credit card minimum due vs full payment, block lost debit/credit card (EN/TE/HI/Tenglish), activation/replacement, ATM Green PIN, international txns, contactless limits.
- **C. Digital Banking (12):** UPI/Google Pay, PhonePe no-PIN refunds, failed UPI T+1 reversal, NEFT/RTGS/IMPS comparison, RTGS ₹2L min, net banking password reset, app login help, TE/HI queries.
- **D. Loans (15):** home, personal, vehicle, education, gold, business/MSME, EMI calc, floating-rate foreclosure, documents, TE/HI/Tenglish eligibility queries.
- **E. Credit Score (8):** live CIBIL limit honesty, 700+/680+ criteria, improving low score, annual free report (EN/TE/HI).
- **F. Deposits (10):** FD premature withdrawal, auto-renewal, RD & TDS/15G, DICGC ₹5 lakh insurance (EN/TE/HI).
- **G. Transactions & Status (10):** auth-gated balance, transactions, account status, unavailable live loan tracking, e-statements/charges (EN/TE/HI/Tenglish).
- **H. Bank Services (13):** branches/IFSC, Saturday hours, MICR/SWIFT confirmation, cheque book, passbook/stop cheque, standing instructions, 30-day RBI Ombudsman (`cms.rbi.org.in`), ticket `CMP-BANK-1001` status (EN/TE/HI).
- **I. Security & Fraud (10):** urgent unauthorized fraud (`1930` + HIGH ticket, never blocked behind auth gate!), phishing SMS, fake AnyDesk call, OTP/PIN/CVV blocking (EN/TE/HI).

---

## 5. Remaining Limitations & Next Step for Live Open-Ended Quality

1. **Set `SARVAM_API_KEY` on Render / local runtime:** Truly unconstrained paraphrasing and unseen non-KB banking questions rely on `SARVAM_LLM` (`sarvam-105b-conversations`). Until `SARVAM_API_KEY` is configured in the running backend, the system honestly reports `MOCK_LOCAL_AI` (now grounded by the 37-entry KB, but still finite).
2. **Core banking integration:** Account balances, transactions, and account status use fictitious mock data; live loan application status and live CIBIL/credit score APIs are not connected and are transparently reported as unavailable.
3. **Branch-specific fees & policies:** Exact ABC Bank savings/FD/RD interest rates, MAB penalties, card annual fees, forex markups, MICR/SWIFT codes, and locker rents are deliberately NOT fabricated and are flagged `requiresBranchConfirmation=true` until admins enter official ABC Bank values in the new **Knowledge Base** tab.
4. **Java 26 test runner note:** In this Windows sandbox, running Mockito inline self-attach stalls under JDK 26; passing `-DargLine=-javaagent:<path-to-mockito-core-5.14.2.jar>` ran all 19 tests cleanly in `26.5s`.
5. **Not yet pushed/deployed:** Per your instruction, these changes remain local in `D:\project` until you decide to commit/push them.

