package com.voiceagent.voice.tts;

import com.voiceagent.ai.OpenAiClientService;
import com.voiceagent.dto.ApiDtos.SynthesizeRequest;
import com.voiceagent.dto.ApiDtos.SynthesizeResponse;
import com.voiceagent.voice.conversation.LanguageDetectionService;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class TextToSpeechService {

    private final SarvamSpeechTtsClient sarvamSpeechTtsClient;
    private final OpenAiClientService openAiClientService;
    private final LanguageDetectionService languageDetectionService;

    public TextToSpeechService(SarvamSpeechTtsClient sarvamSpeechTtsClient,
                               OpenAiClientService openAiClientService,
                               LanguageDetectionService languageDetectionService) {
        this.sarvamSpeechTtsClient = sarvamSpeechTtsClient;
        this.openAiClientService = openAiClientService;
        this.languageDetectionService = languageDetectionService;
    }

    public Map<String, Object> getProviderStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        boolean sarvamReady = sarvamSpeechTtsClient.isConfigured();
        boolean openAiReady = openAiClientService.isConfigured();

        status.put("activeProvider", sarvamReady ? "SARVAM_AI" : (openAiReady ? "OPENAI_TTS" : "BROWSER_TTS_FALLBACK"));
        status.put("sarvamConfigured", sarvamReady);
        status.put("sarvamModel", sarvamSpeechTtsClient.getModel());
        status.put("sarvamDefaultCodec", sarvamSpeechTtsClient.getDefaultCodec());
        status.put("sarvamStreamingSupported", true);
        status.put("configuredSpeakers", sarvamSpeechTtsClient.getConfiguredSpeakers());
        status.put("openAiTtsConfigured", openAiReady);
        status.put("preferredTeluguProvider", sarvamReady
                ? "SARVAM_AI (" + sarvamSpeechTtsClient.getModel() + " / " + sarvamSpeechTtsClient.resolveSpeaker("te-IN", null) + ")"
                : (openAiReady ? "OPENAI_TTS (verify Telugu pronunciation)" : "NOT_CONFIGURED (set SARVAM_API_KEY in backend env)"));
        status.put("secretsExposed", false);
        status.put("supportedFormats", new String[]{"mp3", "wav"});
        status.put("note", "Sarvam AI bulbul:v4-flash natively synthesizes Telugu (te-IN), Hindi (hi-IN), and Indian English (en-IN). Browser TTS is used only when a genuinely compatible local voice exists; English never reads Telugu/Hindi.");
        return status;
    }

    public SynthesizeResponse synthesize(SynthesizeRequest request) {
        return synthesize(request, null, null);
    }

    public SynthesizeResponse synthesize(SynthesizeRequest request, String formatOverride, Double paceOverride) {
        String lang = languageDetectionService.normalizeLanguage(request.language());
        String cleanText = request.text() != null ? request.text().trim() : "";
        String codec = sarvamSpeechTtsClient.normalizeCodec(formatOverride);
        String mimeType = sarvamSpeechTtsClient.mimeTypeForCodec(codec);

        // 1. Primary provider: Sarvam AI Neural TTS (bulbul:v4-flash)
        if (sarvamSpeechTtsClient.isConfigured()) {
            SarvamSpeechTtsClient.SarvamSynthesisResult res =
                    sarvamSpeechTtsClient.synthesizeWithStatus(cleanText, lang, request.voice(), codec, paceOverride);
            if (res.success() && res.audioBase64() != null) {
                return new SynthesizeResponse(
                        "SARVAM_AI_TTS",
                        lang,
                        res.speaker(),
                        res.mimeType(),
                        res.audioBase64(),
                        false,
                        "Synthesized via Sarvam AI " + res.model() + " (" + res.speaker() + ", " + res.codec().toUpperCase() + ")"
                );
            }
            if (!openAiClientService.isConfigured()) {
                return new SynthesizeResponse(
                        "SARVAM_TTS_ERROR",
                        lang,
                        res.speaker(),
                        res.mimeType(),
                        null,
                        true,
                        res.errorMessage()
                );
            }
        }

        // 2. Secondary fallback: OpenAI TTS when configured
        String voice = (request.voice() != null && !request.voice().isBlank())
                ? request.voice()
                : openAiClientService.getTtsVoice();
        if (openAiClientService.isConfigured()) {
            String audioBase64 = openAiClientService.synthesizeSpeechBase64(cleanText, voice);
            if (audioBase64 != null) {
                String msg = "te-IN".equals(lang)
                        ? "Synthesized via OpenAI TTS (" + openAiClientService.getTtsModel() + "). For native Telugu prosody, set SARVAM_API_KEY."
                        : "Synthesized via OpenAI TTS (" + openAiClientService.getTtsModel() + ")";
                return new SynthesizeResponse(
                        "OPENAI_TTS",
                        lang,
                        voice,
                        "audio/mpeg",
                        audioBase64,
                        false,
                        msg
                );
            }
            return new SynthesizeResponse(
                    "TTS_ERROR",
                    lang,
                    voice,
                    "audio/mpeg",
                    null,
                    true,
                    "Server TTS request failed. Browser TTS will only play if a compatible local voice exists for " + lang + "."
            );
        }

        // 3. No server TTS keys configured — transparent configuration warning
        String fallbackMsg = "te-IN".equals(lang)
                ? "Sarvam AI TTS is NOT configured (set SARVAM_API_KEY in backend env for bulbul:v4-flash Telugu audio). Refusing to speak Telugu with an English browser voice."
                : "No server TTS configured (SARVAM_API_KEY empty). Using browser TTS for " + lang + " only if a compatible local voice exists.";
        return new SynthesizeResponse(
                "MOCK_BROWSER_TTS",
                lang,
                sarvamSpeechTtsClient.resolveSpeaker(lang, null),
                mimeType,
                null,
                true,
                fallbackMsg
        );
    }

    public boolean isSarvamStreamingAvailable() {
        return sarvamSpeechTtsClient.isConfigured();
    }

    public String getMimeTypeForCodec(String codec) {
        return sarvamSpeechTtsClient.mimeTypeForCodec(codec);
    }

    public void streamSarvamAudio(String text, String language, String voice, String codec, Double pace, OutputStream out)
            throws IOException, InterruptedException {
        String lang = languageDetectionService.normalizeLanguage(language);
        sarvamSpeechTtsClient.streamToOutputStream(text, lang, voice, codec, pace, out);
    }
}
