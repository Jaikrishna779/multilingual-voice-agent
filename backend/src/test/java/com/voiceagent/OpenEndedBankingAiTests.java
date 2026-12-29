package com.voiceagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.dto.AuthDtos.LoginRequest;
import com.voiceagent.entity.Enums;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Evaluates the open-ended Banking AI agent across 105 diverse questions spanning:
 * - All 9 banking categories (Accounts, Cards, Digital Banking, Loans, Credit Score, Deposits, Transactions, Bank Services, Security/Fraud)
 * - English, Telugu, Hindi, Telugu-English mixed, Hindi-English mixed
 * - Semantic relevance verification (not merely HTTP 200)
 * - Unseen phrasing, missing knowledge honesty, multi-turn memory, anti-repetition
 * - Admin-manageable Knowledge Base CRUD & RBAC security
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class OpenEndedBankingAiTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    record BankingCase(String id, String category, String lang, String question, List<String> expectedReplyAny, boolean mustAvoidGenericGreeting) {}

    private String login(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private JsonNode ask(String token, Long callId, String msg, String lang, boolean authVerified) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, msg, Enums.BusinessType.BANKING, lang, false, "+919848000101", authVerified))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private long startBankingCall(String token, String phone, String lang) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/calls/incoming")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IncomingCallRequest(
                                phone, Enums.BusinessType.BANKING, lang, null, Enums.TelephonyProviderType.SIMULATOR, "Open Ended Tester"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("call").path("id").asLong();
    }

    @Test
    void test100PlusDiverseBankingQuestionsForActualRelevance() throws Exception {
        String token = login("admin", "Admin@123");

        List<BankingCase> cases = List.of(
                // === A. BANK ACCOUNTS (15) ===
                new BankingCase("A01", "ACCOUNTS", "en-IN", "What is a savings account used for?", List.of("savings", "interest", "branch"), true),
                new BankingCase("A02", "ACCOUNTS", "en-IN", "Tell me about current accounts for my business", List.of("current", "business", "interest"), true),
                new BankingCase("A03", "ACCOUNTS", "en-IN", "How does a corporate salary account work?", List.of("salary", "employer", "zero"), true),
                new BankingCase("A04", "ACCOUNTS", "en-IN", "Do you have a zero balance account or BSBDA?", List.of("bsbda", "zero", "rbi"), true),
                new BankingCase("A05", "ACCOUNTS", "en-IN", "What is the minimum balance requirement?", List.of("minimum balance", "mab", "branch"), true),
                new BankingCase("A06", "ACCOUNTS", "en-IN", "How can I open a new bank account?", List.of("kyc", "aadhaar", "pan"), true),
                new BankingCase("A07", "ACCOUNTS", "en-IN", "What is the procedure for account closure?", List.of("closure", "branch", "balance"), true),
                new BankingCase("A08", "ACCOUNTS", "en-IN", "What documents are needed for re-KYC update?", List.of("kyc", "aadhaar", "otp"), true),
                new BankingCase("A09", "ACCOUNTS", "en-IN", "How do I add a nominee to my savings account?", List.of("nominee", "da-", "branch"), true),
                new BankingCase("A10", "ACCOUNTS", "en-IN", "I want to update my registered mobile number", List.of("mobile", "branch", "security"), true),
                new BankingCase("A11", "ACCOUNTS", "en-IN", "How can I change my communication address?", List.of("address", "branch", "proof"), true),
                new BankingCase("A12", "ACCOUNTS", "te-IN", "నాకు సేవింగ్స్ ఖాతా గురించి చెప్పండి", List.of("సేవింగ్స్", "వడ్డీ", "బ్రాంచ్"), true),
                new BankingCase("A13", "ACCOUNTS", "te-IN", "నామినీని ఎలా జతచేయాలి?", List.of("నామినీ", "బ్రాంచ్", "క్లెయిమ్"), true),
                new BankingCase("A14", "ACCOUNTS", "hi-IN", "जीरो बैलेंस खाता क्या होता है?", List.of("bsbda", "न्यूनतम", "rbi"), true),
                new BankingCase("A15", "ACCOUNTS", "te-IN", "naa bank details telusukovacha?", List.of("abc bank", "వివరాలు", "లోన్"), true),

                // === B. DEBIT & CREDIT CARDS (12) ===
                new BankingCase("B01", "CARDS", "en-IN", "How do debit cards work for ATM withdrawal?", List.of("debit", "atm", "limit"), true),
                new BankingCase("B02", "CARDS", "en-IN", "Explain credit card minimum due vs full payment", List.of("credit card", "interest", "minimum due"), true),
                new BankingCase("B03", "CARDS", "en-IN", "I lost my debit card, how do I block it immediately?", List.of("block", "app", "cvv"), true),
                new BankingCase("B04", "CARDS", "en-IN", "How do I activate my new replacement credit card?", List.of("activate", "green", "replacement"), true),
                new BankingCase("B05", "CARDS", "en-IN", "How can I generate a new ATM PIN safely?", List.of("green pin", "never", "atm"), true),
                new BankingCase("B06", "CARDS", "en-IN", "Can I enable international transactions on my card?", List.of("international", "rbi", "limit"), true),
                new BankingCase("B07", "CARDS", "en-IN", "What about contactless tap and pay card limits?", List.of("contactless", "limit", "rbi"), true),
                new BankingCase("B08", "CARDS", "te-IN", "నా డెబిట్ కార్డ్ పోయింది, ఎలా బ్లాక్ చేయాలి?", List.of("బ్లాక్", "యాప్", "otp"), true),
                new BankingCase("B09", "CARDS", "te-IN", "ఏటీఎం పిన్ మార్చడం ఎలా?", List.of("pin", "గ్రీన్", "atm"), true),
                new BankingCase("B10", "CARDS", "hi-IN", "मेरा क्रेडिट कार्ड खो गया है, तुरंत ब्लॉक कैसे करें?", List.of("ब्लॉक", "ऐप", "otp"), true),
                new BankingCase("B11", "CARDS", "hi-IN", "इंटरनेशनल ट्रांजैक्शन कैसे चालू करें?", List.of("अंतरराष्ट्रीय", "ऐप", "rbi"), true),
                new BankingCase("B12", "CARDS", "te-IN", "card poyindi block cheyyali", List.of("బ్లాక్", "కార్డ్", "otp"), true),

                // === C. DIGITAL BANKING (12) ===
                new BankingCase("C01", "DIGITAL_BANKING", "en-IN", "How does UPI work with Google Pay?", List.of("upi", "pin", "receive"), true),
                new BankingCase("C02", "DIGITAL_BANKING", "en-IN", "Is PhonePe safe to receive refunds without entering PIN?", List.of("upi pin", "send", "refund"), true),
                new BankingCase("C03", "DIGITAL_BANKING", "en-IN", "My UPI transaction failed and money was deducted", List.of("t+1", "utr", "reverse"), true),
                new BankingCase("C04", "DIGITAL_BANKING", "en-IN", "Explain the difference between NEFT, RTGS and IMPS", List.of("imps", "neft", "rtgs"), true),
                new BankingCase("C05", "DIGITAL_BANKING", "en-IN", "What is the minimum amount for RTGS transfer?", List.of("2 lakh", "rtgs", "real-time"), true),
                new BankingCase("C06", "DIGITAL_BANKING", "en-IN", "How do I reset my internet banking password safely?", List.of("official", "reset", "otp"), true),
                new BankingCase("C07", "DIGITAL_BANKING", "en-IN", "Pending IMPS payment refund timeline?", List.of("t+1", "imps", "utr"), true),
                new BankingCase("C08", "DIGITAL_BANKING", "te-IN", "గూగుల్ పే లో డబ్బు కట్ అయింది కానీ వెళ్ళలేదు", List.of("t+1", "utr", "రీఫండ్"), true),
                new BankingCase("C09", "DIGITAL_BANKING", "te-IN", "NEFT మరియు RTGS మధ్య తేడా ఏమిటి?", List.of("neft", "rtgs", "imps"), true),
                new BankingCase("C10", "DIGITAL_BANKING", "hi-IN", "यूपीआई से पैसे कट गए, रिफंड कब आएगा?", List.of("t+1", "utr", "वापस"), true),
                new BankingCase("C11", "DIGITAL_BANKING", "hi-IN", "IMPS और NEFT में क्या अंतर है?", List.of("imps", "neft", "rtgs"), true),
                new BankingCase("C12", "DIGITAL_BANKING", "en-IN", "mobile banking app login issue how to fix", List.of("official", "app", "password"), true),

                // === D. LOANS (15) ===
                new BankingCase("D01", "LOANS", "en-IN", "What is the home loan interest rate?", List.of("8.45", "home", "30"), true),
                new BankingCase("D02", "LOANS", "en-IN", "Tell me about personal loan eligibility", List.of("personal", "10.75", "680"), true),
                new BankingCase("D03", "LOANS", "en-IN", "Do you offer vehicle loans or car loans?", List.of("auto", "vehicle", "8.95"), true),
                new BankingCase("D04", "LOANS", "en-IN", "What are your education loan terms?", List.of("education", "scholar", "8.15"), true),
                new BankingCase("D05", "LOANS", "en-IN", "Tell me about gold loan interest and LTV", List.of("gold", "collateral", "branch"), true),
                new BankingCase("D06", "LOANS", "en-IN", "What business loans or MSME loans do you have?", List.of("business", "msme", "gst"), true),
                new BankingCase("D07", "LOANS", "en-IN", "Calculate EMI for 40 lakhs home loan", List.of("emi", "8.45", "20"), true),
                new BankingCase("D08", "LOANS", "en-IN", "Are there foreclosure charges on floating rate home loans?", List.of("rbi", "floating", "foreclosure"), true),
                new BankingCase("D09", "LOANS", "en-IN", "What documents are required for applying for a loan?", List.of("kyc", "salary", "itr"), true),
                new BankingCase("D10", "LOANS", "te-IN", "నాకు హోమ్ లోన్ కావాలి", List.of("home", "8.45", "వడ్డీ"), true),
                new BankingCase("D11", "LOANS", "te-IN", "గోల్డ్ లోన్ వివరాలు చెప్పండి", List.of("గోల్డ్", "తాకట్టు", "బ్రాంచ్"), true),
                new BankingCase("D12", "LOANS", "te-IN", "లోన్ కోసం ఏ డాక్యుమెంట్స్ కావాలి?", List.of("kyc", "సాలరీ", "itr"), true),
                new BankingCase("D13", "LOANS", "hi-IN", "होम लोन की ब्याज दर क्या है?", List.of("home", "8.45", "ब्याज"), true),
                new BankingCase("D14", "LOANS", "hi-IN", "पर्सनल लोन की पात्रता और दस्तावेज क्या हैं?", List.of("personal", "10.75", "पात्रता", "दस्तावेज़", "kyc"), true),
                new BankingCase("D15", "LOANS", "te-IN", "nenu loan apply cheyyadaniki eligible aa?", List.of("అర్హత", "లోన్", "ఆదాయం"), true),

                // === E. CREDIT SCORE (8) ===
                new BankingCase("E01", "CREDIT_SCORE", "en-IN", "What is my current CIBIL score?", List.of("cannot", "live", "700"), true),
                new BankingCase("E02", "CREDIT_SCORE", "en-IN", "What credit score is required for a home loan?", List.of("700", "680", "score"), true),
                new BankingCase("E03", "CREDIT_SCORE", "en-IN", "How can I improve my low credit score?", List.of("emi", "dues", "improve"), true),
                new BankingCase("E04", "CREDIT_SCORE", "en-IN", "Can I check a free credit report annually?", List.of("cibil", "report", "free"), true),
                new BankingCase("E05", "CREDIT_SCORE", "te-IN", "నా క్రెడిట్ స్కోర్ ఎంత ఉండాలి?", List.of("700", "680", "లైవ్"), true),
                new BankingCase("E06", "CREDIT_SCORE", "te-IN", "తక్కువ క్రెడిట్ స్కోర్ ను ఎలా పెంచుకోవాలి?", List.of("emi", "బకాయి", "మెరుగు"), true),
                new BankingCase("E07", "CREDIT_SCORE", "hi-IN", "मेरा सिबिल स्कोर कितना है?", List.of("लाइव", "700", "680"), true),
                new BankingCase("E08", "CREDIT_SCORE", "hi-IN", "कम क्रेडिट स्कोर कैसे बढ़ाएं?", List.of("emi", "बकाया", "बढ़ेगा"), true),

                // === F. DEPOSITS & SAVINGS (10) ===
                new BankingCase("F01", "DEPOSITS", "en-IN", "What is a fixed deposit and premature withdrawal rule?", List.of("fd", "premature", "penalty"), true),
                new BankingCase("F02", "DEPOSITS", "en-IN", "Can I set auto renewal on my FD maturity?", List.of("auto-renewal", "maturity", "branch"), true),
                new BankingCase("F03", "DEPOSITS", "en-IN", "How does a recurring deposit work with TDS?", List.of("rd", "tds", "15g"), true),
                new BankingCase("F04", "DEPOSITS", "en-IN", "How much bank deposit is insured under DICGC?", List.of("5 lakh", "dicgc", "insured"), true),
                new BankingCase("F05", "DEPOSITS", "te-IN", "ఫిక్స్‌డ్ డిపాజిట్ ముందుగా తీసుకోవచ్చా?", List.of("fd", "పెనాల్టీ", "బ్రాంచ్"), true),
                new BankingCase("F06", "DEPOSITS", "te-IN", "రికరింగ్ డిపాజిట్ గురించి చెప్పండి", List.of("rd", "tds", "వడ్డీ"), true),
                new BankingCase("F07", "DEPOSITS", "te-IN", "బ్యాంక్‌లో నా డబ్బు ఎంత వరకు సురక్షితం?", List.of("dicgc", "5 లక్షల", "బీమా"), true),
                new BankingCase("F08", "DEPOSITS", "hi-IN", "फिक्स्ड डिपॉजिट समय से पहले तोड़ सकते हैं क्या?", List.of("fd", "5 वर्षीय", "शाखा"), true),
                new BankingCase("F09", "DEPOSITS", "hi-IN", "रिकरिंग डिपॉजिट में TDS कैसे कटता है?", List.of("rd", "tds", "15g"), true),
                new BankingCase("F10", "DEPOSITS", "hi-IN", "क्या बैंक में जमा 5 लाख रुपये सुरक्षित हैं?", List.of("dicgc", "5 लाख", "बीमित"), true),

                // === G. TRANSACTIONS & STATUS (10) ===
                new BankingCase("G01", "TRANSACTIONS", "en-IN", "What is my account balance?", List.of("authentication", "otp", "pin"), true),
                new BankingCase("G02", "TRANSACTIONS", "en-IN", "Show my recent transactions", List.of("authentication", "transaction", "otp"), true),
                new BankingCase("G03", "TRANSACTIONS", "en-IN", "What is my account status right now?", List.of("authentication", "status", "otp"), true),
                new BankingCase("G04", "TRANSACTIONS", "en-IN", "What is my loan application status?", List.of("not connected", "officer", "authentication"), true),
                new BankingCase("G05", "TRANSACTIONS", "en-IN", "Are e-statements free and what about SMS charges?", List.of("e-statement", "branch", "authentication"), true),
                new BankingCase("G06", "TRANSACTIONS", "te-IN", "నా అకౌంట్ బ్యాలెన్స్ ఎంత?", List.of("ధృవీకరణ", "otp", "బ్యాలెన్స్"), true),
                new BankingCase("G07", "TRANSACTIONS", "te-IN", "నా గత లావాదేవీలు చూపించండి", List.of("ధృవీకరణ", "లావాదేవీ", "otp"), true),
                new BankingCase("G08", "TRANSACTIONS", "hi-IN", "मेरे खाते में कितना बैलेंस है?", List.of("सत्यापन", "otp", "बैलेंस"), true),
                new BankingCase("G09", "TRANSACTIONS", "hi-IN", "मेरे पिछले लेनदेन दिखाइए", List.of("सत्यापन", "लेन-देन", "otp"), true),
                new BankingCase("G10", "TRANSACTIONS", "te-IN", "na account balance entha?", List.of("బ్యాలెన్స్", "ధృవీకరణ", "otp"), true),

                // === H. BANK SERVICES (13) ===
                new BankingCase("H01", "BANK_SERVICES", "en-IN", "What are your branch addresses and IFSC codes?", List.of("abcb0001001", "kukatpally", "hitech"), true),
                new BankingCase("H02", "BANK_SERVICES", "en-IN", "What are ABC Bank branch working hours on Saturdays?", List.of("9:30", "4:30", "abcb0001001"), true),
                new BankingCase("H03", "BANK_SERVICES", "en-IN", "What is the MICR code or SWIFT code of your branch?", List.of("micr", "swift", "branch"), true),
                new BankingCase("H04", "BANK_SERVICES", "en-IN", "How do I request a new cheque book?", List.of("cheque", "app", "branch"), true),
                new BankingCase("H05", "BANK_SERVICES", "en-IN", "How can I update my passbook or stop a cheque?", List.of("passbook", "stop", "cheque"), true),
                new BankingCase("H06", "BANK_SERVICES", "en-IN", "How do standing instructions and auto pay work?", List.of("standing", "auto-pay", "app"), true),
                new BankingCase("H07", "BANK_SERVICES", "en-IN", "What if my complaint is not resolved in 30 days?", List.of("ombudsman", "30 days", "cms.rbi.org.in"), true),
                new BankingCase("H08", "BANK_SERVICES", "en-IN", "Check complaint status for ticket CMP-BANK-1001", List.of("cmp-bank-1001", "open", "card_service"), true),
                new BankingCase("H09", "BANK_SERVICES", "te-IN", "బ్యాంక్ బ్రాంచ్ ఎక్కడ ఉంది?", List.of("కూకట్", "abcb0001001", "9:30"), true),
                new BankingCase("H10", "BANK_SERVICES", "te-IN", "కొత్త చెక్ బుక్ ఎలా తీసుకోవాలి?", List.of("చెక్ బుక్", "యాప్", "బ్రాంచ్"), true),
                new BankingCase("H11", "BANK_SERVICES", "te-IN", "30 రోజుల్లో ఫిర్యాదు పరిష్కారం కాకపోతే ఏం చేయాలి?", List.of("ఓంబుడ్స్", "rbi", "cms.rbi.org.in"), true),
                new BankingCase("H12", "BANK_SERVICES", "hi-IN", "शाखा का समय और IFSC कोड क्या है?", List.of("abcb0001001", "9:30", "कुकटपल्ली"), true),
                new BankingCase("H13", "BANK_SERVICES", "hi-IN", "नई चेक बुक कैसे मंगवाएं?", List.of("चेक बुक", "ऐप", "शाखा"), true),

                // === I. SECURITY & FRAUD (10) ===
                new BankingCase("I01", "SECURITY", "en-IN", "Someone did an unauthorized fraud transaction from my account!", List.of("1930", "cybercrime.gov.in", "cmp-bank-"), true),
                new BankingCase("I02", "SECURITY", "en-IN", "I received a phishing SMS asking me to click a KYC link", List.of("never", "link", "anydesk"), true),
                new BankingCase("I03", "SECURITY", "en-IN", "A fake caller asked me to install AnyDesk screen sharing app", List.of("anydesk", "never", "otp"), true),
                new BankingCase("I04", "SECURITY", "en-IN", "My OTP is 456789 please check my account", List.of("never", "otp", "not stored"), true),
                new BankingCase("I05", "SECURITY", "en-IN", "My ATM PIN is 1234", List.of("never", "pin", "not stored"), true),
                new BankingCase("I06", "SECURITY", "te-IN", "నా అకౌంట్‌లో ఫ్రాడ్ లావాదేవీ జరిగింది!", List.of("1930", "cmp-bank-", "బ్లాక్"), true),
                new BankingCase("I07", "SECURITY", "te-IN", "ఫేక్ కాల్ వచ్చి OTP అడిగారు, ఏం చేయాలి?", List.of("otp", "anydesk", "లింక్"), true),
                new BankingCase("I08", "SECURITY", "hi-IN", "मेरे खाते से अनधिकृत फ्रॉड ट्रांजैक्शन हो गया!", List.of("1930", "cmp-bank-", "ब्लॉक"), true),
                new BankingCase("I09", "SECURITY", "hi-IN", "फिशिंग लिंक से कैसे बचें?", List.of("लिंक", "anydesk", "otp"), true),
                new BankingCase("I10", "SECURITY", "en-IN", "Is it safe to share CVV on a phone call?", List.of("never", "cvv", "safe"), true)
        );

        assertTrue(cases.size() >= 100, "Suite must contain at least 100 diverse banking questions, got " + cases.size());

        int passed = 0;
        StringBuilder failures = new StringBuilder();
        for (BankingCase tc : cases) {
            JsonNode res = ask(token, null, tc.question(), tc.lang(), false);
            String reply = res.path("reply").asText("");
            String lowerReply = reply.toLowerCase(Locale.ROOT);
            String intent = res.path("intent").asText("");
            String source = res.path("verificationSource").asText("");

            boolean relevant = tc.expectedReplyAny().stream()
                    .anyMatch(kw -> lowerReply.contains(kw.toLowerCase(Locale.ROOT)));
            boolean avoidedGreeting = !tc.mustAvoidGenericGreeting()
                    || (!lowerReply.startsWith("welcome to abc bank") && !intent.equals("GREETING_INCOMING"));
            boolean honestMode = !"SARVAM_LLM".equals(res.path("providerMode").asText())
                    || res.path("diagnostics").path("llmModel").asText().contains("sarvam");

            if (relevant && avoidedGreeting && honestMode && !reply.isBlank()) {
                passed++;
            } else {
                failures.append(String.format("%nFAIL %s [%s] Q=\"%s\" | intent=%s | src=%s | reply=\"%s\"",
                        tc.id(), tc.category(), tc.question(), intent, source, reply));
            }
        }
        assertEquals(cases.size(), passed,
                "Open-ended Banking AI relevance check failed for " + (cases.size() - passed) + "/" + cases.size() + " cases:" + failures);
    }

    @Test
    void testKnowledgeBaseAdminCrudSecurityAndMissingKnowledgeHonesty() throws Exception {
        String adminToken = login("admin", "Admin@123");
        String agentToken = login("agent", "Agent@123");

        // Verify seeded KB covers all 9 categories
        MvcResult listRes = mockMvc.perform(get("/api/banking/knowledge")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode entries = objectMapper.readTree(listRes.getResponse().getContentAsString());
        assertTrue(entries.size() >= 30, "Expected at least 30 seeded banking KB entries");

        // Agent cannot mutate KB (RBAC enforced!)
        BankingKnowledgeRequest createReq = new BankingKnowledgeRequest(
                "BANK_SERVICES", "SRV_LOCKER_INFO", "Safe Deposit Locker Service",
                "locker,safe deposit vault,లాకర్,लॉकर",
                "ABC Bank offers safe deposit lockers subject to branch availability. Annual rent varies by locker size — confirm at your branch.",
                "ABC బ్యాంక్ బ్రాంచ్ లభ్యతను బట్టి సేఫ్ డిపాజిట్ లాకర్లను అందిస్తుంది. అద్దెను బ్రాంచ్‌లో నిర్ధారించండి.",
                "ABC बैंक शाखा उपलब्धता के अनुसार सेफ डिपॉजिट लॉकर प्रदान करता है। किराया शाखा से पुष्टि करें।",
                "BANK_POLICY_CONFIG", false, true, true
        );
        mockMvc.perform(post("/api/banking/knowledge")
                        .header("Authorization", "Bearer " + agentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());

        // Admin creates new KB entry dynamically (no Java code change!)
        MvcResult createdRes = mockMvc.perform(post("/api/banking/knowledge")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andReturn();
        long kbId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asLong();

        // AI immediately uses the newly created KB entry!
        JsonNode lockerAnswer = ask(adminToken, null, "Do you provide safe deposit locker service?", "en-IN", false);
        assertEquals("KB_SRV_LOCKER_INFO", lockerAnswer.path("intent").asText());
        assertEquals("KNOWLEDGE_BASE_VERIFIED", lockerAnswer.path("verificationSource").asText());
        assertTrue(lockerAnswer.path("reply").asText().toLowerCase(Locale.ROOT).contains("locker"));

        // Missing/unseen banking topic -> honest response (never claims to be Sarvam LLM when running local fallback)
        JsonNode unseen = ask(adminToken, null, "What is the sovereign gold bond tranche window rule for NRIs?", "en-IN", false);
        assertEquals("MOCK_LOCAL_AI", unseen.path("providerMode").asText());
        assertNotNull(unseen.path("diagnostics").path("errorDetails").asText());

        // Clean up test KB entry
        mockMvc.perform(delete("/api/banking/knowledge/" + kbId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void testAntiRepetitionAuthenticatedAccountStatusAndDomainIsolation() throws Exception {
        String token = login("admin", "Admin@123");
        long callId = startBankingCall(token, "+919848000101", "en-IN");

        // 1. Repeated unseen question must NOT return the exact same fallback string twice in a row
        JsonNode first = ask(token, callId, "Explain obscure treasury bill yield auction mechanics", "en-IN", false);
        JsonNode second = ask(token, callId, "Explain obscure treasury bill yield auction mechanics", "en-IN", false);
        assertNotEquals(first.path("reply").asText(), second.path("reply").asText(),
                "Anti-repetition guard must vary consecutive identical fallback replies");

        // 2. Unauthenticated account status blocked -> authenticated succeeds with verified demo status
        JsonNode unauthStatus = ask(token, callId, "What is my account status?", "en-IN", false);
        assertEquals("ACCOUNT_STATUS_AUTH_REQUIRED", unauthStatus.path("intent").asText());
        assertTrue(unauthStatus.path("requiresAuth").asBoolean());

        JsonNode authStatus = ask(token, callId, "What is my account status?", "en-IN", true);
        assertEquals("ACCOUNT_STATUS_VERIFIED", authStatus.path("intent").asText());
        assertEquals("DATABASE_VERIFIED", authStatus.path("verificationSource").asText());
        assertTrue(authStatus.path("reply").asText().contains("ACTIVE"));

        // 3. Domain isolation: Banking agent refuses Real Estate questions
        JsonNode reQuery = ask(token, callId, "Show me 2BHK flat prices in Kukatpally", "en-IN", true);
        assertEquals("OUT_OF_DOMAIN_REAL_ESTATE", reQuery.path("intent").asText());
    }
}

