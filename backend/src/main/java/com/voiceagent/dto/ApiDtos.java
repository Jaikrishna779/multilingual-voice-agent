package com.voiceagent.dto;

import com.voiceagent.entity.Enums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class ApiDtos {

    public record DashboardOverviewResponse(
            long totalCalls,
            long incomingCalls,
            long outgoingCalls,
            long answeredCalls,
            long missedCalls,
            long activeCalls,
            long totalCustomers,
            long bankingEnquiries,
            long realEstateEnquiries,
            long openComplaints,
            long scheduledAppointments,
            long totalProperties,
            Map<String, Long> callsByLanguage,
            Map<String, Long> callsByStatus,
            List<CallRecordDto> recentCalls
    ) {}

    public record AgentDto(
            Long id,
            String agentCode,
            String name,
            Enums.BusinessType businessType,
            String businessName,
            String description,
            String defaultLanguage,
            String supportedLanguages,
            String voiceName,
            String greetingEn,
            String greetingTe,
            String greetingHi,
            String systemPromptOverride,
            BigDecimal temperature,
            Integer maxTokens,
            Boolean enabled
    ) {}

    public record AgentUpsertRequest(
            @NotBlank String name,
            @NotNull Enums.BusinessType businessType,
            String description,
            String defaultLanguage,
            String supportedLanguages,
            String voiceName,
            String greetingEn,
            String greetingTe,
            String greetingHi,
            String systemPromptOverride,
            BigDecimal temperature,
            Integer maxTokens,
            Boolean enabled
    ) {}

    public record CustomerDto(
            Long id,
            String fullName,
            String phoneNumber,
            String email,
            Enums.BusinessType businessCategory,
            String preferredLanguage,
            String requirements,
            Enums.LeadStatus leadStatus,
            Boolean verifiedForBanking,
            LocalDateTime createdAt
    ) {}

    public record CustomerCreateRequest(
            @NotBlank String fullName,
            @NotBlank String phoneNumber,
            String email,
            @NotNull Enums.BusinessType businessCategory,
            String preferredLanguage,
            String requirements,
            Enums.LeadStatus leadStatus
    ) {}

    public record CallRecordDto(
            Long id,
            String callSid,
            Long customerId,
            String customerName,
            String customerPhone,
            Long agentId,
            String agentName,
            Enums.BusinessType businessType,
            Enums.CallDirection direction,
            Enums.TelephonyProviderType provider,
            String modeLabel,
            String language,
            Enums.CallStatus status,
            String purpose,
            String callResult,
            String transferTarget,
            Integer retryCount,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            Integer durationSeconds,
            LocalDateTime createdAt,
            Boolean authVerified
    ) {}

    public record IncomingCallRequest(
            @NotBlank String customerPhone,
            @NotNull Enums.BusinessType businessType,
            String language,
            Long agentId,
            Enums.TelephonyProviderType provider,
            String customerName
    ) {}

    public record OutgoingCallRequest(
            @NotBlank String customerPhone,
            @NotNull Enums.BusinessType businessType,
            String language,
            Long agentId,
            String purpose,
            Enums.TelephonyProviderType provider,
            boolean consentVerified,
            boolean simulatorMode,
            String customerName,
            LocalDateTime scheduledAt
    ) {}

    public record CallMessageDto(
            Long id,
            Enums.MessageRole role,
            String language,
            String content,
            String detectedIntent,
            BigDecimal confidence,
            String providerMode,
            LocalDateTime createdAt
    ) {}

    public record CallDetailDto(
            CallRecordDto call,
            List<CallMessageDto> messages,
            Map<String, Object> sessionContext
    ) {}

    public record AiChatRequest(
            Long callId,
            @NotBlank String message,
            Enums.BusinessType businessType,
            String preferredLanguage,
            Boolean manualLanguageOverride,
            String customerPhone,
            Boolean authVerified
    ) {}

    public record AiChatResponse(
            Long callId,
            Long conversationId,
            String reply,
            String detectedLanguage,
            String responseLanguage,
            String intent,
            double confidence,
            String providerMode,
            boolean requiresHumanTransfer,
            String transferTarget,
            boolean requiresAuth,
            boolean shouldEndCall,
            boolean languageSwitched,
            List<Map<String, Object>> structuredData,
            String verificationSource,
            Map<String, Object> diagnostics
    ) {
        public AiChatResponse(Long callId, Long conversationId, String reply, String detectedLanguage,
                              String responseLanguage, String intent, double confidence, String providerMode,
                              boolean requiresHumanTransfer, String transferTarget, boolean requiresAuth,
                              boolean shouldEndCall, boolean languageSwitched, List<Map<String, Object>> structuredData) {
            this(callId, conversationId, reply, detectedLanguage, responseLanguage, intent, confidence,
                    providerMode, requiresHumanTransfer, transferTarget, requiresAuth, shouldEndCall,
                    languageSwitched, structuredData, "GENERAL_INFORMATIONAL", Map.of());
        }
    }

    public record LanguageDetectRequest(@NotBlank String text, String fallbackLanguage) {}
    public record LanguageDetectResponse(String language, String languageName, double confidence, String method) {}

    public record SynthesizeRequest(@NotBlank String text, String language, String voice) {}
    public record SynthesizeResponse(String providerMode, String language, String voice, String mimeType, String audioBase64, boolean browserTtsFallback, String message) {}

    public record TranscribeResponse(String text, String detectedLanguage, String providerMode, String message) {}

    public record PropertyDto(
            Long id,
            String propertyCode,
            String title,
            String propertyType,
            Integer bedrooms,
            Integer bathrooms,
            Integer areaSqft,
            String location,
            String city,
            BigDecimal priceInr,
            String priceDisplay,
            Enums.AvailabilityStatus availabilityStatus,
            Integer unitsAvailable,
            String amenities,
            String specifications,
            String reraId,
            String possessionDate
    ) {}

    public record PropertyCreateRequest(
            @NotBlank String title,
            @NotBlank String propertyType,
            @NotNull Integer bedrooms,
            Integer bathrooms,
            @NotNull Integer areaSqft,
            @NotBlank String location,
            String city,
            @NotNull BigDecimal priceInr,
            String priceDisplay,
            Enums.AvailabilityStatus availabilityStatus,
            Integer unitsAvailable,
            String amenities,
            String specifications,
            String reraId,
            String possessionDate
    ) {}

    public record PropertyLeadRequest(
            Long callId,
            @NotBlank String customerName,
            @NotBlank String phoneNumber,
            String preferredLocation,
            String propertyType,
            BigDecimal budgetMinInr,
            BigDecimal budgetMaxInr,
            Integer bedrooms,
            LocalDate preferredSiteVisitDate,
            String requirements,
            Enums.LeadStatus leadStatus
    ) {}

    public record AppointmentRequest(
            Long propertyId,
            Long leadId,
            Long callId,
            Enums.BusinessType businessType,
            @NotBlank String customerName,
            @NotBlank String phoneNumber,
            @NotNull LocalDate appointmentDate,
            @NotBlank String appointmentTime,
            String location,
            String notes
    ) {}

    public record ComplaintCreateRequest(
            Long customerId,
            Long callId,
            Enums.BusinessType businessType,
            @NotBlank String category,
            @NotBlank String description,
            Enums.ComplaintPriority priority
    ) {}

    public record ConsentUpsertRequest(
            @NotBlank String phoneNumber,
            @NotNull Enums.BusinessType businessType,
            boolean consentGiven,
            boolean doNotCall,
            String consentSource,
            String notes
    ) {}

    public record BankingKnowledgeRequest(
            @NotBlank String category,
            @NotBlank String topicKey,
            @NotBlank String title,
            String keywords,
            @NotBlank String contentEn,
            String contentTe,
            String contentHi,
            String sourceLabel,
            Boolean requiresAuth,
            Boolean requiresBranchConfirmation,
            Boolean enabled
    ) {}
}

