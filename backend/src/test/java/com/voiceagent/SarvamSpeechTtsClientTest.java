package com.voiceagent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.ai.OpenAiClientService;
import com.voiceagent.dto.ApiDtos.SynthesizeRequest;
import com.voiceagent.dto.ApiDtos.SynthesizeResponse;
import com.voiceagent.voice.conversation.LanguageDetectionService;
import com.voiceagent.voice.tts.SarvamSpeechTtsClient;
import com.voiceagent.voice.tts.TextToSpeechService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class SarvamSpeechTtsClientTest {

    private static final String FAKE_MP3_B64 = Base64.getEncoder().encodeToString(new byte[]{0x49, 0x44, 0x33, 0x03});
    private static final String FAKE_WAV_B64 = Base64.getEncoder().encodeToString(new byte[]{0x52, 0x49, 0x46, 0x46});

    private SarvamSpeechTtsClient createClient(RestClient.Builder builder, String apiKey) {
        SarvamSpeechTtsClient client = new SarvamSpeechTtsClient(builder, new ObjectMapper());
        ReflectionTestUtils.setField(client, "apiKey", apiKey);
        ReflectionTestUtils.setField(client, "baseUrl", "https://api.sarvam.ai");
        ReflectionTestUtils.setField(client, "model", "bulbul:v4-flash");
        ReflectionTestUtils.setField(client, "teluguSpeaker", "kavitha_te_conversation");
        ReflectionTestUtils.setField(client, "hindiSpeaker", "ritu_hi_customer");
        ReflectionTestUtils.setField(client, "englishSpeaker", "simran_en_customer");
        ReflectionTestUtils.setField(client, "defaultCodec", "mp3");
        ReflectionTestUtils.setField(client, "sampleRate", 22050);
        ReflectionTestUtils.setField(client, "connectTimeoutMs", 5000);
        ReflectionTestUtils.setField(client, "readTimeoutMs", 20000);
        return client;
    }

    @Test
    void testDefaultsSpeakerCompatibilityAndMissingKeyWarning() {
        SarvamSpeechTtsClient client = createClient(RestClient.builder(), "");
        assertFalse(client.isConfigured());
        assertEquals("bulbul:v4-flash", client.getModel());
        assertEquals("kavitha_te_conversation", client.resolveSpeaker("te-IN", null));
        assertEquals("ritu_hi_customer", client.resolveSpeaker("hi-IN", null));
        assertEquals("simran_en_customer", client.resolveSpeaker("en-IN", null));

        // Reject incompatible English speaker & legacy v3 short ID for Telugu
        assertEquals("kavitha_te_conversation", client.resolveSpeaker("te-IN", "simran_en_customer"));
        assertEquals("kavitha_te_conversation", client.resolveSpeaker("te-IN", "shubh"));

        OpenAiClientService openAi = new OpenAiClientService(RestClient.builder(), new ObjectMapper());
        TextToSpeechService tts = new TextToSpeechService(client, openAi, new LanguageDetectionService());

        SynthesizeResponse resp = tts.synthesize(new SynthesizeRequest("నమస్కారం. మీకు ABC బ్యాంక్‌కు స్వాగతం.", "te-IN", null));
        assertEquals("MOCK_BROWSER_TTS", resp.providerMode());
        assertTrue(resp.browserTtsFallback());
        assertNull(resp.audioBase64());
        assertTrue(resp.message().contains("SARVAM_API_KEY"));

        Map<String, Object> status = tts.getProviderStatus();
        assertEquals(false, status.get("sarvamConfigured"));
        assertEquals("bulbul:v4-flash", status.get("sarvamModel"));
        assertEquals(false, status.get("secretsExposed"));
    }

    @Test
    void testSynthesizesTeluguMp3HindiWavAndEnglishMp3() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SarvamSpeechTtsClient client = createClient(builder, "test-sarvam-key");

        server.expect(requestTo("https://api.sarvam.ai/text-to-speech"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-subscription-key", "test-sarvam-key"))
                .andExpect(content().string(containsString("\"model\":\"bulbul:v4-flash\"")))
                .andExpect(content().string(containsString("\"language_code\":\"te-IN\"")))
                .andExpect(content().string(containsString("\"speaker\":\"kavitha_te_conversation\"")))
                .andExpect(content().string(containsString("\"output_audio_codec\":\"mp3\"")))
                .andExpect(content().string(containsString("నమస్కారం")))
                .andRespond(withSuccess("{\"request_id\":\"req-te-1\",\"audios\":[\"" + FAKE_MP3_B64 + "\"]}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api.sarvam.ai/text-to-speech"))
                .andExpect(content().string(containsString("\"language_code\":\"hi-IN\"")))
                .andExpect(content().string(containsString("\"speaker\":\"ritu_hi_customer\"")))
                .andExpect(content().string(containsString("\"output_audio_codec\":\"wav\"")))
                .andRespond(withSuccess("{\"request_id\":\"req-hi-1\",\"audios\":[\"" + FAKE_WAV_B64 + "\"]}", MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://api.sarvam.ai/text-to-speech"))
                .andExpect(content().string(containsString("\"language_code\":\"en-IN\"")))
                .andExpect(content().string(containsString("\"speaker\":\"simran_en_customer\"")))
                .andRespond(withSuccess("{\"request_id\":\"req-en-1\",\"audios\":[\"" + FAKE_MP3_B64 + "\"]}", MediaType.APPLICATION_JSON));

        OpenAiClientService openAi = new OpenAiClientService(RestClient.builder(), new ObjectMapper());
        TextToSpeechService tts = new TextToSpeechService(client, openAi, new LanguageDetectionService());

        SynthesizeResponse te = tts.synthesize(new SynthesizeRequest("నమస్కారం. మీకు ABC బ్యాంక్‌కు స్వాగతం.", "te-IN", null), "mp3", 0.9);
        assertEquals("SARVAM_AI_TTS", te.providerMode());
        assertEquals("kavitha_te_conversation", te.voice());
        assertEquals("audio/mpeg", te.mimeType());
        assertFalse(te.browserTtsFallback());
        assertEquals(FAKE_MP3_B64, te.audioBase64());

        SynthesizeResponse hi = tts.synthesize(new SynthesizeRequest("नमस्ते। आपका स्वागत है।", "hi-IN", null), "wav", 0.92);
        assertEquals("SARVAM_AI_TTS", hi.providerMode());
        assertEquals("ritu_hi_customer", hi.voice());
        assertEquals("audio/wav", hi.mimeType());
        assertEquals(FAKE_WAV_B64, hi.audioBase64());

        SynthesizeResponse en = tts.synthesize(new SynthesizeRequest("Welcome to ABC Bank.", "en-IN", null), "mp3", 0.95);
        assertEquals("SARVAM_AI_TTS", en.providerMode());
        assertEquals("simran_en_customer", en.voice());
        assertFalse(en.browserTtsFallback());

        server.verify();
    }

    @Test
    void testLongTeluguTextSplitsSafelyAndCombinesMp3Chunks() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SarvamSpeechTtsClient client = createClient(builder, "test-sarvam-key");

        String sentence = "మీ బ్యాంక్ ఖాతా వివరాలు తెలుసుకోవడానికి దయచేసి ముందుగా ధృవీకరణ పూర్తి చేయండి. ";
        String longText = sentence.repeat(35); // > 2500 chars
        List<String> chunks = client.splitTextIntoChunks(longText, SarvamSpeechTtsClient.SAFE_CHUNK_MAX_CHARS);
        assertTrue(chunks.size() >= 2, "Expected >=2 chunks, got " + chunks.size());
        assertTrue(chunks.stream().allMatch(c -> c.length() <= SarvamSpeechTtsClient.SAFE_CHUNK_MAX_CHARS));

        for (int i = 0; i < chunks.size(); i++) {
            server.expect(requestTo("https://api.sarvam.ai/text-to-speech"))
                    .andRespond(withSuccess("{\"request_id\":\"chunk-" + i + "\",\"audios\":[\"" + FAKE_MP3_B64 + "\"]}", MediaType.APPLICATION_JSON));
        }

        SarvamSpeechTtsClient.SarvamSynthesisResult res = client.synthesizeWithStatus(longText, "te-IN", null, "mp3", 0.9);
        assertTrue(res.success());
        assertEquals(chunks.size(), res.audioChunksBase64().size());
        assertEquals(4 * chunks.size(), Base64.getDecoder().decode(res.audioBase64()).length);
        server.verify();
    }

    @Test
    void testRateLimitRetryAndUnauthorizedNoKeyLeak() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SarvamSpeechTtsClient client = createClient(builder, "SUPER-SECRET-SARVAM-KEY");

        // First call returns 429, retry succeeds
        server.expect(requestTo("https://api.sarvam.ai/text-to-speech"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://api.sarvam.ai/text-to-speech"))
                .andRespond(withSuccess("{\"request_id\":\"retry-ok\",\"audios\":[\"" + FAKE_MP3_B64 + "\"]}", MediaType.APPLICATION_JSON));

        // Next call returns 401 -> safe error message, never leaks key
        server.expect(requestTo("https://api.sarvam.ai/text-to-speech"))
                .andRespond(withUnauthorizedRequest());

        OpenAiClientService openAi = new OpenAiClientService(RestClient.builder(), new ObjectMapper());
        TextToSpeechService tts = new TextToSpeechService(client, openAi, new LanguageDetectionService());

        SynthesizeResponse ok = tts.synthesize(new SynthesizeRequest("నమస్కారం", "te-IN", null));
        assertEquals("SARVAM_AI_TTS", ok.providerMode());

        SynthesizeResponse err = tts.synthesize(new SynthesizeRequest("నమస్కారం", "te-IN", null));
        assertEquals("SARVAM_TTS_ERROR", err.providerMode());
        assertTrue(err.message().contains("HTTP 401"));
        assertFalse(err.message().contains("SUPER-SECRET-SARVAM-KEY"));
        server.verify();
    }
}

