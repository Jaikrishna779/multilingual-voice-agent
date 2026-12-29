package com.voiceagent.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sarvam AI Chat Completions v2 client for natural multilingual dialogue (Telugu, English, Hindi, code-mix).
 * Endpoint: POST https://api.sarvam.ai/v2/chat/completions
 * Model:    sarvam-105b-conversations (tuned for real-time voice agents; 32K context window)
 * Auth:     api-subscription-key header reusing SARVAM_API_KEY env var.
 * Docs:     https://docs.sarvam.ai/api-reference/chat/chat-completions-v2
 *
 * Never logs or exposes SARVAM_API_KEY.
 */
@Service
public class SarvamLlmClientService {

    private static final Logger log = LoggerFactory.getLogger(SarvamLlmClientService.class);

    public static final String DEFAULT_BASE_URL = "https://api.sarvam.ai";
    public static final String DEFAULT_MODEL = "sarvam-105b-conversations";
    private static final int MAX_RATE_LIMIT_RETRIES = 1;

    public record SarvamLlmResult(boolean success, String content, String model, String errorMessage) {}

    private final RestClient.Builder restClientBuilder;
    private final ObjectMapper objectMapper;

    @Value("${app.ai.sarvam.api-key:}")
    private String apiKey;

    @Value("${app.ai.sarvam.base-url:https://api.sarvam.ai}")
    private String baseUrl;

    @Value("${app.ai.sarvam.llm-model:sarvam-105b-conversations}")
    private String model;

    public SarvamLlmClientService(RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this.restClientBuilder = restClientBuilder;
        this.objectMapper = objectMapper;
    }

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey);
    }

    public String getModel() {
        return StringUtils.hasText(model) ? model.trim() : DEFAULT_MODEL;
    }

    public SarvamLlmResult generateChatReply(List<Map<String, String>> messages,
                                             double temperature,
                                             int maxTokens,
                                             String sessionAffinityId) {
        String activeModel = getModel();
        if (!isConfigured()) {
            return new SarvamLlmResult(false, null, activeModel, "SARVAM_API_KEY is not configured.");
        }
        if (messages == null || messages.isEmpty()) {
            return new SarvamLlmResult(false, null, activeModel, "Chat messages list is empty.");
        }

        String cleanBase = StringUtils.hasText(baseUrl) ? baseUrl.trim().replaceAll("/+$", "") : DEFAULT_BASE_URL;
        RestClient client = restClientBuilder.baseUrl(cleanBase).build();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", activeModel);
        body.put("messages", messages);
        body.put("temperature", Math.max(0.0, Math.min(1.0, temperature)));
        body.put("max_tokens", Math.max(64, Math.min(800, maxTokens)));
        body.put("stream", false);

        for (int attempt = 0; attempt <= MAX_RATE_LIMIT_RETRIES; attempt++) {
            try {
                RestClient.RequestBodySpec spec = client.post()
                        .uri("/v2/chat/completions")
                        .header("api-subscription-key", apiKey.trim())
                        .contentType(MediaType.APPLICATION_JSON);

                if (StringUtils.hasText(sessionAffinityId)) {
                    // Opaque session token (UUID/SES-...), never PII
                    spec = spec.header("x-session-affinity", sessionAffinityId.trim());
                }

                String raw = spec.body(body).retrieve().body(String.class);
                if (!StringUtils.hasText(raw)) {
                    return new SarvamLlmResult(false, null, activeModel, "Sarvam LLM returned empty response.");
                }
                JsonNode root = objectMapper.readTree(raw);
                String content = root.path("choices").path(0).path("message").path("content").asText(null);
                if (!StringUtils.hasText(content)) {
                    return new SarvamLlmResult(false, null, activeModel, "Sarvam LLM returned empty message content.");
                }
                return new SarvamLlmResult(true, content.trim(), activeModel, null);
            } catch (RestClientResponseException ex) {
                int code = ex.getStatusCode().value();
                if (code == 429 && attempt < MAX_RATE_LIMIT_RETRIES) {
                    sleepRetryAfter(ex.getResponseHeaders() != null ? ex.getResponseHeaders().getFirst("Retry-After") : null);
                    continue;
                }
                String detail = extractSafeError(ex);
                String safeMsg = switch (code) {
                    case 402 -> "Sarvam LLM HTTP 402 (insufficient credits)" + detail;
                    case 401, 403 -> "Sarvam LLM HTTP " + code + " (invalid or unauthorized SARVAM_API_KEY)" + detail;
                    case 404 -> "Sarvam LLM HTTP 404 (unknown model '" + activeModel + "')" + detail;
                    case 429 -> "Sarvam LLM HTTP 429 (rate limit exceeded)" + detail;
                    default -> "Sarvam LLM HTTP " + code + " (" + ex.getStatusText() + ")" + detail;
                };
                log.warn("Sarvam LLM failed (model={}): {}", activeModel, safeMsg);
                return new SarvamLlmResult(false, null, activeModel, safeMsg);
            } catch (Exception e) {
                log.warn("Sarvam LLM request error (model={}): {}", activeModel, e.getMessage());
                return new SarvamLlmResult(false, null, activeModel,
                        "Sarvam LLM request error: " + e.getClass().getSimpleName());
            }
        }
        return new SarvamLlmResult(false, null, activeModel, "Sarvam LLM failed after retry.");
    }

    private String extractSafeError(RestClientResponseException ex) {
        try {
            String raw = ex.getResponseBodyAsString();
            if (!StringUtils.hasText(raw)) return "";
            JsonNode node = objectMapper.readTree(raw);
            String msg = node.path("error").path("message").asText("");
            if (msg.isBlank()) msg = node.path("message").asText("");
            if (msg.isBlank()) return "";
            return " — " + msg.replace(apiKey.trim(), "[REDACTED]");
        } catch (Exception ignored) {
            return "";
        }
    }

    private void sleepRetryAfter(String retryAfter) {
        long ms = 800;
        if (StringUtils.hasText(retryAfter)) {
            try {
                ms = Math.min(3000, Math.max(250, Long.parseLong(retryAfter.trim()) * 1000));
            } catch (NumberFormatException ignored) {}
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}

