package com.voiceagent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.dto.AuthDtos.LoginRequest;
import com.voiceagent.entity.Enums;
import com.voiceagent.voice.conversation.LanguageDetectionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@org.springframework.test.context.TestPropertySource(properties = "app.ai.banking-only-mode=false")
class VoiceAgentApplicationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LanguageDetectionService languageDetectionService;

    private String loginAs(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(username, password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void testLanguageDetectionAndSwitching() {
        assertEquals("te-IN", languageDetectionService.detect("నాకు ఒక ఫ్లాట్ కావాలి", "en-IN").language());
        assertEquals("hi-IN", languageDetectionService.detect("मुझे अपना बैलेंस जानना है", "en-IN").language());
        assertEquals("en-IN", languageDetectionService.detect("I am looking in Kukatpally", "te-IN").language());
        assertEquals("te-IN", languageDetectionService.detect("naaku 2bhk kavali", "en-IN").language());
    }

    @Test
    void testAuthenticationAndErrorHandling() throws Exception {
        String token = loginAs("admin", "Admin@123");
        assertNotNull(token);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin", "wrong"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/dashboard/overview"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/dashboard/overview")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void testBankingAgentSecurityAndBalanceFlow() throws Exception {
        String token = loginAs("admin", "Admin@123");

        // Start incoming banking call
        MvcResult callRes = mockMvc.perform(post("/api/calls/incoming")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IncomingCallRequest(
                                "+919848000101", Enums.BusinessType.BANKING, "en-IN", null,
                                Enums.TelephonyProviderType.SIMULATOR, "Ramesh Kumar"))))
                .andExpect(status().isOk())
                .andReturn();
        long callId = objectMapper.readTree(callRes.getResponse().getContentAsString()).path("call").path("id").asLong();

        // Unauthenticated balance enquiry must require auth
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "I want to check my balance", Enums.BusinessType.BANKING, "en-IN", false, "+919848000101", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresAuth").value(true))
                .andExpect(jsonPath("$.intent").value("BALANCE_AUTH_REQUIRED"));

        // Sharing OTP/PIN must be blocked and warned
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "My OTP is 456789", Enums.BusinessType.BANKING, "en-IN", false, "+919848000101", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("SECURITY_SECRET_BLOCKED"));

        // Complete approved auth and fetch mock balance
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "Authentication completed", Enums.BusinessType.BANKING, "en-IN", false, "+919848000101", false))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "Now check my balance", Enums.BusinessType.BANKING, "en-IN", false, "+919848000101", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("BALANCE_ENQUIRY_VERIFIED"))
                .andExpect(jsonPath("$.reply", containsString("148520.75")));

        // Domain isolation: banking agent refuses real estate
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "Show me a 2BHK flat in Kukatpally", Enums.BusinessType.BANKING, "en-IN", false, "+919848000101", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("OUT_OF_DOMAIN_REAL_ESTATE"));
    }

    @Test
    void testRealEstateContextAndLanguageSwitching() throws Exception {
        String token = loginAs("admin", "Admin@123");

        MvcResult callRes = mockMvc.perform(post("/api/calls/incoming")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IncomingCallRequest(
                                "+919848000255", Enums.BusinessType.REAL_ESTATE, "te-IN", null,
                                Enums.TelephonyProviderType.SIMULATOR, "Kiran Demo"))))
                .andExpect(status().isOk())
                .andReturn();
        long callId = objectMapper.readTree(callRes.getResponse().getContentAsString()).path("call").path("id").asLong();

        // Telugu input
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "నాకు 2BHK ఫ్లాట్ కావాలి", Enums.BusinessType.REAL_ESTATE, "te-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseLanguage").value("te-IN"))
                .andExpect(jsonPath("$.intent").value("ASK_LOCATION"));

        // Switch mid-call to English
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "I am looking in Kukatpally", Enums.BusinessType.REAL_ESTATE, "te-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseLanguage").value("en-IN"))
                .andExpect(jsonPath("$.languageSwitched").value(true))
                .andExpect(jsonPath("$.intent").value("ASK_BUDGET"));

        // Provide budget -> returns real DB matches
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AiChatRequest(
                                callId, "My budget is 60 lakhs", Enums.BusinessType.REAL_ESTATE, "en-IN", false, null, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PROPERTY_SEARCH_RESULTS"))
                .andExpect(jsonPath("$.structuredData", hasSize(greaterThan(0))));
    }

    @Test
    void testCustomerCreationPropertySearchAndConsentValidation() throws Exception {
        String token = loginAs("admin", "Admin@123");

        mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CustomerCreateRequest(
                                "Deepika Test", "+919900112233", "deepika@test.local",
                                Enums.BusinessType.REAL_ESTATE, "hi-IN", "3BHK Gachibowli", Enums.LeadStatus.NEW))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Deepika Test"));

        mockMvc.perform(get("/api/properties?location=Kukatpally&propertyType=2BHK")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(2))));

        // Outgoing call to DNC number must be blocked
        mockMvc.perform(post("/api/calls/outgoing")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OutgoingCallRequest(
                                "+919848000999", Enums.BusinessType.REAL_ESTATE, "en-IN", null,
                                "Follow up", Enums.TelephonyProviderType.SIMULATOR, true, true, "Opted Out", null))))
                .andExpect(status().isForbidden());

        // Real outgoing call without consent/config must be blocked
        mockMvc.perform(post("/api/calls/outgoing")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OutgoingCallRequest(
                                "+919848000777", Enums.BusinessType.BANKING, "en-IN", null,
                                "Loan offer", Enums.TelephonyProviderType.TWILIO, false, false, "No Consent", null))))
                .andExpect(status().isForbidden());

        // Incoming telephony webhook works publicly
        mockMvc.perform(post("/api/telephony/incoming")
                        .param("From", "+919848000333")
                        .param("businessType", "BANKING")
                        .param("language", "en-IN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.call.callSid").isNotEmpty());
    }

    @Test
    void testSensitiveBankingEndpointsRestrictedToAdmin() throws Exception {
        String agentToken = loginAs("agent", "Agent@123");
        mockMvc.perform(get("/api/banking/accounts/mock")
                        .header("Authorization", "Bearer " + agentToken))
                .andExpect(status().isForbidden());
    }
}

