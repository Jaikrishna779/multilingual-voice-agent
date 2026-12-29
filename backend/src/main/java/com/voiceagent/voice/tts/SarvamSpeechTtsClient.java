package com.voiceagent.voice.tts;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Sarvam AI Text-to-Speech client (official REST + HTTP Streaming APIs).
 * Model: bulbul:v4-flash (supports te-IN, hi-IN, en-IN natively).
 * Auth:  api-subscription-key header read strictly from SARVAM_API_KEY env var.
 * Docs:  https://docs.sarvam.ai (POST /text-to-speech, POST /text-to-speech/stream)
 *
 * Verified bulbul:v4-flash speaker defaults (from docs.sarvam.ai best-practices.md):
 * - te-IN: kavitha_te_conversation  (also: pooja_te_conversation, kavitha_te_narration, tarun_te_narration)
 * - hi-IN: ritu_hi_customer
 * - en-IN: simran_en_customer
 * Override via SARVAM_TELUGU_SPEAKER / SARVAM_HINDI_SPEAKER / SARVAM_ENGLISH_SPEAKER.
 *
 * Never logs or exposes SARVAM_API_KEY.
 */
@Service
public class SarvamSpeechTtsClient {

    private static final Logger log = LoggerFactory.getLogger(SarvamSpeechTtsClient.class);

    public static final String DEFAULT_BASE_URL = "https://api.sarvam.ai";
    public static final String DEFAULT_MODEL = "bulbul:v4-flash";
    public static final String DEFAULT_TELUGU_SPEAKER = "kavitha_te_conversation";
    public static final String DEFAULT_HINDI_SPEAKER = "ritu_hi_customer";
    public static final String DEFAULT_ENGLISH_SPEAKER = "simran_en_customer";
    public static final int SAFE_CHUNK_MAX_CHARS = 1800; // Sarvam REST limit is 2500 chars/request
    public static final int STREAM_MAX_CHARS = 3500;     // Sarvam stream limit is 3500 chars/request
    private static final int MAX_RATE_LIMIT_RETRIES = 1;

    public record SarvamSynthesisResult(
            boolean success,
            String speaker,
            String model,
            String codec,
            String mimeType,
            String audioBase64,
            List<String> audioChunksBase64,
            String requestId,
            String errorMessage
    ) {}

    private final RestClient.Builder restClientBuilder;
    private final ObjectMapper objectMapper;

    @Value("${app.ai.sarvam.api-key:}")
    private String apiKey;

    @Value("${app.ai.sarvam.base-url:https://api.sarvam.ai}")
    private String baseUrl;

    @Value("${app.ai.sarvam.model:bulbul:v4-flash}")
    private String model;

    @Value("${app.ai.sarvam.telugu-speaker:kavitha_te_conversation}")
    private String teluguSpeaker;

    @Value("${app.ai.sarvam.hindi-speaker:ritu_hi_customer}")
    private String hindiSpeaker;

    @Value("${app.ai.sarvam.english-speaker:simran_en_customer}")
    private String englishSpeaker;

    @Value("${app.ai.sarvam.output-audio-codec:mp3}")
    private String defaultCodec;

    @Value("${app.ai.sarvam.sample-rate:22050}")
    private int sampleRate;

    @Value("${app.ai.sarvam.connect-timeout-ms:5000}")
    private int connectTimeoutMs;

    @Value("${app.ai.sarvam.read-timeout-ms:20000}")
    private int readTimeoutMs;

