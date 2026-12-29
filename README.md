# Multilingual AI Voice Calling Agent (Local Development Project)

A modular, multi-business AI voice calling platform supporting **Banking (ABC Bank)** and **Real Estate (ABC Properties)** across **Telugu (`te-IN`)**, **English (`en-IN`)**, and **Hindi (`hi-IN`)**.

> **STRICTLY LOCAL DEVELOPMENT:** This project is NOT deployed, NOT published, and requires NO real phone numbers, NO paid telephony accounts, and NO cloud hosting to test locally.

---

## Architecture Overview

- **Backend (`backend/`)** — Java 21 / Spring Boot 3.4.3 / Spring Security (JWT) / Spring Data JPA / Hibernate / WebSocket (`/ws/voice`) / Maven
- **Frontend (`frontend/`)** — React 18 / Vite 6 / React Router / Axios / Responsive SaaS Admin Dashboard + **Local Voice Call Simulator**
- **Database (`database/`)** — Normalized MySQL 8 schema (19 tables, Workbench-compatible) + demo seed data (`schema.sql`, `seed.sql`), plus automatic H2 in-memory fallback profile (`-Dspring-boot.run.profiles=h2`)
- **AI & Voice Engine** — OpenAI API integration (`gpt-4o-mini`, Whisper STT, TTS) with clearly labelled `LOCAL_MOCK_AI` fallback when keys are blank, mid-call language switching (`te-IN` / `en-IN` / `hi-IN`), strictly separated Banking & Real Estate system prompts
- **Telephony Layer** — Provider-independent interface supporting:
  - `LocalSimulatorTelephonyAdapter` (built-in, ready immediately)
  - `TwilioTelephonyAdapter` (credentials required for live PSTN calls)
  - `ExotelTelephonyAdapter` (credentials required for live Indian PSTN calls)

---

## Demo Accounts (Seeded Automatically on Startup)

| Role | Username | Password | Access |
|------|----------|----------|--------|
| Admin | `admin` | `Admin@123` | Full access including sensitive mock banking accounts & transactions |
| Agent | `agent` | `Agent@123` | Standard dashboard, calls, customers, real estate, simulator (blocked from mock bank account lists) |

> Demo banking data is 100% fictitious. The AI agent **never** asks for OTP, ATM PIN, CVV, passwords, or full card numbers, and **refuses** balance/transaction disclosure until customer authentication is verified.

---

## Local Setup Instructions

### 1. Environment Variables
Copy `.env.example` to `.env` (never commit `.env`):
- Leave `OPENAI_API_KEY`, `TWILIO_*`, and `EXOTEL_*` blank to run in clearly labelled **mock / simulator mode**.
- Set `MYSQL_URL`, `MYSQL_USERNAME`, and `MYSQL_PASSWORD` to match your local MySQL 8 installation.

## Exact Windows PowerShell Local Run Instructions

### 1. Start MySQL 8 & Initialize Database
Start the MySQL 8.0 service (if not already running):
```powershell
Start-Service MySQL80
```
Open **MySQL Workbench 8.0** (or use `mysql.exe`) and execute:
1. `D:\project\database\schema.sql` — creates `voice_agent_db` with all 19 normalized tables.
2. `D:\project\database\seed.sql` — loads demo businesses, agents, customers, properties, loans, mock accounts/transactions, consents, and sample calls.

