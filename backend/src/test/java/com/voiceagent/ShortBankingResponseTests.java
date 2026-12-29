package com.voiceagent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.ai.VoiceResponseFormatter;
import com.voiceagent.dto.ApiDtos.AiChatRequest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the exact 7 requested Banking questions across Telugu, English, and Hindi (21 cases):
 * - Direct, distinct intent matching (credit score WHAT vs CHECK vs IMPROVE)
 * - Short length (<= 30 words by default)
 * - Zero repetition, zero "Would you like more information?" filler, zero Real Estate leakage
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class ShortBankingResponseTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private VoiceResponseFormatter formatter;

    record ShortCase(String id, String lang, String question, String expectedIntentPart, String expectedKeyword) {}

    private String loginAdmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private JsonNode ask(String token, String msg, String lang) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                null, msg, Enums.BusinessType.BANKING, lang, false, "+919848000101", false))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void testExact7QuestionsInTeluguEnglishAndHindiAreShortAndDirect() throws Exception {
        String token = loginAdmin();

        List<ShortCase> cases = List.of(
                // --- TELUGU (7) ---
                new ShortCase("TE1", "te-IN", "నా క్రెడిట్ స్కోర్ అంటే ఏమిటి?", "CREDIT_SCORE_WHAT", "300–900"),
                new ShortCase("TE2", "te-IN", "నా క్రెడిట్ స్కోర్ ఎలా చెక్ చేసుకోవాలి?", "CREDIT_SCORE_CHECK", "CIBIL"),
                new ShortCase("TE3", "te-IN", "నా క్రెడిట్ స్కోర్ తక్కువగా ఉంది. ఎలా పెంచుకోవాలి?", "CREDIT_SCORE_IMPROVE", "బకాయి"),
                new ShortCase("TE4", "te-IN", "నాకు హోమ్ లోన్ కావాలి.", "LOAN_INFORMATION", "8.45"),
                new ShortCase("TE5", "te-IN", "ATM కార్డు పోయింది. ఏం చేయాలి?", "KB_CARD_BLOCK_LOST", "బ్లాక్"),
                new ShortCase("TE6", "te-IN", "నా UPI డబ్బులు కట్ అయ్యాయి.", "KB_DIG_FAILED_PENDING_REFUND", "T+1"),
                new ShortCase("TE7", "te-IN", "నా అకౌంట్ బ్యాలెన్స్ ఎలా చెక్ చేసుకోవాలి?", "BALANCE_AUTH_REQUIRED", "ధృవీకరించాలి"),

                // --- ENGLISH (7) ---
                new ShortCase("EN1", "en-IN", "What is a credit score?", "CREDIT_SCORE_WHAT", "300–900"),
                new ShortCase("EN2", "en-IN", "How to check my credit score?", "CREDIT_SCORE_CHECK", "CIBIL"),
                new ShortCase("EN3", "en-IN", "My credit score is low. How can I improve it?", "CREDIT_SCORE_IMPROVE", "EMIs on time"),
                new ShortCase("EN4", "en-IN", "I want a home loan.", "LOAN_INFORMATION", "How much loan"),
                new ShortCase("EN5", "en-IN", "I lost my ATM card. What should I do?", "KB_CARD_BLOCK_LOST", "Block"),
                new ShortCase("EN6", "en-IN", "My UPI money was deducted.", "KB_DIG_FAILED_PENDING_REFUND", "T+1"),
                new ShortCase("EN7", "en-IN", "How to check my account balance?", "BALANCE_AUTH_REQUIRED", "authentication"),

                // --- HINDI (7) ---
                new ShortCase("HI1", "hi-IN", "क्रेडिट स्कोर क्या है?", "CREDIT_SCORE_WHAT", "300–900"),
                new ShortCase("HI2", "hi-IN", "मेरा क्रेडिट स्कोर कैसे चेक करें?", "CREDIT_SCORE_CHECK", "CIBIL"),
                new ShortCase("HI3", "hi-IN", "मेरा क्रेडिट स्कोर कम है। कैसे बढ़ाएं?", "CREDIT_SCORE_IMPROVE", "बकाया"),
                new ShortCase("HI4", "hi-IN", "मुझे होम लोन चाहिए।", "LOAN_INFORMATION", "कितना लोन"),
                new ShortCase("HI5", "hi-IN", "मेरा ATM कार्ड खो गया। क्या करूं?", "KB_CARD_BLOCK_LOST", "ब्लॉक"),
                new ShortCase("HI6", "hi-IN", "मेरे UPI से पैसे कट गए।", "KB_DIG_FAILED_PENDING_REFUND", "T+1"),
                new ShortCase("HI7", "hi-IN", "मेरा अकाउंट बैलेंस कैसे चेक करें?", "BALANCE_AUTH_REQUIRED", "सत्यापन")
        );

        StringBuilder log = new StringBuilder();
        for (ShortCase tc : cases) {
            JsonNode res = ask(token, tc.question(), tc.lang());
            String reply = res.path("reply").asText("");
            String intent = res.path("intent").asText("");
            int words = formatter.countWords(reply);
            String lower = reply.toLowerCase(Locale.ROOT);

            log.append(String.format("%n%s [%s] (%d words) -> %s", tc.id(), intent, words, reply));

            assertEquals(tc.expectedIntentPart(), intent, "Wrong intent for " + tc.id() + ": " + tc.question());
            assertTrue(lower.contains(tc.expectedKeyword().toLowerCase(Locale.ROOT)),
                    tc.id() + " missing keyword '" + tc.expectedKeyword() + "' in: " + reply);
            assertTrue(words <= 30, tc.id() + " exceeded 30-word default budget (" + words + " words): " + reply);
            assertFalse(lower.contains("would you like more information"), tc.id() + " contains filler offer");
            assertFalse(lower.contains("abc properties") || lower.contains("2bhk"), tc.id() + " leaked Real Estate");
        }
        // Assert Telugu credit-score improve matches user's exact target brevity
        JsonNode te3 = ask(token, "నా క్రెడిట్ స్కోర్ తక్కువగా ఉంది. ఎలా పెంచుకోవాలి?", "te-IN");
        assertEquals("మీ EMIలు సమయానికి చెల్లించండి. బకాయిలను తగ్గించండి. క్రమంగా మీ క్రెడిట్ స్కోర్ మెరుగుపడుతుంది.",
                te3.path("reply").asText());
        System.out.println("SHORT BANKING 21-CASE RESULTS:" + log);
    }

    @Test
    void testFormatterStripsWouldYouLikeMoreInfoFiller() {
        String raw = "UPI lets you send money instantly. Would you like more information? Is there anything else I can help with?";
        String out = formatter.format(raw, "KB_DIG_UPI_APPS", 2, true);
        assertEquals("UPI lets you send money instantly.", out);
        assertTrue(formatter.countWords(out) <= 10);
    }
}

