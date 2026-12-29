package com.voiceagent.call;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.customer.CustomerService;
import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.entity.*;
import com.voiceagent.exception.BadRequestException;
import com.voiceagent.exception.ForbiddenOperationException;
import com.voiceagent.exception.ResourceNotFoundException;
import com.voiceagent.repository.*;
import com.voiceagent.service.AuditService;
import com.voiceagent.telephony.TelephonyProvider;
import com.voiceagent.telephony.TelephonyService;
import com.voiceagent.util.TenantContextUtil;
import com.voiceagent.voice.conversation.LanguageDetectionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CallService {

    private final CallRecordRepository callRecordRepository;
    private final CallSessionRepository callSessionRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final AiAgentRepository aiAgentRepository;
    private final CallConsentRepository callConsentRepository;
    private final CustomerService customerService;
    private final TelephonyService telephonyService;
    private final LanguageDetectionService languageDetectionService;
    private final TenantContextUtil tenantContextUtil;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Value("${app.telephony.daily-limit-per-tenant:100}")
    private int dailyOutgoingLimit;

    public CallService(CallRecordRepository callRecordRepository,
                       CallSessionRepository callSessionRepository,
                       ConversationRepository conversationRepository,
                       ConversationMessageRepository messageRepository,
                       AiAgentRepository aiAgentRepository,
                       CallConsentRepository callConsentRepository,
                       CustomerService customerService,
                       TelephonyService telephonyService,
                       LanguageDetectionService languageDetectionService,
                       TenantContextUtil tenantContextUtil,
                       AuditService auditService,
                       ObjectMapper objectMapper) {
        this.callRecordRepository = callRecordRepository;
        this.callSessionRepository = callSessionRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.aiAgentRepository = aiAgentRepository;
        this.callConsentRepository = callConsentRepository;
        this.customerService = customerService;
        this.telephonyService = telephonyService;
        this.languageDetectionService = languageDetectionService;
        this.tenantContextUtil = tenantContextUtil;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CallDetailDto startIncomingCall(IncomingCallRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        String lang = languageDetectionService.normalizeLanguage(req.language());
        Enums.TelephonyProviderType providerType = req.provider() != null ? req.provider() : Enums.TelephonyProviderType.SIMULATOR;
        AiAgent agent = resolveAgent(tenant.getId(), req.agentId(), req.businessType());
        Customer customer = customerService.findOrCreate(tenant, req.customerName(), req.customerPhone().trim(), req.businessType(), lang);

        String callSid = (providerType == Enums.TelephonyProviderType.SIMULATOR ? "SIM-IN-" : providerType.name() + "-IN-")
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        CallRecord call = createCallAndSession(tenant, customer, agent, callSid, req.customerPhone().trim(),
                req.businessType(), Enums.CallDirection.INCOMING, providerType, lang,
                "Incoming customer enquiry", null);

        String greeting = pickGreeting(agent, lang, Enums.CallDirection.INCOMING, null);
        Conversation conv = conversationRepository.findByCallRecordId(call.getId()).orElseThrow();
        ConversationMessage msg = new ConversationMessage();
        msg.setConversation(conv);
        msg.setRole(Enums.MessageRole.ASSISTANT);
        msg.setLanguage(lang);
        msg.setContent(greeting);
        msg.setDetectedIntent("GREETING_INCOMING");
        msg.setProviderMode(providerType == Enums.TelephonyProviderType.SIMULATOR ? "MOCK_SIMULATOR" : providerType.name());
        messageRepository.save(msg);

        auditService.log("INCOMING_CALL_STARTED", "CALL_RECORD", call.getCallSid(), call.getBusinessType().name(),
                "Started incoming call via " + providerType + " (" + lang + ")");
        return getCallDetail(call.getId());
    }

    @Transactional
    public CallDetailDto startOutgoingCall(OutgoingCallRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        String phone = req.customerPhone().trim();
        String lang = languageDetectionService.normalizeLanguage(req.language());

        // Check Do-Not-Call / Opt-out registry
        Optional<CallConsent> consentOpt = callConsentRepository
                .findByTenantIdAndPhoneNumberAndBusinessType(tenant.getId(), phone, req.businessType());
        if (consentOpt.isPresent() && Boolean.TRUE.equals(consentOpt.get().getDoNotCall())) {
            auditService.log("OUTGOING_BLOCKED_DNC", "CALL_CONSENT", phone, req.businessType().name(),
                    "Blocked outgoing call because number is on Do-Not-Call registry");
            throw new ForbiddenOperationException("Cannot place outgoing call: phone number is opted out (Do-Not-Call registry).");
        }

        // Enforce consent verification for real calls (and require flag or DB consent for outgoing)
        boolean dbConsent = consentOpt.isPresent() && Boolean.TRUE.equals(consentOpt.get().getConsentGiven());
        if (!req.simulatorMode() && !(req.consentVerified() && dbConsent)) {
            auditService.log("OUTGOING_BLOCKED_NO_CONSENT", "CALL_CONSENT", phone, req.businessType().name(),
                    "Blocked real outgoing call without verified customer consent");
            throw new ForbiddenOperationException("Real outgoing calls require verified customer consent in the consent registry.");
        }

        // Enforce daily calling limit
        long todayCount = callRecordRepository.countByTenantIdAndDirectionAndCreatedAtAfter(
                tenant.getId(), Enums.CallDirection.OUTGOING, LocalDate.now().atStartOfDay());
        if (todayCount >= dailyOutgoingLimit) {
            throw new BadRequestException("Daily outgoing calling limit (" + dailyOutgoingLimit + ") reached for this tenant.");
        }

        Enums.TelephonyProviderType providerType = req.simulatorMode()
                ? Enums.TelephonyProviderType.SIMULATOR
                : (req.provider() != null ? req.provider() : telephonyService.getActiveProviderType());

        TelephonyProvider provider = telephonyService.getProvider(providerType);
        if (providerType != Enums.TelephonyProviderType.SIMULATOR && (!telephonyService.isAllowRealCalls() || !provider.isConfigured())) {
            throw new BadRequestException("Real outgoing calls via " + providerType +
                    " are disabled or missing credentials. Enable OUTGOING_ALLOW_REAL_CALLS=true and configure provider keys, or use Local Simulator mode.");
        }

        String callSid = provider.initiateOutgoingCall(phone, null, lang, req.purpose());
        AiAgent agent = resolveAgent(tenant.getId(), req.agentId(), req.businessType());
        Customer customer = customerService.findOrCreate(tenant, req.customerName(), phone, req.businessType(), lang);

        CallRecord call = createCallAndSession(tenant, customer, agent, callSid, phone,
                req.businessType(), Enums.CallDirection.OUTGOING, providerType, lang,
                req.purpose() != null ? req.purpose() : "Authorized follow-up call", req.scheduledAt());

        String greeting = pickGreeting(agent, lang, Enums.CallDirection.OUTGOING, req.purpose());
        Conversation conv = conversationRepository.findByCallRecordId(call.getId()).orElseThrow();
        ConversationMessage msg = new ConversationMessage();
        msg.setConversation(conv);
        msg.setRole(Enums.MessageRole.ASSISTANT);
        msg.setLanguage(lang);
        msg.setContent(greeting);
        msg.setDetectedIntent("GREETING_OUTGOING");
        msg.setProviderMode(providerType == Enums.TelephonyProviderType.SIMULATOR ? "MOCK_SIMULATOR" : providerType.name());
        messageRepository.save(msg);

        auditService.log("OUTGOING_CALL_INITIATED", "CALL_RECORD", call.getCallSid(), call.getBusinessType().name(),
                "Outgoing call via " + providerType + " to " + phone + " (simulator=" + req.simulatorMode() + ")");
        return getCallDetail(call.getId());
    }

    @Transactional
    public CallRecordDto endCall(Long id, String reason) {
        CallRecord call = callRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Call not found: " + id));
        if (call.getStatus() != Enums.CallStatus.COMPLETED && call.getStatus() != Enums.CallStatus.TRANSFERRED) {
            call.setStatus(Enums.CallStatus.COMPLETED);
        }
        call.setEndedAt(LocalDateTime.now());
        if (call.getStartedAt() != null) {
            long secs = Math.max(1, Duration.between(call.getStartedAt(), call.getEndedAt()).getSeconds());
            call.setDurationSeconds((int) secs);
        }
        if (reason != null && !reason.isBlank()) {
            call.setCallResult(reason);
        } else if (call.getCallResult() == null) {
            call.setCallResult("Ended by operator/caller");
        }
        callRecordRepository.save(call);

        callSessionRepository.findByCallRecordId(call.getId()).ifPresent(s -> {
            s.setActive(false);
            callSessionRepository.save(s);
        });
        conversationRepository.findByCallRecordId(call.getId()).ifPresent(c -> {
            c.setStatus(Enums.ConversationStatus.CLOSED);
            conversationRepository.save(c);
        });
        telephonyService.getProvider(call.getProvider()).terminateCall(call.getCallSid());
        auditService.log("CALL_ENDED", "CALL_RECORD", call.getCallSid(), call.getBusinessType().name(), call.getCallResult());
        return toDto(call);
    }

    @Transactional
    public CallRecordDto transferCall(Long id, String target) {
        CallRecord call = callRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Call not found: " + id));
        String destination = (target != null && !target.isBlank())
                ? target
                : (call.getBusinessType() == Enums.BusinessType.BANKING ? "+91-40-4000-1099" : "+91-40-4000-2099");
        call.setStatus(Enums.CallStatus.TRANSFERRED);
        call.setTransferTarget(destination);
        call.setCallResult("Escalated to human representative: " + destination);
        callRecordRepository.save(call);
        telephonyService.getProvider(call.getProvider()).transferToHuman(call.getCallSid(), destination);
        auditService.log("CALL_TRANSFERRED", "CALL_RECORD", call.getCallSid(), call.getBusinessType().name(), "Transferred to " + destination);
        return toDto(call);
    }

    @Transactional
    public CallRecordDto verifyBankingAuthForCall(Long id) {
        CallRecord call = callRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Call not found: " + id));
        CallSession session = callSessionRepository.findByCallRecordId(call.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Session not found for call: " + id));
        session.setAuthVerified(true);
        session.setAuthVerifiedAt(LocalDateTime.now());
        callSessionRepository.save(session);
        auditService.log("CALL_BANKING_AUTH_VERIFIED", "CALL_SESSION", call.getCallSid(), "BANKING",
                "Simulated approved bank authentication completed in local environment");
        return toDto(call);
    }

    public List<CallRecordDto> listCalls(Enums.BusinessType businessType, Enums.CallDirection direction,
                                         String language, Enums.CallStatus status, boolean activeOnly) {
        Long tenantId = tenantContextUtil.getCurrentTenantId();
        List<CallRecord> list;
        if (activeOnly) {
            list = callRecordRepository.findByTenantIdAndStatusInOrderByCreatedAtDesc(
                    tenantId, List.of(Enums.CallStatus.INITIATED, Enums.CallStatus.RINGING, Enums.CallStatus.IN_PROGRESS));
        } else {
            list = callRecordRepository.filterCalls(
                    tenantId, businessType, direction,
                    (language != null && !language.isBlank()) ? language : null,
                    status
            );
        }
        return list.stream().map(this::toDto).toList();
    }

    public CallDetailDto getCallDetail(Long id) {
        CallRecord call = callRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Call not found: " + id));
        List<CallMessageDto> msgs = conversationRepository.findByCallRecordId(call.getId())
                .map(conv -> messageRepository.findByConversationIdOrderByCreatedAtAsc(conv.getId()).stream()
                        .map(m -> new CallMessageDto(m.getId(), m.getRole(), m.getLanguage(), m.getContent(),
                                m.getDetectedIntent(), m.getConfidence(), m.getProviderMode(), m.getCreatedAt()))
                        .toList())
                .orElse(List.of());
        Map<String, Object> ctx = callSessionRepository.findByCallRecordId(call.getId())
                .map(s -> {
                    try {
                        return objectMapper.readValue(s.getContextJson(), new TypeReference<Map<String, Object>>() {});
                    } catch (Exception e) {
                        return new HashMap<String, Object>();
                    }
                })
                .orElse(Map.of());
        return new CallDetailDto(toDto(call), msgs, ctx);
    }

    public List<CallConsent> listConsents() {
        return callConsentRepository.findByTenantIdOrderByUpdatedAtDesc(tenantContextUtil.getCurrentTenantId());
    }

    @Transactional
    public CallConsent upsertConsent(ConsentUpsertRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        CallConsent cc = callConsentRepository
                .findByTenantIdAndPhoneNumberAndBusinessType(tenant.getId(), req.phoneNumber().trim(), req.businessType())
                .orElseGet(CallConsent::new);
        cc.setTenant(tenant);
        cc.setPhoneNumber(req.phoneNumber().trim());
        cc.setBusinessType(req.businessType());
        cc.setConsentGiven(req.consentGiven() && !req.doNotCall());
        cc.setDoNotCall(req.doNotCall());
        cc.setConsentSource(req.consentSource() != null ? req.consentSource() : "ADMIN_UI");
        cc.setNotes(req.notes());
        if (cc.getConsentGiven()) cc.setConsentedAt(LocalDateTime.now());
        if (cc.getDoNotCall()) cc.setOptedOutAt(LocalDateTime.now());
        cc = callConsentRepository.save(cc);
        auditService.log("CONSENT_UPDATED", "CALL_CONSENT", cc.getPhoneNumber(), cc.getBusinessType().name(),
                "consent=" + cc.getConsentGiven() + ", dnc=" + cc.getDoNotCall());
        return cc;
    }

    private CallRecord createCallAndSession(Tenant tenant, Customer customer, AiAgent agent, String callSid,
                                            String phone, Enums.BusinessType biz, Enums.CallDirection dir,
                                            Enums.TelephonyProviderType provider, String lang, String purpose,
                                            LocalDateTime scheduledAt) {
        CallRecord call = new CallRecord();
        call.setTenant(tenant);
        call.setCallSid(callSid);
        call.setCustomer(customer);
        call.setAgent(agent);
        call.setCustomerPhone(phone);
        call.setBusinessType(biz);
        call.setDirection(dir);
        call.setProvider(provider);
        call.setModeLabel(provider == Enums.TelephonyProviderType.SIMULATOR ? "MOCK_SIMULATOR" : "LIVE_" + provider.name());
        call.setLanguage(lang);
        call.setStatus(Enums.CallStatus.IN_PROGRESS);
        call.setPurpose(purpose);
        call.setScheduledAt(scheduledAt);
        call.setStartedAt(LocalDateTime.now());
        call = callRecordRepository.save(call);

        CallSession session = new CallSession();
        session.setTenant(tenant);
        session.setCallRecord(call);
        session.setSessionToken("SES-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        session.setCurrentLanguage(lang);
        session.setAuthVerified(false);
        session.setContextJson("{}");
        session.setActive(true);
        callSessionRepository.save(session);

        Conversation conv = new Conversation();
        conv.setTenant(tenant);
        conv.setCallRecord(call);
        conv.setCustomer(customer);
        conv.setAgent(agent);
        conv.setBusinessType(biz);
        conv.setLanguage(lang);
        conv.setStatus(Enums.ConversationStatus.ACTIVE);
        conversationRepository.save(conv);
        return call;
    }

    private AiAgent resolveAgent(Long tenantId, Long agentId, Enums.BusinessType biz) {
        if (agentId != null) {
            return aiAgentRepository.findById(agentId)
                    .orElseThrow(() -> new ResourceNotFoundException("AI agent not found: " + agentId));
        }
        return aiAgentRepository.findFirstByTenantIdAndBusinessTypeAndEnabledTrue(tenantId, biz)
                .orElseThrow(() -> new BadRequestException("No enabled AI agent found for " + biz));
    }

    private String pickGreeting(AiAgent agent, String lang, Enums.CallDirection dir, String purpose) {
        if (dir == Enums.CallDirection.OUTGOING) {
            String brand = agent.getBusinessType() == Enums.BusinessType.BANKING ? "ABC Bank" : "ABC Properties";
            String purposeText = (purpose != null && !purpose.isBlank()) ? " regarding " + purpose : "";
            return switch (lang) {
                case "te-IN" -> "నమస్కారం! నేను " + brand + " AI అసిస్టెంట్‌ను. మీకు ఇప్పుడు మాట్లాడటం సౌకర్యంగా ఉందా?";
                case "hi-IN" -> "नमस्ते! मैं " + brand + " का AI असिस्टेंट हूँ। क्या अभी बात करना आपके लिए सुविधाजनक है?";
                default -> "Hello, I am the AI assistant from " + brand + purposeText + ". Is this a convenient time to speak?";
            };
        }
        return switch (lang) {
            case "te-IN" -> agent.getGreetingTe() != null ? agent.getGreetingTe() : agent.getGreetingEn();
            case "hi-IN" -> agent.getGreetingHi() != null ? agent.getGreetingHi() : agent.getGreetingEn();
            default -> agent.getGreetingEn();
        };
    }

    public CallRecordDto toDto(CallRecord c) {
        Boolean authVerified = callSessionRepository.findByCallRecordId(c.getId())
                .map(CallSession::getAuthVerified).orElse(false);
        return new CallRecordDto(
                c.getId(), c.getCallSid(),
                c.getCustomer() != null ? c.getCustomer().getId() : null,
                c.getCustomer() != null ? c.getCustomer().getFullName() : null,
                c.getCustomerPhone(),
                c.getAgent() != null ? c.getAgent().getId() : null,
                c.getAgent() != null ? c.getAgent().getName() : null,
                c.getBusinessType(), c.getDirection(), c.getProvider(),
                c.getModeLabel(), c.getLanguage(), c.getStatus(),
                c.getPurpose(), c.getCallResult(), c.getTransferTarget(),
                c.getRetryCount(), c.getStartedAt(), c.getEndedAt(),
                c.getDurationSeconds(), c.getCreatedAt(), authVerified
        );
    }
}

