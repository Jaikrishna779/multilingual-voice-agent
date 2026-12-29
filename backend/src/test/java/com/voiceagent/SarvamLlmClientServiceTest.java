package com.voiceagent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.ai.SarvamLlmClientService;
import com.voiceagent.ai.banking.BankingAgentPrompt;
import com.voiceagent.ai.realestate.RealEstateAgentPrompt;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class SarvamLlmClientServiceTest {

    private SarvamLlmClientService createClient(RestClient.Builder builder, String key) {
        SarvamLlmClientService svc = new SarvamLlmClientService(builder, new ObjectMapper());
        ReflectionTestUtils.setField(svc, "apiKey", key);
        ReflectionTestUtils.setField(svc, "baseUrl", "https://api.sarvam.ai");
        ReflectionTestUtils.setField(svc, "model", "sarvam-105b-conversations");
        return svc;
    }

    @Test
    void testUnconfiguredAndPromptGuardrails() {
        SarvamLlmClientService svc = createClient(RestClient.builder(), "");
        assertFalse(svc.isConfigured());
        assertEquals("sarvam-105b-conversations", svc.getModel());
        assertFalse(svc.generateChatReply(List.of(Map.of("role", "user", "content", "hi")), 0.3, 200, "SES-1").success());

        String bankPrompt = BankingAgentPrompt.build("te-IN", "authVerified=false");
        assertTrue(bankPrompt.contains("NEVER repeat \"Welcome to ABC Bank\""));
        assertTrue(bankPrompt.contains("live credit/CIBIL scores"));
        assertTrue(bankPrompt.contains("authVerified=false"));

        String rePrompt = RealEstateAgentPrompt.build("te-IN", "verifiedDbMatches=[]");
        assertTrue(rePrompt.contains("NEVER repeat \"Welcome to ABC Properties\""));
        assertTrue(rePrompt.contains("DATABASE MATCHES"));
    }

    @Test
    void testChatCompletionSendsSessionAffinityAndParsesTeluguReply() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SarvamLlmClientService svc = createClient(builder, "test-sarvam-key");

        String teluguReply = "ఈ డెమో కాల్‌లో లైవ్ CIBIL స్కోర్ చెక్ చేయలేము, కానీ హోమ్ లోన్‌కు 700+ స్కోర్ అవసరం.";
        server.expect(requestTo("https://api.sarvam.ai/v2/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-subscription-key", "test-sarvam-key"))
                .andExpect(header("x-session-affinity", "SES-CALL-001"))
                .andExpect(content().string(containsString("\"model\":\"sarvam-105b-conversations\"")))
                .andExpect(content().string(containsString("క్రెడిట్ స్కోర్")))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"" + teluguReply + "\"}}]}", MediaType.APPLICATION_JSON));

        SarvamLlmClientService.SarvamLlmResult res = svc.generateChatReply(
                List.of(
                        Map.of("role", "system", "content", BankingAgentPrompt.build("te-IN", "authVerified=false")),
                        Map.of("role", "user", "content", "నేను నా క్రెడిట్ స్కోర్ చెక్ చేసుకోవచ్చా")
                ),
                0.25, 300, "SES-CALL-001"
        );
        assertTrue(res.success());
        assertEquals(teluguReply, res.content());
        assertEquals("sarvam-105b-conversations", res.model());
        server.verify();
    }

    @Test
    void testRateLimitRetryAndErrorsNeverLeakKey() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SarvamLlmClientService svc = createClient(builder, "SECRET-KEY-XYZ");

        // 429 retry succeeds
        server.expect(requestTo("https://api.sarvam.ai/v2/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://api.sarvam.ai/v2/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"Hello from Sarvam 105B.\"}}]}", MediaType.APPLICATION_JSON));

        // 403 does not retry and never leaks key
        server.expect(requestTo("https://api.sarvam.ai/v2/chat/completions"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).body("{\"error\":{\"message\":\"Bad key SECRET-KEY-XYZ\"}}").contentType(MediaType.APPLICATION_JSON));

        SarvamLlmClientService.SarvamLlmResult ok = svc.generateChatReply(
                List.of(Map.of("role", "user", "content", "Home loan rate?")), 0.3, 200, "SES-2");
        assertTrue(ok.success());
        assertEquals("Hello from Sarvam 105B.", ok.content());

        SarvamLlmClientService.SarvamLlmResult err = svc.generateChatReply(
                List.of(Map.of("role", "user", "content", "Hi")), 0.3, 200, "SES-3");
        assertFalse(err.success());
        assertTrue(err.errorMessage().contains("HTTP 403"));
        assertFalse(err.errorMessage().contains("SECRET-KEY-XYZ"));
        assertTrue(err.errorMessage().contains("[REDACTED]"));
        server.verify();
    }
}