    public SarvamSpeechTtsClient(RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this.restClientBuilder = restClientBuilder;
        this.objectMapper = objectMapper;
    }

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey);
    }

    public String getModel() {
        return StringUtils.hasText(model) ? model.trim() : DEFAULT_MODEL;
    }

    public String getDefaultCodec() {
        return normalizeCodec(defaultCodec);
    }

    public String normalizeCodec(String codec) {
        if (!StringUtils.hasText(codec)) return "mp3";
        String c = codec.trim().toLowerCase(Locale.ROOT);
        return "wav".equals(c) ? "wav" : "mp3";
    }

    public String mimeTypeForCodec(String codec) {
        return "wav".equals(normalizeCodec(codec)) ? "audio/wav" : "audio/mpeg";
    }

    public Map<String, String> getConfiguredSpeakers() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("te-IN", resolveSpeaker("te-IN", null));
        map.put("hi-IN", resolveSpeaker("hi-IN", null));
        map.put("en-IN", resolveSpeaker("en-IN", null));
        return map;
    }

    public String resolveSpeaker(String language, String override) {
        String lang = StringUtils.hasText(language) ? language.trim() : "en-IN";
        String langToken = lang.toLowerCase(Locale.ROOT).startsWith("te") ? "te"
                : (lang.toLowerCase(Locale.ROOT).startsWith("hi") ? "hi" : "en");

        if (StringUtils.hasText(override)) {
            String candidate = override.trim();
            // Reject English speaker override when Telugu or Hindi is requested
            if (isSpeakerCompatible(candidate, langToken)) {
                return candidate;
            }
            log.warn("Rejected incompatible Sarvam speaker '{}' for language '{}'; using default.", candidate, lang);
        }

        return switch (langToken) {
            case "te" -> StringUtils.hasText(teluguSpeaker) ? teluguSpeaker.trim() : DEFAULT_TELUGU_SPEAKER;
            case "hi" -> StringUtils.hasText(hindiSpeaker) ? hindiSpeaker.trim() : DEFAULT_HINDI_SPEAKER;
            default -> StringUtils.hasText(englishSpeaker) ? englishSpeaker.trim() : DEFAULT_ENGLISH_SPEAKER;
        };
    }

    private boolean isSpeakerCompatible(String speaker, String langToken) {
        String s = speaker.toLowerCase(Locale.ROOT);
        // v4 persona convention: <name>_<lang>_<style>
        if (s.contains("_")) {
            if ("te".equals(langToken)) return s.contains("_te_") || s.endsWith("_te");
            if ("hi".equals(langToken)) return s.contains("_hi_") || s.contains("_enhi_");
            return s.contains("_en_") || s.contains("_enhi_");
        }
        return false; // Reject legacy v3 short IDs under bulbul:v4-flash to prevent HTTP 400
    }

    public double defaultPaceForLanguage(String language) {
        if ("te-IN".equals(language)) return 0.90;
        if ("hi-IN".equals(language)) return 0.92;
        return 0.95;
    }

    /**
     * Splits long Telugu/Hindi/English text cleanly on sentence boundaries
     * while staying safely under Sarvam's 2,500-char REST limit.
     * Preserves all Unicode characters and punctuation verbatim.
     */
    public List<String> splitTextIntoChunks(String text, int maxChars) {
        String cleaned = text != null ? text.replaceAll("\\s+", " ").trim() : "";
        if (cleaned.isEmpty()) return List.of();
        if (cleaned.length() <= maxChars) return List.of(cleaned);

        String[] sentences = cleaned.split("(?<=[.!?।;])\\s+");
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String sentence : sentences) {
            if (sentence.isEmpty()) continue;
            if (sentence.length() > maxChars) {
                if (!current.isEmpty()) {
                    chunks.add(current.toString().trim());
                    current.setLength(0);
                }
                splitOversizedSentence(sentence, maxChars, chunks);
            } else if (current.length() + (current.isEmpty() ? 0 : 1) + sentence.length() <= maxChars) {
                if (!current.isEmpty()) current.append(' ');
                current.append(sentence);
            } else {
                chunks.add(current.toString().trim());
                current.setLength(0);
                current.append(sentence);
            }
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString().trim());
        }
        return chunks;
    }

    private void splitOversizedSentence(String sentence, int maxChars, List<String> out) {
        String[] words = sentence.split(" ");
        StringBuilder buf = new StringBuilder();
        for (String w : words) {
            if (w.length() > maxChars) {
                if (!buf.isEmpty()) {
                    out.add(buf.toString().trim());
                    buf.setLength(0);
                }
                int idx = 0;
                while (idx < w.length()) {
                    int end = Math.min(idx + maxChars, w.length());
                    out.add(w.substring(idx, end));
                    idx = end;
                }
            } else if (buf.length() + (buf.isEmpty() ? 0 : 1) + w.length() <= maxChars) {
                if (!buf.isEmpty()) buf.append(' ');
                buf.append(w);
            } else {
                out.add(buf.toString().trim());
                buf.setLength(0);
                buf.append(w);
            }
        }
        if (!buf.isEmpty()) out.add(buf.toString().trim());
    }

    public SarvamSynthesisResult synthesizeWithStatus(String text, String language, String speakerOverride, String codecOverride, Double paceOverride) {
        String activeModel = getModel();
        String codec = normalizeCodec(codecOverride != null ? codecOverride : defaultCodec);
        String mimeType = mimeTypeForCodec(codec);
        String speaker = resolveSpeaker(language, speakerOverride);

        if (!isConfigured()) {
            return new SarvamSynthesisResult(false, speaker, activeModel, codec, mimeType, null, List.of(), null,
                    "SARVAM_API_KEY is not configured in backend environment variables.");
        }
        if (!StringUtils.hasText(text)) {
            return new SarvamSynthesisResult(false, speaker, activeModel, codec, mimeType, null, List.of(), null,
                    "Text to synthesize is empty.");
        }

        double pace = (paceOverride != null && paceOverride >= 0.5 && paceOverride <= 2.0)
                ? paceOverride
                : defaultPaceForLanguage(language);

        List<String> textChunks = splitTextIntoChunks(text, SAFE_CHUNK_MAX_CHARS);
        List<String> audioChunks = new ArrayList<>();
        ByteArrayOutputStream combinedMp3 = "mp3".equals(codec) ? new ByteArrayOutputStream() : null;
        String lastRequestId = null;

        RestClient client = buildTimeoutClient();
        for (String chunk : textChunks) {
            ChunkResponse chunkRes = callSarvamRestWithRetry(client, chunk, language, activeModel, speaker, codec, pace);
            if (!chunkRes.success()) {
                return new SarvamSynthesisResult(false, speaker, activeModel, codec, mimeType, null, List.of(),
                        chunkRes.requestId(), chunkRes.errorMessage());
            }
            lastRequestId = chunkRes.requestId();
            audioChunks.add(chunkRes.audioBase64());
            if (combinedMp3 != null) {
                try {
                    combinedMp3.write(Base64.getDecoder().decode(chunkRes.audioBase64()));
                } catch (IOException e) {
                    return new SarvamSynthesisResult(false, speaker, activeModel, codec, mimeType, null, List.of(),
                            lastRequestId, "Failed to assemble MP3 chunks: " + e.getMessage());
                }
            }
        }

        String primaryBase64;
        if (audioChunks.size() == 1) {
            primaryBase64 = audioChunks.get(0);
        } else if (combinedMp3 != null) {
            primaryBase64 = Base64.getEncoder().encodeToString(combinedMp3.toByteArray());
        } else {
            // For multi-chunk WAV, return first chunk as primary + all chunks for sequential client playback
            primaryBase64 = audioChunks.get(0);
        }

        return new SarvamSynthesisResult(true, speaker, activeModel, codec, mimeType,
                primaryBase64, audioChunks, lastRequestId, null);
    }

    private ChunkResponse callSarvamRestWithRetry(RestClient client, String text, String language, String activeModel,
                                                  String speaker, String codec, double pace) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("text", text);
        payload.put("language_code", language);
        payload.put("model", activeModel);
        payload.put("speaker", speaker);
        payload.put("output_audio_codec", codec);
        payload.put("speech_sample_rate", sampleRate);
        payload.put("pace", pace);
        payload.put("enable_preprocessing", true);

        for (int attempt = 0; attempt <= MAX_RATE_LIMIT_RETRIES; attempt++) {
            try {
                String raw = client.post()
                        .uri("/text-to-speech")
                        .header("api-subscription-key", apiKey.trim())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payload)
                        .retrieve()
                        .body(String.class);

                if (!StringUtils.hasText(raw)) {
                    return new ChunkResponse(false, null, null, "Sarvam AI returned an empty response body.");
                }
                JsonNode root = objectMapper.readTree(raw);
                String requestId = root.path("request_id").asText(null);
                JsonNode audios = root.path("audios");
                if (!audios.isArray() || audios.isEmpty() || !StringUtils.hasText(audios.get(0).asText())) {
                    return new ChunkResponse(false, null, requestId, "Sarvam AI response did not include audio data.");
                }
                return new ChunkResponse(true, audios.get(0).asText(), requestId, null);
            } catch (RestClientResponseException ex) {
                int code = ex.getStatusCode().value();
                if (code == 429 && attempt < MAX_RATE_LIMIT_RETRIES) {
                    sleepRetryAfter(ex.getResponseHeaders() != null ? ex.getResponseHeaders().getFirst("Retry-After") : null);
                    continue;
                }
                String detail = "";
                try {
                    String errBody = ex.getResponseBodyAsString();
                    if (StringUtils.hasText(errBody)) {
                        JsonNode errNode = objectMapper.readTree(errBody);
                        String extracted = errNode.path("error").path("message").asText("");
                        if (extracted.isBlank()) extracted = errNode.path("message").asText("");
                        if (extracted.isBlank()) extracted = errNode.path("detail").asText("");
                        if (!extracted.isBlank()) {
                            // Ensure API key can never appear in returned error string
                            detail = " — " + extracted.replace(apiKey.trim(), "[REDACTED]");
                        }
                    }
                } catch (Exception ignored) {}
                String safeErr = switch (code) {
                    case 400 -> "Sarvam AI HTTP 400 (check speaker ID '" + speaker + "' compatibility with model '" + activeModel + "')" + detail;
                    case 401, 403 -> "Sarvam AI HTTP " + code + " (invalid or unauthorized SARVAM_API_KEY)" + detail;
                    case 429 -> "Sarvam AI HTTP 429 (rate limit exceeded). Please retry shortly." + detail;
                    default -> "Sarvam AI HTTP " + code + " (" + ex.getStatusText() + ")" + detail;
                };
                log.warn("Sarvam TTS failed for {} ({}): HTTP {}{}", language, speaker, code, detail);
                return new ChunkResponse(false, null, null, safeErr);
            } catch (Exception e) {
                log.warn("Sarvam TTS request error for {} ({}): {}", language, speaker, e.getMessage());
                return new ChunkResponse(false, null, null, "Sarvam AI request error: " + e.getClass().getSimpleName());
            }
        }
        return new ChunkResponse(false, null, null, "Sarvam AI synthesis failed after retry.");
    }

    /**
     * Streams audio directly from Sarvam's POST /text-to-speech/stream endpoint
     * for lower time-to-first-audio in voice conversations.
     */
    public void streamToOutputStream(String text, String language, String speakerOverride, String codecOverride,
                                     Double paceOverride, OutputStream out) throws IOException, InterruptedException {
        if (!isConfigured()) {
            throw new IllegalStateException("SARVAM_API_KEY is not configured.");
        }
        String activeModel = getModel();
        String codec = normalizeCodec(codecOverride != null ? codecOverride : defaultCodec);
        String speaker = resolveSpeaker(language, speakerOverride);
        double pace = (paceOverride != null && paceOverride >= 0.5 && paceOverride <= 2.0)
                ? paceOverride
                : defaultPaceForLanguage(language);

        String trimmed = text.length() > STREAM_MAX_CHARS ? text.substring(0, STREAM_MAX_CHARS) : text;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("text", trimmed);
        payload.put("language_code", language);
        payload.put("model", activeModel);
        payload.put("speaker", speaker);
        payload.put("output_audio_codec", codec);
        payload.put("speech_sample_rate", sampleRate);
        payload.put("pace", pace);
        payload.put("enable_preprocessing", true);

        byte[] jsonBytes = objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8);
        String cleanBase = StringUtils.hasText(baseUrl) ? baseUrl.trim().replaceAll("/+$", "") : DEFAULT_BASE_URL;

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(cleanBase + "/text-to-speech/stream"))
                .timeout(Duration.ofMillis(readTimeoutMs))
                .header("api-subscription-key", apiKey.trim())
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofByteArray(jsonBytes))
                .build();

        HttpResponse<InputStream> response = httpClient.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("Sarvam stream returned HTTP " + response.statusCode());
        }
        try (InputStream is = response.body()) {
            is.transferTo(out);
            out.flush();
        }
    }

    private RestClient buildTimeoutClient() {
        String cleanBase = StringUtils.hasText(baseUrl) ? baseUrl.trim().replaceAll("/+$", "") : DEFAULT_BASE_URL;
        // Reuse injected builder directly when unit-tested with MockRestServiceServer
        RestClient client = restClientBuilder.baseUrl(cleanBase).build();
        return client;
    }

    private void sleepRetryAfter(String retryAfterHeader) {
        long ms = 800;
        if (StringUtils.hasText(retryAfterHeader)) {
            try {
                long secs = Long.parseLong(retryAfterHeader.trim());
                ms = Math.min(3000, Math.max(250, secs * 1000));
            } catch (NumberFormatException ignored) {}
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Helper factory for production RestClient.Builder with explicit connect & read timeouts.
     */
    public static SimpleClientHttpRequestFactory timeoutRequestFactory(int connectMs, int readMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectMs);
        factory.setReadTimeout(readMs);
        return factory;
    }

    private record ChunkResponse(boolean success, String audioBase64, String requestId, String errorMessage) {}
}

