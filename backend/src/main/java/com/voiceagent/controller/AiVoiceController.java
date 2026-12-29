package com.voiceagent.controller;

import com.voiceagent.ai.AIConversationService;
import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.voice.conversation.LanguageDetectionService;
import com.voiceagent.voice.stt.SpeechToTextService;
import com.voiceagent.voice.tts.TextToSpeechService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ai")
public class AiVoiceController {

    private final AIConversationService conversationService;
    private final LanguageDetectionService languageDetectionService;
    private final SpeechToTextService speechToTextService;
    private final TextToSpeechService textToSpeechService;
    private final com.voiceagent.ai.SarvamLlmClientService sarvamLlmClientService;
    private final boolean bankingOnlyMode;

    public AiVoiceController(AIConversationService conversationService,
                             LanguageDetectionService languageDetectionService,
                             SpeechToTextService speechToTextService,
                             TextToSpeechService textToSpeechService,
                             com.voiceagent.ai.SarvamLlmClientService sarvamLlmClientService,
                             @org.springframework.beans.factory.annotation.Value("${app.ai.banking-only-mode:true}") boolean bankingOnlyMode) {
        this.conversationService = conversationService;
        this.languageDetectionService = languageDetectionService;
        this.speechToTextService = speechToTextService;
        this.textToSpeechService = textToSpeechService;
        this.sarvamLlmClientService = sarvamLlmClientService;
        this.bankingOnlyMode = bankingOnlyMode;
    }

    @PostMapping("/chat")
    public AiChatResponse chat(@Valid @RequestBody AiChatRequest req) {
        return conversationService.processMessage(req);
    }

    @PostMapping("/detect-language")
    public LanguageDetectResponse detectLanguage(@Valid @RequestBody LanguageDetectRequest req) {
        return languageDetectionService.detect(req.text(), req.fallbackLanguage());
    }

    @PostMapping("/voice/transcribe")
    public TranscribeResponse transcribe(@RequestParam("file") MultipartFile file,
                                         @RequestParam(required = false, defaultValue = "en-IN") String language) {
        return speechToTextService.transcribe(file, language);
    }

    @PostMapping("/voice/synthesize")
    public SynthesizeResponse synthesize(@Valid @RequestBody SynthesizeRequest req,
                                         @RequestParam(required = false) String format,
                                         @RequestParam(required = false) Double pace) {
        return textToSpeechService.synthesize(req, format, pace);
    }

    @PostMapping("/voice/stream")
    public org.springframework.http.ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> stream(
            @Valid @RequestBody SynthesizeRequest req,
            @RequestParam(required = false, defaultValue = "mp3") String format,
            @RequestParam(required = false) Double pace) {
        if (!textToSpeechService.isSarvamStreamingAvailable()) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        String mimeType = textToSpeechService.getMimeTypeForCodec(format);
        org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody body = outputStream -> {
            try {
                textToSpeechService.streamSarvamAudio(req.text(), req.language(), req.voice(), format, pace, outputStream);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new java.io.IOException("Audio streaming interrupted", e);
            }
        };
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(mimeType))
                .body(body);
    }

    @GetMapping("/voice/status")
    public java.util.Map<String, Object> voiceStatus() {
        java.util.Map<String, Object> status = new java.util.LinkedHashMap<>(textToSpeechService.getProviderStatus());
        status.put("sarvamLlmConfigured", sarvamLlmClientService.isConfigured());
        status.put("sarvamLlmModel", sarvamLlmClientService.getModel());
        status.put("activeLlmProvider", sarvamLlmClientService.isConfigured() ? "SARVAM_LLM" : "MOCK_LOCAL_AI");
        status.put("bankingOnlyMode", bankingOnlyMode);
        status.put("activeDomain", bankingOnlyMode ? "ABC_BANK" : "MULTI_DOMAIN");
        return status;
    }
}

