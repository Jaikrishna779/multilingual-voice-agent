package com.voiceagent.controller;

import com.voiceagent.ai.OpenAiClientService;
import com.voiceagent.analytics.AnalyticsService;
import com.voiceagent.dto.ApiDtos.DashboardOverviewResponse;
import com.voiceagent.entity.AuditLog;
import com.voiceagent.repository.BusinessProfileRepository;
import com.voiceagent.service.AuditService;
import com.voiceagent.telephony.TelephonyService;
import com.voiceagent.util.TenantContextUtil;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final AnalyticsService analyticsService;
    private final com.voiceagent.ai.SarvamLlmClientService sarvamLlmClientService;
    private final OpenAiClientService openAiClientService;
    private final TelephonyService telephonyService;
    private final BusinessProfileRepository businessProfileRepository;
    private final AuditService auditService;
    private final TenantContextUtil tenantContextUtil;

    public DashboardController(AnalyticsService analyticsService,
                               com.voiceagent.ai.SarvamLlmClientService sarvamLlmClientService,
                               OpenAiClientService openAiClientService,
                               TelephonyService telephonyService,
                               BusinessProfileRepository businessProfileRepository,
                               AuditService auditService,
                               TenantContextUtil tenantContextUtil) {
        this.analyticsService = analyticsService;
        this.sarvamLlmClientService = sarvamLlmClientService;
        this.openAiClientService = openAiClientService;
        this.telephonyService = telephonyService;
        this.businessProfileRepository = businessProfileRepository;
        this.auditService = auditService;
        this.tenantContextUtil = tenantContextUtil;
    }

    @GetMapping("/overview")
    public DashboardOverviewResponse overview() {
        return analyticsService.getOverview();
    }

    @GetMapping("/settings")
    public Map<String, Object> settings() {
        Long tenantId = tenantContextUtil.getCurrentTenantId();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("ai", Map.of(
                "sarvamLlmConfigured", sarvamLlmClientService.isConfigured(),
                "sarvamLlmModel", sarvamLlmClientService.getModel(),
                "openAiConfigured", openAiClientService.isConfigured(),
                "mode", sarvamLlmClientService.isConfigured() ? "SARVAM_LLM"
                        : (openAiClientService.isConfigured() ? "CONFIGURED_OPENAI" : "LOCAL_MOCK_AI"),
                "model", sarvamLlmClientService.isConfigured() ? sarvamLlmClientService.getModel() : openAiClientService.getModel(),
                "sttModel", openAiClientService.getSttModel(),
                "ttsModel", openAiClientService.getTtsModel(),
                "ttsVoice", openAiClientService.getTtsVoice()
        ));
        res.put("telephony", Map.of(
                "activeProvider", telephonyService.getActiveProviderType().name(),
                "allowRealCalls", telephonyService.isAllowRealCalls(),
                "providers", telephonyService.getAllCapabilities()
        ));
        res.put("languages", List.of(
                Map.of("code", "en-IN", "name", "English (India)", "textSupported", true, "note", "Broad STT/TTS support across browsers & providers"),
                Map.of("code", "te-IN", "name", "Telugu (India)", "textSupported", true, "note", "Verify installed browser voice or OpenAI/external STT+TTS for voice synthesis"),
                Map.of("code", "hi-IN", "name", "Hindi (India)", "textSupported", true, "note", "Verify installed browser voice or OpenAI/external STT+TTS for voice synthesis")
        ));
        res.put("businesses", businessProfileRepository.findByTenantId(tenantId).stream().map(bp -> Map.of(
                "id", bp.getId(),
                "businessType", bp.getBusinessType().name(),
                "businessName", bp.getBusinessName(),
                "tagline", bp.getTagline() != null ? bp.getTagline() : "",
                "supportPhone", bp.getSupportPhone() != null ? bp.getSupportPhone() : "",
                "defaultLanguage", bp.getDefaultLanguage(),
                "businessHours", bp.getBusinessHours() != null ? bp.getBusinessHours() : "",
                "transferPhone", bp.getTransferPhone() != null ? bp.getTransferPhone() : ""
        )).toList());
        res.put("securityNotice", "Secret API keys are never returned or displayed by the backend.");
        return res;
    }

    @PostMapping("/test-connection")
    public Map<String, Object> testConnection(@RequestBody Map<String, String> req) {
        String target = req.getOrDefault("target", "openai").toLowerCase();
        return switch (target) {
            case "openai" -> Map.of(
                    "target", "openai",
                    "ok", true,
                    "configured", openAiClientService.isConfigured(),
                    "message", openAiClientService.isConfigured()
                            ? "OPENAI_API_KEY is present. Live model configured: " + openAiClientService.getModel()
                            : "OPENAI_API_KEY is not set. Running transparently in LOCAL_MOCK_AI mode."
            );
            case "twilio" -> {
                var caps = telephonyService.getProvider(com.voiceagent.entity.Enums.TelephonyProviderType.TWILIO).getCapabilities();
                yield Map.of("target", "twilio", "ok", Boolean.TRUE.equals(caps.get("configured")), "capabilities", caps,
                        "message", Boolean.TRUE.equals(caps.get("configured")) ? "Twilio credentials detected." : "Twilio credentials missing in environment.");
            }
            case "exotel" -> {
                var caps = telephonyService.getProvider(com.voiceagent.entity.Enums.TelephonyProviderType.EXOTEL).getCapabilities();
                yield Map.of("target", "exotel", "ok", Boolean.TRUE.equals(caps.get("configured")), "capabilities", caps,
                        "message", Boolean.TRUE.equals(caps.get("configured")) ? "Exotel credentials detected." : "Exotel credentials missing in environment.");
            }
            default -> Map.of("target", "simulator", "ok", true, "configured", true,
                    "message", "Local Voice Call Simulator is ready. No external credentials required.");
        };
    }

    @GetMapping("/audit-logs")
    public List<Map<String, Object>> auditLogs() {
        return auditService.getRecentLogs().stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("actor", a.getActor());
            m.put("action", a.getAction());
            m.put("resourceType", a.getResourceType());
            m.put("resourceId", a.getResourceId());
            m.put("businessType", a.getBusinessType());
            m.put("details", a.getDetails());
            m.put("createdAt", a.getCreatedAt());
            return m;
        }).toList();
    }
}

