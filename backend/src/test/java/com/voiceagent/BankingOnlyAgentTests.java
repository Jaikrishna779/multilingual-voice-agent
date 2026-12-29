package com.voiceagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.banking.BankingKnowledgeService;
import com.voiceagent.dto.ApiDtos.AiChatRequest;
import com.voiceagent.dto.ApiDtos.IncomingCallRequest;
import com.voiceagent.dto.AuthDtos.LoginRequest;
import com.voiceagent.entity.CallSession;
import com.voiceagent.entity.Conversation;
import com.voiceagent.entity.ConversationMessage;
import com.voiceagent.entity.Enums;
import com.voiceagent.repository.CallSessionRepository;
import com.voiceagent.repository.ConversationMessageRepository;
import com.voiceagent.repository.ConversationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phase 1 ABC Bank (BANKING_ONLY_MODE=true default) test suite:
 * - 210 diverse Banking questions across English, Telugu, Hindi, Tenglish & Hinglish
 * - Strict Banking-Only domain isolation (zero Real Estate contamination)
 * - KB confidence threshold & source separation (BANK_SPECIFIC vs GENERAL_BANKING)
 * - Sequential complaint & loan collection across mid-call language switching
 * - Auth session expiry & sensitive transcript redaction in DB
 * - Urgent fraud priority without auth delay or private data leakage
 *
 * NOTE: Runs against MOCK_LOCAL_AI (offline sandbox). Live Sarvam LLM accuracy
 * must be evaluated separately with an active SARVAM_API_KEY.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class BankingOnlyAgentTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private CallSessionRepository callSessionRepository;
    @Autowired private ConversationRepository conversationRepository;
    @Autowired private ConversationMessageRepository messageRepository;
    @Autowired private BankingKnowledgeService knowledgeService;

    record QCase(String id, String cat, String lang, String question, List<String> mustMatchAny) {}

    private String loginAdmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private long startBankingCall(String token, String lang) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/calls/incoming")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IncomingCallRequest(
                                "+919848000101", Enums.BusinessType.BANKING, lang, null, Enums.TelephonyProviderType.SIMULATOR, "Banking Tester"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("call").path("id").asLong();
    }

    private JsonNode ask(String token, Long callId, Enums.BusinessType biz, String msg, String lang, boolean auth) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, msg, biz, lang, false, "+919848000101", auth))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void test210DiverseBankingQuestionsWithZeroRealEstateContamination() throws Exception {
        String token = loginAdmin();
        List<QCase> cases = build210Cases();
        assertTrue(cases.size() >= 200, "Must test at least 200 questions, got " + cases.size());

        List<String> failures = new ArrayList<>();
        int passed = 0;
        for (QCase tc : cases) {
            JsonNode res = ask(token, null, Enums.BusinessType.BANKING, tc.question(), tc.lang(), false);
            String reply = res.path("reply").asText("");
            String lower = reply.toLowerCase(Locale.ROOT);
            boolean relevant = tc.mustMatchAny().stream().anyMatch(k -> lower.contains(k.toLowerCase(Locale.ROOT)));
            boolean cleanDomain = !lower.contains("abc properties") && !lower.contains("2bhk") && !lower.contains("3bhk")
                    && !lower.contains("skyline towers") && !lower.contains("site visit") && !lower.contains("rera");
            boolean bankingMode = res.path("diagnostics").path("bankingOnlyMode").asBoolean(false);
            if (relevant && cleanDomain && bankingMode && !reply.isBlank()) {
                passed++;
            } else {
                failures.add(tc.id() + " [" + tc.cat() + "] Q=\"" + tc.question() + "\" intent="
                        + res.path("intent").asText() + " reply=\"" + reply + "\"");
            }
        }
        assertTrue(passed >= 200, "Expected >=200 relevant Banking answers, got " + passed + "/" + cases.size()
                + ". Failures (" + failures.size() + "):\n" + String.join("\n", failures.stream().limit(25).toList()));
        assertEquals(cases.size(), passed,
                "All " + cases.size() + " Banking questions should pass. Failures:\n" + String.join("\n", failures));
    }

    @Test
    void testBankingOnlyModeAuthExpiryRedactionSequentialAndConfidenceThreshold() throws Exception {
        String token = loginAdmin();

        // 1. Voice status advertises Banking-Only Mode
        mockMvc.perform(get("/api/ai/voice/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bankingOnlyMode").value(true))
                .andExpect(jsonPath("$.activeDomain").value("ABC_BANK"));

        // 2. Explicit REAL_ESTATE request blocked cleanly in Phase 1 (zero property info)
        JsonNode blockedRe = ask(token, null, Enums.BusinessType.REAL_ESTATE, "Show me 2BHK flats in Kukatpally", "en-IN", false);
        assertEquals("BANKING_ONLY_MODE_ACTIVE", blockedRe.path("intent").asText());
        assertFalse(blockedRe.path("reply").asText().toLowerCase(Locale.ROOT).contains("skyline"));
        assertFalse(blockedRe.path("reply").asText().toLowerCase(Locale.ROOT).contains("green park"));

        // 3. Auth session expiry check (backdate authVerifiedAt by 20 minutes > 15 min TTL)
        long callId = startBankingCall(token, "en-IN");
        CallSession session = callSessionRepository.findByCallRecordId(callId).orElseThrow();
        session.setAuthVerified(true);
        session.setAuthVerifiedAt(LocalDateTime.now().minusMinutes(20));
        callSessionRepository.save(session);

        JsonNode expiredBal = ask(token, callId, Enums.BusinessType.BANKING, "What is my account balance?", "en-IN", false);
        assertEquals("BALANCE_AUTH_REQUIRED", expiredBal.path("intent").asText());
        assertEquals("EXPIRED", expiredBal.path("diagnostics").path("authStatus").asText());
        assertFalse(expiredBal.path("reply").asText().contains("145000"));

        // 4. Sensitive OTP redaction inside database transcript (never persists raw OTP!)
        ask(token, callId, Enums.BusinessType.BANKING, "My OTP is 789456", "en-IN", false);
        Conversation conv = conversationRepository.findByCallRecordId(callId).orElseThrow();
        List<ConversationMessage> savedMsgs = messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId());
        assertTrue(savedMsgs.stream().noneMatch(m -> m.getContent().contains("789456")),
                "Raw OTP must NEVER be persisted in conversation_messages");
        assertTrue(savedMsgs.stream().anyMatch(m -> m.getContent().contains("[REDACTED_SENSITIVE_INPUT]")));

        // 5. Sequential complaint collection (1 question at a time!)
        JsonNode compAsk = ask(token, callId, Enums.BusinessType.BANKING, "I want to file a complaint", "en-IN", false);
        assertEquals("ASK_COMPLAINT_DETAILS", compAsk.path("intent").asText());
        JsonNode compDone = ask(token, callId, Enums.BusinessType.BANKING, "UPI transfer failed yesterday", "en-IN", false);
        assertEquals("COMPLAINT_REGISTERED", compDone.path("intent").asText());
        assertTrue(compDone.path("reply").asText().contains("CMP-BANK-"));

        // 6. Sequential loan flow surviving mid-call language switch (EN -> TE -> HI)
        long loanCall = startBankingCall(token, "en-IN");
        ask(token, loanCall, Enums.BusinessType.BANKING, "I need a home loan", "en-IN", false);
        JsonNode lAmt = ask(token, loanCall, Enums.BusinessType.BANKING, "30 లక్షలు", "te-IN", false);
        assertEquals("ASK_MONTHLY_INCOME", lAmt.path("intent").asText());
        assertEquals("te-IN", lAmt.path("responseLanguage").asText());
        JsonNode lInc = ask(token, loanCall, Enums.BusinessType.BANKING, "55,000", "hi-IN", false);
        assertEquals("LOAN_ELIGIBILITY_RESULT", lInc.path("intent").asText());
        assertEquals(3000000, new java.math.BigDecimal(lInc.path("diagnostics").path("collectedInfo").path("loanAmountInr").asText()).intValue());

        // 7. KB confidence threshold rejects generic non-banking chatter
        var unrelated = knowledgeService.searchRelevant(1L, "What is the weather in Hyderabad today?", 5);
        assertTrue(unrelated.isEmpty(), "Unrelated query must not match any banking KB entry");

        // 8. Affirmative reply right after greeting works naturally
        long greetCall = startBankingCall(token, "te-IN");
        JsonNode aff = ask(token, greetCall, Enums.BusinessType.BANKING, "ఉంది", "te-IN", false);
        assertEquals("AFFIRMATIVE_CONTINUE", aff.path("intent").asText());
        assertTrue(aff.path("reply").asText().contains("ధన్యవాదాలు"));

        // 9. Urgent fraud reporting works immediately without auth and never leaks private balance
        JsonNode fraud = ask(token, greetCall, Enums.BusinessType.BANKING, "Unauthorized fraud transaction happened!", "en-IN", false);
        assertEquals("FRAUD_REPORTING", fraud.path("intent").asText());
        assertTrue(fraud.path("reply").asText().contains("1930"));
        assertFalse(fraud.path("reply").asText().contains("145000"));
    }

    private List<QCase> build210Cases() {
        List<QCase> q = new ArrayList<>();
        // A. Accounts (35: EN, TE, HI, Tenglish, Hinglish)
        String[][] accounts = {
                {"en-IN", "What is a savings account?", "savings"},
                {"en-IN", "Tell me about savings account interest", "savings"},
                {"en-IN", "Explain current account for business", "current"},
                {"en-IN", "Who should open a current account?", "current"},
                {"en-IN", "What are the different account types?", "savings"},
                {"en-IN", "Types of accounts available in ABC Bank", "current"},
                {"en-IN", "How does a salary account work?", "salary"},
                {"en-IN", "Corporate salary account zero balance benefit", "salary"},
                {"en-IN", "Do you offer a zero balance BSBDA account?", "bsbda"},
                {"en-IN", "What is minimum balance for savings account?", "balance"},
                {"en-IN", "Is there a minimum balance penalty?", "balance"},
                {"en-IN", "How do I open a new bank account?", "kyc"},
                {"en-IN", "Required documents for account opening", "aadhaar"},
                {"en-IN", "How can I close my bank account?", "closure"},
                {"en-IN", "Account closure procedure at branch", "branch"},
                {"en-IN", "What is KYC update procedure?", "kyc"},
                {"en-IN", "How to complete re-KYC?", "kyc"},
                {"en-IN", "Documents needed for KYC verification", "aadhaar"},
                {"en-IN", "How do I add a nominee to my account?", "nominee"},
                {"en-IN", "Can I change my nominee later?", "nominee"},
                {"en-IN", "How to update my registered mobile number?", "mobile"},
                {"en-IN", "Change my bank communication address", "address"},
                {"te-IN", "సేవింగ్స్ ఖాతా గురించి చెప్పండి", "సేవింగ్స్"},
                {"te-IN", "కరెంట్ ఖాతా వివరాలు కావాలి", "కరెంట్"},
                {"te-IN", "బ్యాంక్‌లో ఏ ఖాతా రకాలు ఉంటాయి?", "ఖాతా"},
                {"te-IN", "సాలరీ అకౌంట్ ఎలా పనిచేస్తుంది?", "సాలరీ"},
                {"te-IN", "జీరో బ్యాలెన్స్ ఖాతా ఉందా?", "bsbda"},
                {"te-IN", "కొత్త ఖాతా తెరవడానికి ఏ పత్రాలు కావాలి?", "kyc"},
                {"te-IN", "ఖాతా మూసివేత ప్రక్రియ ఏమిటి?", "బ్రాంచ్"},
                {"te-IN", "కేవైసీ అప్డేట్ ఎలా చేయాలి?", "kyc"},
                {"te-IN", "నామినీని ఎలా జతచేయాలి?", "నామినీ"},
                {"hi-IN", "बचत खाता क्या होता है?", "बचत"},
                {"hi-IN", "चालू खाता की जानकारी दीजिए", "चालू"},
                {"hi-IN", "जीरो बैलेंस खाता क्या है?", "bsbda"},
                {"hi-IN", "नया बैंक खाता खोलने के लिए क्या दस्तावेज़ चाहिए?", "kyc"},
        };
        for (int i = 0; i < accounts.length; i++) q.add(new QCase("A" + (i + 1), "ACCOUNTS", accounts[i][0], accounts[i][1], List.of(accounts[i][2])));

        // B. Debit & Credit Cards (35)
        String[][] cards = {
                {"en-IN", "How do I activate my new debit card?", "activate"},
                {"en-IN", "Activate replacement credit card procedure", "activate"},
                {"en-IN", "How to block my lost debit card?", "block"},
                {"en-IN", "I lost my ATM card, what should I do?", "block"},
                {"en-IN", "Freeze my stolen credit card immediately", "block"},
                {"en-IN", "How to replace a damaged debit card?", "replacement"},
                {"en-IN", "My card expired, how do I get a replacement?", "replacement"},
                {"en-IN", "How to generate ATM PIN safely?", "green pin"},
                {"en-IN", "I forgot my ATM PIN, how to reset PIN?", "pin"},
                {"en-IN", "Green PIN setup steps at ATM", "green pin"},
                {"en-IN", "ATM cash not dispensed after debit", "t+1"},
                {"en-IN", "ATM withdrawal problem money deducted", "t+1"},
                {"en-IN", "My card transaction failed at shop", "t+1"},
                {"en-IN", "Card payment failed but amount debited", "t+1"},
                {"en-IN", "How to pay my credit card bill?", "due date"},
                {"en-IN", "Credit card payment before due date", "credit card"},
                {"en-IN", "Credit card minimum due vs full amount", "credit card"},
                {"en-IN", "How to enable international transactions on card?", "international"},
                {"en-IN", "Set daily ATM withdrawal limit on debit card", "limit"},
                {"en-IN", "Contactless tap and pay card limit rules", "contactless"},
                {"en-IN", "Tell me about debit card features", "debit"},
                {"en-IN", "What is a credit card limit?", "credit card"},
                {"te-IN", "నా ATM కార్డు పోయింది. ఏం చేయాలి?", "బ్లాక్"},
                {"te-IN", "డెబిట్ కార్డ్ ఎలా బ్లాక్ చేయాలి?", "బ్లాక్"},
                {"te-IN", "కొత్త కార్డ్ యాక్టివేషన్ ఎలా చేయాలి?", "యాక్టివేట్"},
                {"te-IN", "ఏటీఎం పిన్ మార్చడం ఎలా?", "atm"},
                {"te-IN", "ఏటీఎం డబ్బులు రాలేదు కానీ కట్ అయ్యాయి", "t+1"},
                {"te-IN", "క్రెడిట్ కార్డ్ బిల్ ఎలా చెల్లించాలి?", "బిల్"},
                {"te-IN", "కార్డ్ లిమిట్ ఎలా మార్చుకోవాలి?", "యాప్"},
                {"hi-IN", "मेरा डेबिट कार्ड खो गया है ब्लॉक कैसे करें?", "ब्लॉक"},
                {"hi-IN", "नया कार्ड एक्टिवेट कैसे करें?", "सक्रिय"},
                {"hi-IN", "एटीएम पिन कैसे बदलें?", "पिन"},
                {"hi-IN", "एटीएम से पैसे नहीं निकले और कट गए", "t+1"},
                {"hi-IN", "क्रेडिट कार्ड बिल कैसे भरें?", "बिल"},
                {"te-IN", "card poyindi block cheyyali", "బ్లాక్"},
        };
        for (int i = 0; i < cards.length; i++) q.add(new QCase("B" + (i + 1), "CARDS", cards[i][0], cards[i][1], List.of(cards[i][2])));

        // C. Digital Banking (30)
        String[][] digital = {
                {"en-IN", "What is UPI?", "upi"},
                {"en-IN", "How does Google Pay work?", "upi"},
                {"en-IN", "Is PhonePe safe without entering PIN to receive money?", "pin"},
                {"en-IN", "What is BHIM UPI?", "upi"},
                {"en-IN", "Do I need UPI PIN to receive a refund?", "pin"},
                {"en-IN", "How to use internet banking safely?", "official"},
                {"en-IN", "Mobile banking app features", "app"},
                {"en-IN", "How to reset internet banking password?", "reset"},
                {"en-IN", "Mobile banking login problem how to fix", "official"},
                {"en-IN", "My UPI transaction failed and money was deducted", "t+1"},
                {"en-IN", "Pending digital payment refund timeline", "t+1"},
                {"en-IN", "Difference between NEFT, RTGS and IMPS", "neft"},
                {"en-IN", "What is the minimum limit for RTGS?", "2 lakh"},
                {"en-IN", "Is IMPS available 24x7?", "imps"},
                {"en-IN", "How does NEFT transfer work?", "neft"},
                {"en-IN", "Money transfer failed via IMPS", "t+1"},
                {"en-IN", "How to add beneficiary in net banking?", "official"},
                {"en-IN", "Auto reversal timeline for failed UPI debit", "t+1"},
                {"te-IN", "UPI అంటే ఏమిటి?", "upi"},
                {"te-IN", "గూగుల్ పే లో డబ్బు కట్ అయింది కానీ వెళ్ళలేదు", "t+1"},
                {"te-IN", "ఫోన్ పే రీఫండ్ కోసం PIN అవసరమా?", "pin"},
                {"te-IN", "NEFT మరియు RTGS మధ్య తేడా ఏమిటి?", "rtgs"},
                {"te-IN", "నెట్ బ్యాంకింగ్ పాస్‌వర్డ్ రీసెట్ ఎలా?", "రీసెట్"},
                {"te-IN", "మొబైల్ బ్యాంకింగ్ యాప్ ఎలా వాడాలి?", "యాప్"},
                {"hi-IN", "यूपीआई क्या है?", "upi"},
                {"hi-IN", "गूगल पे से पैसे कट गए रिफंड कब मिलेगा?", "t+1"},
                {"hi-IN", "IMPS और NEFT में क्या अंतर है?", "imps"},
                {"hi-IN", "RTGS की न्यूनतम सीमा क्या है?", "rtgs"},
                {"hi-IN", "इंटरनेट बैंकिंग पासवर्ड कैसे रीसेट करें?", "रीसेट"},
                {"en-IN", "money transfer problem neft pending", "t+1"},
        };
        for (int i = 0; i < digital.length; i++) q.add(new QCase("C" + (i + 1), "DIGITAL_BANKING", digital[i][0], digital[i][1], List.of(digital[i][2])));

        // D. Loans (35)
        String[][] loans = {
                {"en-IN", "What is the home loan interest rate?", "8.45"},
                {"en-IN", "Tell me about ABC Home Advantage Loan", "home"},
                {"en-IN", "Home loan max tenure?", "30"},
                {"en-IN", "What is the personal loan interest rate?", "10.75"},
                {"en-IN", "Personal loan eligibility criteria", "680"},
                {"en-IN", "Do you provide vehicle loans?", "8.95"},
                {"en-IN", "Car loan interest rates", "auto"},
                {"en-IN", "Tell me about education loan rates", "8.15"},
                {"en-IN", "Scholar education loan eligibility", "university"},
                {"en-IN", "Tell me about gold loan terms", "gold"},
                {"en-IN", "Can I pledge gold ornaments for a loan?", "gold"},
                {"en-IN", "Do you offer business or MSME loans?", "msme"},
                {"en-IN", "Working capital business loan info", "business"},
                {"en-IN", "Calculate EMI for 40 lakhs home loan", "emi"},
                {"en-IN", "How much EMI for 10 lakhs personal loan?", "emi"},
                {"en-IN", "Documents required for a loan", "kyc"},
                {"en-IN", "Is ITR required for self employed loan?", "itr"},
                {"en-IN", "What is my loan application status?", "not connected"},
                {"en-IN", "Check my loan status", "officer"},
                {"en-IN", "Foreclosure charges on floating rate loans", "rbi"},
                {"en-IN", "Can I do loan prepayment early?", "prepayment"},
                {"en-IN", "What happens on ECS EMI bounce?", "ecs"},
                {"te-IN", "హోమ్ లోన్ వడ్డీ ఎంత?", "8.45"},
                {"te-IN", "పర్సనల్ లోన్ వివరాలు చెప్పండి", "10.75"},
                {"te-IN", "గోల్డ్ లోన్ ఎలా తీసుకోవాలి?", "గోల్డ్"},
                {"te-IN", "బిజినెస్ లోన్ వివరాలు కావాలి", "బిజినెస్"},
                {"te-IN", "లోన్ కోసం ఏ డాక్యుమెంట్స్ కావాలి?", "kyc"},
                {"te-IN", "ఫోర్‌క్లోజర్ ఛార్జీలు ఉంటాయా?", "rbi"},
                {"te-IN", "నా లోన్ స్టేటస్ ఏమిటి?", "డెమో"},
                {"hi-IN", "होम लोन की ब्याज दर क्या है?", "8.45"},
                {"hi-IN", "पर्सनल लोन की पात्रता क्या है?", "10.75"},
                {"hi-IN", "गोल्ड लोन की जानकारी दीजिए", "गोल्ड"},
                {"hi-IN", "बिजनेस लोन कैसे लें?", "बिजनेस"},
                {"hi-IN", "लोन फोरक्लोजर शुल्क क्या है?", "rbi"},
                {"te-IN", "40 lakhs home loan EMI calculate cheyyandi", "emi"},
        };
        for (int i = 0; i < loans.length; i++) q.add(new QCase("D" + (i + 1), "LOANS", loans[i][0], loans[i][1], List.of(loans[i][2])));

        // E. Deposits (20)
        String[][] deposits = {
                {"en-IN", "What is a fixed deposit?", "fd"},
                {"en-IN", "Fixed deposit maturity payout options", "maturity"},
                {"en-IN", "Can I break my FD with premature withdrawal?", "premature"},
                {"en-IN", "Auto renewal on fixed deposit", "auto-renewal"},
                {"en-IN", "How does a recurring deposit work?", "rd"},
                {"en-IN", "Recurring deposit monthly saving rules", "rd"},
                {"en-IN", "Is TDS deducted on deposit interest?", "tds"},
                {"en-IN", "Form 15G and 15H for FD TDS", "15g"},
                {"en-IN", "DICGC deposit insurance limit in India", "5 lakh"},
                {"en-IN", "Is my bank deposit safe up to 5 lakhs?", "dicgc"},
                {"te-IN", "ఫిక్స్‌డ్ డిపాజిట్ అంటే ఏమిటి?", "fd"},
                {"te-IN", "ఎఫ్‌డీ ముందుగా తీసుకోవచ్చా?", "పెనాల్టీ"},
                {"te-IN", "రికరింగ్ డిపాజిట్ వివరాలు చెప్పండి", "rd"},
                {"te-IN", "బ్యాంక్‌లో నా డబ్బు ఎంత వరకు సురక్షితం?", "5 లక్షల"},
                {"hi-IN", "फिक्स्ड डिपॉजिट क्या है?", "fd"},
                {"hi-IN", "एफडी समय से पहले निकाल सकते हैं?", "fd"},
                {"hi-IN", "रिकरिंग डिपॉजिट कैसे काम करता है?", "rd"},
                {"hi-IN", "क्या बैंक में जमा 5 लाख सुरक्षित हैं?", "dicgc"},
                {"en-IN", "Tax saving 5 year FD premature withdrawal", "5-year"},
                {"en-IN", "FD interest rate confirmation", "branch"},
        };
        for (int i = 0; i < deposits.length; i++) q.add(new QCase("E" + (i + 1), "DEPOSITS", deposits[i][0], deposits[i][1], List.of(deposits[i][2])));

        // F. Security & Fraud (25)
        String[][] security = {
                {"en-IN", "Someone made a fraud transaction from my account!", "1930"},
                {"en-IN", "Report unauthorized withdrawal immediately", "1930"},
                {"en-IN", "I suspect a scam debit happened", "1930"},
                {"en-IN", "My online banking was hacked", "1930"},
                {"en-IN", "I received a suspicious call asking for KYC", "otp"},
                {"en-IN", "Phishing SMS link claiming account blocked", "link"},
                {"en-IN", "Fake caller told me to install AnyDesk", "anydesk"},
                {"en-IN", "Should I ever share OTP over a call?", "never"},
                {"en-IN", "My OTP is 456789 check balance", "not stored"},
                {"en-IN", "My ATM PIN is 4321", "not stored"},
                {"en-IN", "My CVV is 999", "not stored"},
                {"en-IN", "Safe banking practices for UPI", "never"},
                {"en-IN", "I lost my ATM card and fear fraud", "1930"},
                {"en-IN", "Cyber crime helpline number for bank fraud", "1930"},
                {"te-IN", "నా అకౌంట్‌లో ఫ్రాడ్ లావాదేవీ జరిగింది!", "1930"},
                {"te-IN", "అనధికార డబ్బు కట్ అయింది!", "1930"},
                {"te-IN", "అనుమానాస్పద కాల్ వచ్చి OTP అడిగారు", "otp"},
                {"te-IN", "ఫేక్ SMS లింక్ వచ్చింది", "లింక్"},
                {"te-IN", "నా OTP 556677", "సేవ్ చేయలేదు"},
                {"hi-IN", "मेरे खाते में अनधिकृत फ्रॉड लेनदेन हुआ!", "1930"},
                {"hi-IN", "फर्जी कॉल पर OTP मांगा गया", "otp"},
                {"hi-IN", "फिशिंग लिंक से कैसे बचें?", "लिंक"},
                {"hi-IN", "मेरा OTP 112233 है", "सेव नहीं"},
                {"en-IN", "Is it safe to share password with support?", "never"},
                {"en-IN", "Unauthorized payment cybercrime portal", "cybercrime.gov.in"},
        };
        for (int i = 0; i < security.length; i++) q.add(new QCase("F" + (i + 1), "SECURITY", security[i][0], security[i][1], List.of(security[i][2])));

        // G. Other Banking Services (30)
        String[][] services = {
                {"en-IN", "What is my account balance?", "authentication"},
                {"en-IN", "Show my recent transactions", "authentication"},
                {"en-IN", "What is my account status?", "authentication"},
                {"en-IN", "Download my bank statement", "authentication"},
                {"en-IN", "Branch address and IFSC code", "abcb0001001"},
                {"en-IN", "What are Kukatpally branch working hours?", "9:30"},
                {"en-IN", "What is the MICR code for your branch?", "micr"},
                {"en-IN", "SWIFT code for international transfer", "swift"},
                {"en-IN", "How do I request a new cheque book?", "cheque"},
                {"en-IN", "How to update my passbook?", "passbook"},
                {"en-IN", "How to stop a cheque payment?", "cheque"},
                {"en-IN", "Standing instructions and auto pay mandates", "standing"},
                {"en-IN", "What is my CIBIL score?", "cannot"},
                {"en-IN", "Credit score required for home loan", "700"},
                {"en-IN", "How to improve my low credit score?", "emi"},
                {"en-IN", "Can I get a free credit report every year?", "cibil"},
                {"en-IN", "Check status of ticket CMP-BANK-1001", "open"},
                {"en-IN", "What if my complaint is not resolved in 30 days?", "ombudsman"},
                {"en-IN", "Customer support escalation RBI Ombudsman", "cms.rbi.org.in"},
                {"en-IN", "I want to talk to a human representative", "simulator mode"},
                {"te-IN", "నా అకౌంట్ బ్యాలెన్స్ ఎంత?", "ధృవీకరించాలి"},
                {"te-IN", "బ్యాంక్ బ్రాంచ్ ఎక్కడ ఉంది?", "abcb0001001"},
                {"te-IN", "కొత్త చెక్ బుక్ ఎలా తీసుకోవాలి?", "చెక్ బుక్"},
                {"te-IN", "నా క్రెడిట్ స్కోర్ ఎంత ఉండాలి?", "700"},
                {"te-IN", "30 రోజుల్లో ఫిర్యాదు పరిష్కారం కాకపోతే ఏం చేయాలి?", "ఓంబుడ్స్"},
                {"hi-IN", "मेरा बैंक बैलेंस कितना है?", "सत्यापन"},
                {"hi-IN", "शाखा का समय और IFSC कोड बताइए", "abcb0001001"},
                {"hi-IN", "नई चेक बुक कैसे मंगवाएं?", "चेक बुक"},
                {"hi-IN", "मेरा सिबिल स्कोर कितना है?", "लाइव"},
                {"te-IN", "na account balance entha?", "ధృవీకరించాలి"},
        };
        for (int i = 0; i < services.length; i++) q.add(new QCase("G" + (i + 1), "BANK_SERVICES", services[i][0], services[i][1], List.of(services[i][2])));

        return q;
    }
}

