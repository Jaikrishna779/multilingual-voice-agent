package com.voiceagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.ai.VoiceResponseFormatter;
import com.voiceagent.dto.ApiDtos.AiChatRequest;
import com.voiceagent.dto.ApiDtos.IncomingCallRequest;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies simple, direct, relevant, concise answers across Banking & Real Estate
 * in Telugu, English, Hindi, and mixed-language turns without dropping critical safety warnings.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@org.springframework.test.context.TestPropertySource(properties = "app.ai.banking-only-mode=false")
class ResponseSimplicityTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private VoiceResponseFormatter formatter;

    private String loginAdmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private long startCall(String token, Enums.BusinessType biz, String lang, String phone) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/calls/incoming")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IncomingCallRequest(
                                phone, biz, lang, null, Enums.TelephonyProviderType.SIMULATOR, "Simplicity Test"))))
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
    void testVoiceResponseFormatterStripsFluffAndPreservesCriticalWarnings() {
        // 1. Verbose LLM reply with repeated welcome, bullets, generic menu, and 2 questions
        String verbose = "Welcome to ABC Bank. Sure, I would be happy to help you with that! "
                + "**UPI** lets you send and receive money instantly using your mobile. "
                + "I can also help with loans, branches, credit scores, and fixed deposits. "
                + "You can also ask about debit cards. Would you like UPI setup steps? Or do you need loan rates?";
        String formatted = formatter.format(verbose, "KB_DIG_UPI_APPS", 2, true);

        assertFalse(formatted.toLowerCase().contains("welcome to abc bank"));
        assertFalse(formatted.contains("**"));
        assertFalse(formatted.toLowerCase().contains("i can also help with loans"));
        assertTrue(formatted.contains("UPI"));
        assertTrue(formatted.chars().filter(ch -> ch == '?').count() <= 1,
                "Must ask at most ONE follow-up question, got: " + formatted);
        assertTrue(formatter.splitSentences(formatted).size() <= 3,
                "Normal reply must be 1-3 short sentences, got: " + formatted);

        // 2. Safety-critical fraud warning MUST preserve 1930, block, ticket & OTP warning
        String fraudRaw = "For urgent suspected fraud, I have logged ticket CMP-BANK-9999. "
                + "Please immediately block your card via the official app. "
                + "Never share your OTP, PIN, or CVV. "
                + "Report immediately to cyber crime helpline 1930 (cybercrime.gov.in). "
                + "I can also help with FD rates and branches.";
        String fraudOut = formatter.format(fraudRaw, "FRAUD_REPORTING", 2, true);
        assertTrue(fraudOut.contains("CMP-BANK-9999"));
        assertTrue(fraudOut.contains("block"));
        assertTrue(fraudOut.contains("OTP"));
        assertTrue(fraudOut.contains("1930"));
        assertFalse(fraudOut.contains("FD rates"));

        // 3. Telugu & Hindi Devanagari danda sentence splitting
        String hiVerbose = "ABC बैंक में आपका स्वागत है। UPI से तुरंत पैसे भेज सकते हैं। आप लोन और कार्ड के बारे में भी पूछ सकते हैं।";
        String hiOut = formatter.format(hiVerbose, "KB_DIG_UPI_APPS", 3, true);
        assertFalse(hiOut.contains("आपका स्वागत है"));
        assertTrue(hiOut.contains("UPI"));
        assertFalse(hiOut.contains("लोन और कार्ड"));
    }

    @Test
    void testSimpleDirectBankingAnswersAcrossLanguages() throws Exception {
        String token = loginAdmin();
        long bankCall = startCall(token, Enums.BusinessType.BANKING, "te-IN", "+919848000101");

        // Telugu lost ATM card (safety warning preserved, concise)
        JsonNode lostCardTe = ask(token, bankCall, Enums.BusinessType.BANKING, "నా ATM కార్డు పోయింది. ఏం చేయాలి?", "te-IN", false);
        assertTrue(lostCardTe.path("reply").asText().contains("బ్లాక్"));
        assertTrue(lostCardTe.path("diagnostics").path("formattedForVoice").asBoolean());
        assertTrue(formatter.splitSentences(lostCardTe.path("reply").asText()).size() <= 4);

        // Telugu balance auth gate (short, direct, no balance leak)
        JsonNode balTe = ask(token, bankCall, Enums.BusinessType.BANKING, "నా బ్యాంక్ బ్యాలెన్స్ ఎంత?", "te-IN", false);
        assertEquals("BALANCE_AUTH_REQUIRED", balTe.path("intent").asText());
        assertTrue(balTe.path("reply").asText().contains("ధృవీకరించాలి"));
        assertTrue(formatter.countWords(balTe.path("reply").asText()) <= 30,
                "Expected concise Telugu balance auth gate, got: " + balTe.path("reply").asText());

        // English simple UPI question (1-3 sentences, <= 55 words)
        JsonNode upiEn = ask(token, bankCall, Enums.BusinessType.BANKING, "What is UPI?", "en-IN", false);
        assertTrue(upiEn.path("reply").asText().contains("UPI"));
        assertTrue(formatter.splitSentences(upiEn.path("reply").asText()).size() <= 3);

        // Hindi balance auth gate (short, direct)
        JsonNode balHi = ask(token, bankCall, Enums.BusinessType.BANKING, "मेरा बैंक बैलेंस कितना है?", "hi-IN", false);
        assertEquals("BALANCE_AUTH_REQUIRED", balHi.path("intent").asText());
        assertTrue(formatter.countWords(balHi.path("reply").asText()) <= 30);

        // Telugu-English mixed question (no repeated welcome, direct answer)
        JsonNode homeLoanTe = ask(token, bankCall, Enums.BusinessType.BANKING, "హోమ్ లోన్ వడ్డీ ఎంత?", "te-IN", false);
        assertEquals("LOAN_INFORMATION", homeLoanTe.path("intent").asText());
        assertFalse(homeLoanTe.path("reply").asText().contains("స్వాగతం"));
        assertTrue(homeLoanTe.path("reply").asText().contains("8.45"));

        // Urgent fraud keeps critical warning intact (1930 + ticket + block)
        JsonNode fraudEn = ask(token, bankCall, Enums.BusinessType.BANKING, "Fraud transaction happened on my account!", "en-IN", false);
        assertEquals("FRAUD_REPORTING", fraudEn.path("intent").asText());
        assertTrue(fraudEn.path("reply").asText().contains("1930"));
        assertTrue(fraudEn.path("reply").asText().contains("CMP-BANK-"));
    }

    @Test
    void testSimpleDirectRealEstateAnswersAndMultiTurn() throws Exception {
        String token = loginAdmin();
        long reCall = startCall(token, Enums.BusinessType.REAL_ESTATE, "te-IN", "+919848000201");

        // 1. Price question without location -> crisp 2-sentence answer, 1 question
        JsonNode priceNoLoc = ask(token, reCall, Enums.BusinessType.REAL_ESTATE, "2 BHK ధర ఎంత?", "te-IN", false);
        assertEquals("ASK_LOCATION", priceNoLoc.path("intent").asText());
        assertTrue(priceNoLoc.path("reply").asText().contains("ప్రాంతంలో"));
        assertTrue(formatter.splitSentences(priceNoLoc.path("reply").asText()).size() <= 2);

        // 2. Availability in Kukatpally -> direct DB-grounded count + budget question
        JsonNode availTe = ask(token, reCall, Enums.BusinessType.REAL_ESTATE, "కూకట్పల్లిలో ఇళ్లు ఉన్నాయా?", "te-IN", false);
        assertEquals("PROPERTY_AVAILABILITY", availTe.path("intent").asText());
        assertTrue(availTe.path("reply").asText().contains("అవును"));
        assertTrue(formatter.splitSentences(availTe.path("reply").asText()).size() <= 3);
        assertEquals(1, availTe.path("reply").asText().chars().filter(ch -> ch == '?').count());

        // 3. Budget follow-up -> searches DB, no repeated welcome
        JsonNode budgetRes = ask(token, reCall, Enums.BusinessType.REAL_ESTATE, "60 lakhs", "en-IN", false);
        assertEquals("PROPERTY_SEARCH_RESULTS", budgetRes.path("intent").asText());
        assertFalse(budgetRes.path("reply").asText().toLowerCase().contains("welcome"));
        assertTrue(budgetRes.path("diagnostics").path("wordCount").asInt() > 0);
    }

    @Test
    void testSequentialSlotsNeverEndOnSilenceAndHonestSimulatorTransfer() throws Exception {
        String token = loginAdmin();
        long callId = startCall(token, Enums.BusinessType.BANKING, "en-IN", "+919848000101");

        // 1. Sequential 4-turn loan flow with mid-call language switch
        JsonNode t1 = ask(token, callId, Enums.BusinessType.BANKING, "I need a home loan", "en-IN", false);
        assertEquals("LOAN_INFORMATION", t1.path("intent").asText());

        JsonNode t2 = ask(token, callId, Enums.BusinessType.BANKING, "30 lakhs", "en-IN", false);
        assertEquals("ASK_MONTHLY_INCOME", t2.path("intent").asText());
        assertTrue(t2.path("reply").asText().toLowerCase().contains("monthly income"));

        JsonNode t3 = ask(token, callId, Enums.BusinessType.BANKING, "55,000", "en-IN", false);
        assertEquals("LOAN_ELIGIBILITY_RESULT", t3.path("intent").asText());
        assertTrue(t3.path("reply").asText().toLowerCase().contains("credit score"));

        JsonNode t4 = ask(token, callId, Enums.BusinessType.BANKING, "720", "en-IN", false);
        assertEquals("LOAN_ELIGIBILITY_RESULT", t4.path("intent").asText());
        assertEquals(720, t4.path("structuredData").get(0).path("creditScore").asInt());
        assertTrue(t4.path("structuredData").get(0).path("preliminaryEligible").asBoolean());

        // 2. Repeated silence (4x) MUST keep call active (never auto-end or auto-transfer!)
        for (int i = 0; i < 4; i++) {
            JsonNode silence = ask(token, callId, Enums.BusinessType.BANKING, "[silence]", "en-IN", false);
            assertEquals("WAITING_FOR_CUSTOMER", silence.path("intent").asText());
            assertFalse(silence.path("shouldEndCall").asBoolean(), "Silence must NOT end call");
            assertFalse(silence.path("requiresHumanTransfer").asBoolean(), "Silence must NOT auto-transfer call");
        }

        // 3. Manual End Call on active call persists COMPLETED status
        MvcResult endRes = mockMvc.perform(post("/api/calls/" + callId + "/end")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Manually ended test\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("COMPLETED", objectMapper.readTree(endRes.getResponse().getContentAsString()).path("status").asText());

        // 4. Human transfer on a separate active call in simulator mode must be honest (no fake claim of live human joining)
        long transferCallId = startCall(token, Enums.BusinessType.BANKING, "en-IN", "+919848000101");
        JsonNode transfer = ask(token, transferCallId, Enums.BusinessType.BANKING, "Please transfer me to a human representative", "en-IN", false);
        assertEquals("HUMAN_TRANSFER", transfer.path("intent").asText());
        assertTrue(transfer.path("requiresHumanTransfer").asBoolean());
        assertTrue(transfer.path("reply").asText().toLowerCase().contains("simulator mode"));

        // 5. Real Estate anti-repetition NEVER leaks banking terms (regression for Render screenshot bug!)
        long reNoMixCall = startCall(token, Enums.BusinessType.REAL_ESTATE, "te-IN", "+919848000201");
        ask(token, reNoMixCall, Enums.BusinessType.REAL_ESTATE, "నాకు మాదాపూర్ లో ఇల్లు కావాలి", "te-IN", false);
        JsonNode repeatRe = ask(token, reNoMixCall, Enums.BusinessType.REAL_ESTATE, "20,000", "te-IN", false);
        JsonNode repeatRe2 = ask(token, reNoMixCall, Enums.BusinessType.REAL_ESTATE, "20,000", "te-IN", false);
        String reReply = repeatRe2.path("reply").asText();
        assertFalse(reReply.contains("ఖాతా"), "Real Estate must never mention bank account: " + reReply);
        assertFalse(reReply.contains("కార్డ్"), "Real Estate must never mention bank card: " + reReply);
        assertFalse(reReply.contains("లోన్"), "Real Estate must never mention bank loan: " + reReply);
        assertFalse(reReply.contains("UTR"), "Real Estate must never mention UTR: " + reReply);
        assertFalse(reReply.contains("బ్యాంక్"), "Real Estate must never mention bank: " + reReply);
        assertFalse(repeatRe.path("reply").asText().contains("బ్యాంక్"));
    }
}

