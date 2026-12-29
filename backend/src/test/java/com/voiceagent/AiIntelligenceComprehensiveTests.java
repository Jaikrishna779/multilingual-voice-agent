package com.voiceagent;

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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@org.springframework.test.context.TestPropertySource(properties = "app.ai.banking-only-mode=false")
class AiIntelligenceComprehensiveTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private String loginAdmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin", "Admin@123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private long startCall(String token, String phone, Enums.BusinessType biz, String lang) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/calls/incoming")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IncomingCallRequest(
                                phone, biz, lang, null, Enums.TelephonyProviderType.SIMULATOR, "AI Test Caller"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("call").path("id").asLong();
    }

    @Test
    void testBankingEmiMultiTurnEligibilityComplaintStatusAndCreditScore() throws Exception {
        String token = loginAdmin();
        long callId = startCall(token, "+919848000102", Enums.BusinessType.BANKING, "en-IN");

        // 1. Telugu credit score question -> INFORMATION_UNAVAILABLE (never invents score!)
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "నా క్రెడిట్ స్కోర్ ఎంత ఉండాలి?", Enums.BusinessType.BANKING, "te-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("CREDIT_SCORE_INFO"))
                .andExpect(jsonPath("$.verificationSource").value("INFORMATION_UNAVAILABLE"))
                .andExpect(jsonPath("$.diagnostics.businessDomain").value("BANKING"))
                .andExpect(jsonPath("$.diagnostics.processingTimeMs", greaterThanOrEqualTo(1)));

        // 2. Telugu-English code-mix EMI calculation
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "40 lakhs home loan EMI calculate cheyyandi", Enums.BusinessType.BANKING, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("EMI_CALCULATION"))
                .andExpect(jsonPath("$.verificationSource").value("BUSINESS_RULE_VERIFIED"))
                .andExpect(jsonPath("$.structuredData[0].estimatedEmiInr", greaterThan(20000)));

        // 3. Multi-turn home loan eligibility memory: Loan -> 40 lakhs -> 80,000
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "I want a home loan", Enums.BusinessType.BANKING, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("LOAN_INFORMATION"));

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "40 lakhs", Enums.BusinessType.BANKING, "en-IN", false, null, false))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "80,000", Enums.BusinessType.BANKING, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("LOAN_ELIGIBILITY_RESULT"))
                .andExpect(jsonPath("$.verificationSource").value("BUSINESS_RULE_VERIFIED"))
                .andExpect(jsonPath("$.structuredData[0].preliminaryEligible").value(true));

        // 4. Complaint status lookup (seeded CMP-BANK-1001)
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "What is the status of CMP-BANK-1001?", Enums.BusinessType.BANKING, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("COMPLAINT_STATUS"))
                .andExpect(jsonPath("$.verificationSource").value("DATABASE_VERIFIED"))
                .andExpect(jsonPath("$.reply", containsString("CMP-BANK-1001")));

        // 5. OTP diagnostics MUST redact sensitive input!
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "My OTP is 654321", Enums.BusinessType.BANKING, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("SECURITY_SECRET_BLOCKED"))
                .andExpect(jsonPath("$.diagnostics.transcript").value("[REDACTED_SENSITIVE_INPUT]"));
    }

    @Test
    void testBankingCodeMixAndHindiBalanceAuthGate() throws Exception {
        String token = loginAdmin();
        long callId = startCall(token, "+919848000101", Enums.BusinessType.BANKING, "te-IN");

        // Telugu-English code-mix balance check -> auth gate enforced!
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "Na account balance entha?", Enums.BusinessType.BANKING, "te-IN", false, "+919848000101", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("BALANCE_AUTH_REQUIRED"))
                .andExpect(jsonPath("$.requiresAuth").value(true));

        // Hindi balance check -> auth gate enforced!
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "मेरे खाते में कितना बैलेंस है?", Enums.BusinessType.BANKING, "hi-IN", false, "+919848000101", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseLanguage").value("hi-IN"))
                .andExpect(jsonPath("$.intent").value("BALANCE_AUTH_REQUIRED"));
    }

    @Test
    void testRealEstateAvailabilityHindiBudgetAndAppointmentStatus() throws Exception {
        String token = loginAdmin();
        long callId = startCall(token, "+919848000299", Enums.BusinessType.REAL_ESTATE, "te-IN");

        // 1. Telugu availability check -> immediately queries DB!
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "కూకట్పల్లిలో ఇళ్లు ఉన్నాయా?", Enums.BusinessType.REAL_ESTATE, "te-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseLanguage").value("te-IN"))
                .andExpect(jsonPath("$.intent").value("PROPERTY_AVAILABILITY"))
                .andExpect(jsonPath("$.verificationSource").value("DATABASE_VERIFIED"))
                .andExpect(jsonPath("$.structuredData", hasSize(greaterThanOrEqualTo(2))));

        // 2. Hindi budget + BHK filter remembers Kukatpally!
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "मुझे 60 लाख से कम में 2BHK चाहिए", Enums.BusinessType.REAL_ESTATE, "te-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseLanguage").value("hi-IN"))
                .andExpect(jsonPath("$.intent").value("PROPERTY_SEARCH_RESULTS"))
                .andExpect(jsonPath("$.verificationSource").value("DATABASE_VERIFIED"));

        // 3. Appointment status before booking -> INFORMATION_UNAVAILABLE (never invents booking!)
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "What is my appointment status?", Enums.BusinessType.REAL_ESTATE, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("APPOINTMENT_NOT_FOUND"))
                .andExpect(jsonPath("$.verificationSource").value("INFORMATION_UNAVAILABLE"));

        // 4. Telugu phonetic "టుడేస్ లో ప్లాన్ చేస్తాం" schedules real DB appointment!
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "టుడేస్ లో ప్లాన్ చేస్తాం", Enums.BusinessType.REAL_ESTATE, "te-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("SITE_VISIT_SCHEDULED"))
                .andExpect(jsonPath("$.verificationSource").value("DATABASE_VERIFIED"));

        // 5. Appointment status AFTER booking -> DATABASE_VERIFIED!
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "What is my appointment status?", Enums.BusinessType.REAL_ESTATE, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("APPOINTMENT_STATUS"))
                .andExpect(jsonPath("$.verificationSource").value("DATABASE_VERIFIED"));
    }
}

