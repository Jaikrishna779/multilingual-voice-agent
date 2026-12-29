package com.voiceagent.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class OpenAiClientService {

    private static final Logger log = LoggerFactory.getLogger(OpenAiClientService.class);

    private final RestClient.Builder restClientBuilder;
    private final ObjectMapper objectMapper;

    @Value("${app.ai.openai.api-key:}")
    private String apiKey;

    @Value("${app.ai.openai.model:gpt-4o-mini}")
    private String model;

    @Value("${app.ai.openai.stt-model:whisper-1}")
    private String sttModel;

    @Value("${app.ai.openai.tts-model:tts-1}")
    private String ttsModel;

    @Value("${app.ai.openai.tts-voice:alloy}")
    private String ttsVoice;

    @Value("${app.ai.openai.base-url:https://api.openai.com/v1}")
    private String baseUrl;

    public OpenAiClientService(RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this.restClientBuilder = restClientBuilder;
        this.objectMapper = objectMapper;
    }

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey) && !apiKey.trim().startsWith("sk-placeholder");
    }

    public String getModel() { return model; }
    public String getSttModel() { return sttModel; }
    public String getTtsModel() { return ttsModel; }
    public String getTtsVoice() { return ttsVoice; }

    public String generateChatReply(List<Map<String, String>> messages, double temperature, int maxTokens) {
        if (!isConfigured()) {
            return null;
        }
        try {
            RestClient client = restClientBuilder.baseUrl(baseUrl).build();
            Map<String, Object> body = Map.of(
                    "model", model,
                    "messages", messages,
                    "temperature", temperature,
                    "max_tokens", maxTokens
            );
            String raw = client.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            return root.path("choices").path(0).path("message").path("content").asText(null);
        } catch (Exception e) {
            log.warn("OpenAI chat completion failed, falling back to local mock AI engine: {}", e.getMessage());
            return null;
        }
    }

    public Map<String, String> transcribeAudio(byte[] audioBytes, String filename, String languageHint) {
        if (!isConfigured()) {
            return null;
        }
        try {
            RestClient client = restClientBuilder.baseUrl(baseUrl).build();
            MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
            ByteArrayResource fileResource = new ByteArrayResource(audioBytes) {
                @Override
                public String getFilename() {
                    return StringUtils.hasText(filename) ? filename : "audio.webm";
                }
            };
            form.add("file", fileResource);
            form.add("model", sttModel);
            if (StringUtils.hasText(languageHint)) {
                form.add("language", languageHint.substring(0, 2).toLowerCase());
            }

            String raw = client.post()
                    .uri("/audio/transcriptions")
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            return Map.of("text", root.path("text").asText(""));
        } catch (Exception e) {
            log.warn("OpenAI STT transcription failed: {}", e.getMessage());
            return null;
        }
    }

    public String synthesizeSpeechBase64(String text, String voiceOverride) {
        if (!isConfigured()) {
            return null;
        }
        try {
            RestClient client = restClientBuilder.baseUrl(baseUrl).build();
            String selectedVoice = StringUtils.hasText(voiceOverride) ? voiceOverride : ttsVoice;
            Map<String, Object> body = Map.of(
                    "model", ttsModel,
                    "voice", selectedVoice,
                    "input", text,
                    "response_format", "mp3"
            );
            byte[] audio = client.post()
                    .uri("/audio/speech")
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(byte[].class);
            return audio != null ? Base64.getEncoder().encodeToString(audio) : null;
        } catch (Exception e) {
            log.warn("OpenAI TTS synthesis failed, browser TTS fallback recommended: {}", e.getMessage());
            return null;
        }
    }
}