Using CLI:
```powershell
& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -u root -p -e "source D:/project/database/schema.sql; source D:/project/database/seed.sql;"
```
*(Spring Boot's `DataSeeder.java` also idempotently seeds `admin` / `Admin@123` and `agent` / `Agent@123` with BCrypt hashes on startup.)*

### 2. Start the Spring Boot Backend

*(Requires Apache Maven 3.9+ on PATH or run the pre-built JAR directly with JDK 21+.)*

**Option A — Pre-built JAR with zero-setup H2 in-memory database (fastest):**
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-26.0.1"
& "$env:JAVA_HOME\bin\java.exe" -jar D:\project\backend\target\multilingual-voice-agent-backend-1.0.0.jar --spring.profiles.active=h2
```

**Option B — Maven with MySQL 8 (`local` profile):**
```powershell
cd D:\project\backend
$env:MYSQL_PASSWORD = "your_mysql_root_password"
mvn spring-boot:run
```

**Option C — Maven with H2 fallback profile:**
```powershell
cd D:\project\backend
mvn spring-boot:run -Dspring-boot.run.profiles=h2
```

Backend runs at `http://localhost:8080` (health check: `http://localhost:8080/actuator/health`).

### 3. Run Automated Backend Tests
```powershell
cd D:\project\backend
mvn clean test
```
Latest verified result: **6/6 tests PASSED** (`BUILD SUCCESS`) — see [FINAL_VERIFICATION_REPORT.md](file:///D:/project/FINAL_VERIFICATION_REPORT.md).

### 4. Start the React + Vite Frontend
```powershell
cd D:\project\frontend
$env:PATH = "C:\Program Files\nodejs;$env:PATH"
npm install
npm run dev
```

### 5. Open, Log In & Test the Local Voice Simulator
1. Open `http://localhost:5173` in Chrome or Edge.
2. Log in with `admin` / `Admin@123` (or `agent` / `Agent@123` for restricted rep view).
3. Go to **Call Simulator** (`/simulator`):
   - Choose **ABC Bank** or **ABC Properties** and language (`en-IN`, `te-IN`, or `hi-IN`).
   - Click **Start Incoming** or **Start Outgoing**.
   - Click **Speak** (browser microphone) or use the text box / quick test buttons.
   - Try switching languages mid-call (e.g., Telugu → English → Hindi).
   - For Banking balance checks, test the auth gate first, test OTP warning blocking, then click **Simulate Bank Auth**.

### 6. Stop Backend and Frontend
Press `Ctrl + C` in each PowerShell window running the backend and frontend. If running the backend in the background:
```powershell
Get-Process -Name java -ErrorAction SilentlyContinue | Stop-Process -Force
```

---

## Key Features & Pages

1. **Dashboard Overview (`/`)** — Totals for calls, incoming/outgoing, answered/missed, active calls, customers, domain breakdown, language chart, recent calls.
2. **Local Voice Call Simulator (`/simulator`)** — Simulated incoming & outgoing calls, browser microphone (Web Speech API), text-to-speech playback (OpenAI TTS or browser speechSynthesis), mid-call language switching (`te-IN` / `en-IN` / `hi-IN`), quick test prompts, simulated banking auth button, silence testing, human transfer, and end call.
3. **AI Agents (`/agents`)** — Enable/disable and configure greetings, default language, and voice for Banking and Real Estate agents.
4. **Live Calls (`/calls/live`)** — Active call monitor with human escalation and call termination controls.
5. **Call History (`/calls/history`)** — Search, filter by domain/direction/language/status, and inspect full call transcripts.
6. **Outgoing Calls & Consent (`/calls/outgoing`)** — Outgoing call initiator with Do-Not-Call (DNC) enforcement, consent verification, daily limit check, and consent registry editor.
7. **Customers (`/customers`)** — Customer directory, creation form, category filtering, and lead status tracking.
8. **Banking (`/banking`)** — Loan products, FAQs, branch directory, complaint ticket registration, and `ROLE_ADMIN`-restricted mock accounts & transactions.
9. **Real Estate (`/real-estate`)** — Property listings search & add form (1BHK/2BHK/3BHK/Villa), customer leads, and site visit appointments.
10. **Settings (`/settings`)** — Safe API/provider status (never exposes secrets), telephony adapter capabilities, multilingual voice support notes, connection tests, and security audit logs.

---

## Notes on Multilingual Speech & Telephony Capabilities

- **Do not assume every provider supports Telugu voice natively:**
  - **Browser Simulator:** Text works in Telugu, English, and Hindi immediately. Actual browser microphone recognition and `speechSynthesis` voices depend on Chrome/Edge & installed Windows OS language packs.
  - **Twilio / Exotel:** Adapters are implemented for incoming webhooks, outgoing calls, status callbacks, and transfers. For reliable `te-IN` audio over PSTN, pair Twilio Media Streams or Exotel Voicebot/Stream applets over WebSocket (`/ws/voice`) with configured multilingual STT/TTS.
  - **Untested without credentials:** Live OpenAI API calls, live Twilio calls, and live Exotel calls cannot be executed until valid credentials are supplied in environment variables and `OUTGOING_ALLOW_REAL_CALLS=true` is explicitly set.

---

## Security Highlights
- Stateless JWT authentication (`Authorization: Bearer <token>`)
- BCrypt password hashing
- Role-based authorization (`ROLE_ADMIN` required for `/api/banking/accounts/mock` and `/api/banking/transactions/mock`)
- Strict domain isolation between `BankingAgentPrompt` and `RealEstateAgentPrompt`
- OTP / ATM PIN / CVV / password / card-number detection & refusal
- Outgoing call governance: consent check + DNC registry block + daily limit
- Audit logging in `audit_logs` table for sensitive operations
- `.env` excluded from secrets; API keys are never returned to the frontend

