package com.voiceagent.voice.stt;

import com.voiceagent.ai.OpenAiClientService;
import com.voiceagent.dto.ApiDtos.TranscribeResponse;
import com.voiceagent.voice.conversation.LanguageDetectionService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
public class SpeechToTextService {

    private final OpenAiClientService openAiClientService;
    private final LanguageDetectionService languageDetectionService;

    public SpeechToTextService(OpenAiClientService openAiClientService,
                               LanguageDetectionService languageDetectionService) {
        this.openAiClientService = openAiClientService;
        this.languageDetectionService = languageDetectionService;
    }

    public TranscribeResponse transcribe(MultipartFile file, String languageHint) {
        if (!openAiClientService.isConfigured()) {
            String lang = languageDetectionService.normalizeLanguage(languageHint);
            return new TranscribeResponse(
                    "",
                    lang,
                    "MOCK_BROWSER_STT_REQUIRED",
                    "OPENAI_API_KEY is not configured. Use browser Web Speech API microphone recognition in the Local Call Simulator or configure OPENAI_API_KEY for Whisper STT."
            );
        }
        try {
            Map<String, String> result = openAiClientService.transcribeAudio(
                    file.getBytes(),
                    file.getOriginalFilename(),
                    languageHint
            );
            if (result == null) {
                return new TranscribeResponse("", languageDetectionService.normalizeLanguage(languageHint), "STT_ERROR_FALLBACK",
                        "OpenAI STT call failed. Please retry or type your message.");
            }
            String text = result.getOrDefault("text", "");
            String detected = languageDetectionService.detect(text, languageHint).language();
            return new TranscribeResponse(text, detected, "OPENAI_WHISPER", "Transcribed via OpenAI Whisper");
        } catch (IOException e) {
            return new TranscribeResponse("", languageDetectionService.normalizeLanguage(languageHint), "STT_IO_ERROR",
                    "Could not read uploaded audio: " + e.getMessage());
        }
    }
}

