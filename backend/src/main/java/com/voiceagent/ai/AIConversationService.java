package com.voiceagent.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voiceagent.ai.banking.BankingAgentPrompt;
import com.voiceagent.ai.realestate.RealEstateAgentPrompt;
import com.voiceagent.banking.BankingKnowledgeService;
import com.voiceagent.banking.MockBankingApiService;
import com.voiceagent.dto.ApiDtos.*;
import com.voiceagent.entity.*;
import com.voiceagent.exception.ForbiddenOperationException;
import com.voiceagent.realestate.RealEstateService;
import com.voiceagent.repository.*;
import com.voiceagent.service.AuditService;
import com.voiceagent.util.TenantContextUtil;
import com.voiceagent.voice.conversation.LanguageDetectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AIConversationService {

    private static final Logger log = LoggerFactory.getLogger(AIConversationService.class);

    private static final Pattern SENSITIVE_SECRET_PATTERN = Pattern.compile(
            "\\b(otp|pin|cvv|password|card number|debit card|credit card)\\b.{0,12}\\d{3,}|\\b\\d{12,16}\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern BUDGET_LAKH_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(lakh|lakhs|lac|lacs|లక్ష|లక్షలు|लाख)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_CR_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(cr|crore|crores|కోటి|కోట్లు|करोड़)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BHK_PATTERN = Pattern.compile("([1234])\\s*bhk", Pattern.CASE_INSENSITIVE);

    private static final List<String> KNOWN_LOCATIONS = List.of(
            "Kukatpally", "Gachibowli", "Madhapur", "Kompally", "Miyapur", "Kondapur", "Banjara Hills", "Hitech City"
    );

    private final SarvamLlmClientService sarvamLlmClientService;
    private final OpenAiClientService openAiClientService;
    private final LanguageDetectionService languageDetectionService;
    private final MockBankingApiService bankingService;
    private final BankingKnowledgeService bankingKnowledgeService;
    private final RealEstateService realEstateService;
    private final AiAgentRepository aiAgentRepository;
    private final CallRecordRepository callRecordRepository;
    private final CallSessionRepository callSessionRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository messageRepository;
    private final TenantContextUtil tenantContextUtil;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public AIConversationService(SarvamLlmClientService sarvamLlmClientService,
                                 OpenAiClientService openAiClientService,
                                 LanguageDetectionService languageDetectionService,
                                 MockBankingApiService bankingService,
                                 BankingKnowledgeService bankingKnowledgeService,
                                 RealEstateService realEstateService,
                                 AiAgentRepository aiAgentRepository,
                                 CallRecordRepository callRecordRepository,
                                 CallSessionRepository callSessionRepository,
                                 ConversationRepository conversationRepository,
                                 ConversationMessageRepository messageRepository,
                                 TenantContextUtil tenantContextUtil,
                                 AuditService auditService,
                                 ObjectMapper objectMapper) {
        this.sarvamLlmClientService = sarvamLlmClientService;
        this.openAiClientService = openAiClientService;
        this.languageDetectionService = languageDetectionService;
        this.bankingService = bankingService;
        this.bankingKnowledgeService = bankingKnowledgeService;
        this.realEstateService = realEstateService;
        this.aiAgentRepository = aiAgentRepository;
        this.callRecordRepository = callRecordRepository;
        this.callSessionRepository = callSessionRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.tenantContextUtil = tenantContextUtil;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AiChatResponse processMessage(AiChatRequest request) {
        long startNs = System.nanoTime();
        String llmErrorDetail = null;
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        CallRecord call = request.callId() != null
                ? callRecordRepository.findById(request.callId()).orElse(null)
                : null;
        CallSession session = call != null
                ? callSessionRepository.findByCallRecordId(call.getId()).orElse(null)
                : null;
        Conversation conversation = call != null
                ? conversationRepository.findByCallRecordId(call.getId()).orElse(null)
                : null;

        Enums.BusinessType businessType = call != null
                ? call.getBusinessType()
                : (request.businessType() != null ? request.businessType() : Enums.BusinessType.BANKING);

        String previousLang = session != null
                ? session.getCurrentLanguage()
                : languageDetectionService.normalizeLanguage(request.preferredLanguage());

        LanguageDetectResponse detected = languageDetectionService.detect(request.message(), previousLang);
        boolean manualOverride = Boolean.TRUE.equals(request.manualLanguageOverride());
        String responseLang = manualOverride
                ? languageDetectionService.normalizeLanguage(request.preferredLanguage())
                : detected.language();
        boolean languageSwitched = !Objects.equals(previousLang, responseLang);

        Map<String, Object> ctx = readContext(session);
        boolean authVerified = (session != null && Boolean.TRUE.equals(session.getAuthVerified()))
                || Boolean.TRUE.equals(request.authVerified());

        String lower = request.message() != null ? request.message().toLowerCase(Locale.ROOT).trim() : "";

        // Handle customer confirming secure auth in mock flow
        if (businessType == Enums.BusinessType.BANKING
                && (lower.contains("authentication completed") || lower.contains("verified") || lower.contains("auth complete") || lower.contains("నిర్ధారణ పూర్తయింది") || lower.contains("सत्यापन पूरा"))) {
            authVerified = true;
            if (session != null) {
                session.setAuthVerified(true);
                session.setAuthVerifiedAt(LocalDateTime.now());
            }
            auditService.log("BANKING_AUTH_VERIFIED_SIMULATED", "CALL_SESSION",
                    call != null ? call.getCallSid() : "DIRECT_CHAT", "BANKING",
                    "Customer marked authenticated for mock banking API flow");
        }

        // Save customer message if conversation exists
        if (conversation != null) {
            saveMessage(conversation, Enums.MessageRole.CUSTOMER, detected.language(), request.message(), null, detected.confidence(), "CUSTOMER_INPUT");
        }

        // Capture turn count & previous assistant reply for anti-repetition and context
        List<ConversationMessage> historySnapshot = conversation != null
                ? messageRepository.findByConversationIdOrderByCreatedAtAsc(conversation.getId())
                : List.of();
        int turnCount = Math.max(1, (int) historySnapshot.stream().filter(m -> m.getRole() == Enums.MessageRole.CUSTOMER).count());
        String lastAssistantReply = historySnapshot.stream()
                .filter(m -> m.getRole() == Enums.MessageRole.ASSISTANT)
                .reduce((a, b) -> b)
                .map(ConversationMessage::getContent)
                .orElse("");

        // Retrieve relevant Banking Knowledge Base entries for every banking turn
        List<BankingKnowledgeService.ScoredEntry> retrievedKb = businessType == Enums.BusinessType.BANKING
                ? bankingKnowledgeService.searchRelevant(tenant.getId(), request.message(), 5)
                : List.of();

        // Update session language
        if (session != null) {
            session.setCurrentLanguage(responseLang);
            if (call != null) {
                call.setLanguage(responseLang);
            }
        }

        String customerPhone = call != null ? call.getCustomerPhone()
                : (request.customerPhone() != null ? request.customerPhone() : "+919848000101");

        // Evaluate intent & guardrails
        TurnOutcome outcome;
        if (isNoSpeechOrUnclear(lower)) {
            outcome = handleUnclearSpeech(session, responseLang);
        } else if (businessType == Enums.BusinessType.BANKING && SENSITIVE_SECRET_PATTERN.matcher(request.message()).find()) {
            outcome = handleSensitiveSecretWarning(responseLang);
            auditService.log("SENSITIVE_CREDENTIAL_WARNING", "AI_CONVERSATION",
                    call != null ? call.getCallSid() : "DIRECT_CHAT", "BANKING",
                    "Customer sent sensitive pattern (OTP/PIN/CVV/card); refused to repeat or store.");
        } else if (isHumanTransferRequest(lower)) {
            outcome = handleHumanTransfer(businessType, responseLang, call);
        } else if (isEndCallRequest(lower)) {
            outcome = handleEndCall(businessType, responseLang);
        } else if (businessType == Enums.BusinessType.BANKING) {
            outcome = handleBankingTurn(tenant, call, customerPhone, request.message(), lower, responseLang, authVerified, ctx, conversation, retrievedKb);
        } else {
            outcome = handleRealEstateTurn(tenant, call, customerPhone, request.message(), lower, responseLang, ctx, conversation);
        }

        // Try real LLM (Sarvam AI 105B Conversations primary, OpenAI secondary) unless hard security/silence/transfer block
        String providerMode = "MOCK_LOCAL_AI";
        String finalReply = outcome.reply();
        if (!outcome.skipLlm() && (sarvamLlmClientService.isConfigured() || openAiClientService.isConfigured())) {
            String businessCtx = buildVerifiedLlmContext(tenant, businessType, authVerified, outcome, ctx, retrievedKb, turnCount);
            String systemPrompt = businessType == Enums.BusinessType.BANKING
                    ? BankingAgentPrompt.build(responseLang, businessCtx)
                    : RealEstateAgentPrompt.build(responseLang, businessCtx);

            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", systemPrompt));
            if (!historySnapshot.isEmpty()) {
                int start = Math.max(0, historySnapshot.size() - 16);
                for (int i = start; i < historySnapshot.size(); i++) {
                    ConversationMessage m = historySnapshot.get(i);
                    String r = m.getRole() == Enums.MessageRole.CUSTOMER ? "user" : "assistant";
                    messages.add(Map.of("role", r, "content", m.getContent()));
                }
            } else {
                messages.add(Map.of("role", "user", "content", request.message()));
            }
            AiAgent agent = call != null ? call.getAgent()
                    : aiAgentRepository.findFirstByTenantIdAndBusinessTypeAndEnabledTrue(tenant.getId(), businessType).orElse(null);
            double temp = agent != null && agent.getTemperature() != null ? agent.getTemperature().doubleValue() : 0.3;
            int maxTokens = agent != null && agent.getMaxTokens() != null ? Math.max(agent.getMaxTokens(), 420) : 450;

            boolean usedSarvam = false;
            if (sarvamLlmClientService.isConfigured()) {
                String sessionAffinity = session != null ? session.getSessionToken() : null;
                SarvamLlmClientService.SarvamLlmResult sarvamRes =
                        sarvamLlmClientService.generateChatReply(messages, temp, maxTokens, sessionAffinity);
                if (sarvamRes.success() && sarvamRes.content() != null && !sarvamRes.content().isBlank()) {
                    finalReply = sarvamRes.content().trim();
                    providerMode = "SARVAM_LLM";
                    usedSarvam = true;
                } else {
                    llmErrorDetail = sarvamRes.errorMessage();
                    log.warn("Sarvam LLM unavailable ({}), falling back gracefully.", sarvamRes.errorMessage());
                }
            }
            if (!usedSarvam && openAiClientService.isConfigured()) {
                String llmReply = openAiClientService.generateChatReply(messages, temp, maxTokens);
                if (llmReply != null && !llmReply.isBlank()) {
                    finalReply = llmReply.trim();
                    providerMode = "OPENAI_" + openAiClientService.getModel();
                }
            }
        } else if (!outcome.skipLlm() && !sarvamLlmClientService.isConfigured() && !openAiClientService.isConfigured()) {
            llmErrorDetail = "SARVAM_API_KEY not configured — using local KB-grounded fallback (MOCK_LOCAL_AI).";
        }

        // Anti-repetition guard for local fallback mode so identical answers are never repeated verbatim back-to-back
        if ("MOCK_LOCAL_AI".equals(providerMode) && !outcome.skipLlm()
                && !lastAssistantReply.isBlank() && lastAssistantReply.trim().equals(finalReply.trim())) {
            finalReply = tr(responseLang,
                    "To give you a more specific answer than my previous reply, could you share one extra detail — for example, the account type, card issue, loan amount, transaction UTR, or whether you'd like to speak with a bank officer?",
                    "నా మునుపటి సమాధానం కంటే ఖచ్చితమైన సహాయం అందించడానికి, దయచేసి ఒక్క అదనపు వివరం చెప్పండి — ఉదాహరణకు ఖాతా రకం, కార్డ్ సమస్య, లోన్ మొత్తం, లావాదేవీ UTR లేదా బ్యాంక్ అధికారితో మాట్లాడాలనుకుంటున్నారా?",
                    "मेरे पिछले उत्तर से अधिक सटीक जानकारी देने के लिए कृपया एक अतिरिक्त विवरण बताएं — जैसे खाते का प्रकार, कार्ड समस्या, लोन राशि, लेन-देन UTR या क्या आप बैंक अधिकारी से बात करना चाहते हैं?");
        }

        // Persist session context & AI reply
        if (session != null) {
            writeContext(session, ctx);
            callSessionRepository.save(session);
        }
        if (call != null) {
            if (outcome.requiresHumanTransfer()) {
                call.setStatus(Enums.CallStatus.TRANSFERRED);
                call.setTransferTarget(outcome.transferTarget());
                call.setCallResult("Transferred to human representative: " + outcome.transferTarget());
            } else if (outcome.shouldEndCall()) {
                call.setStatus(Enums.CallStatus.COMPLETED);
                call.setEndedAt(LocalDateTime.now());
                if (call.getStartedAt() != null) {
                    long secs = Math.max(1, java.time.Duration.between(call.getStartedAt(), call.getEndedAt()).getSeconds());
                    call.setDurationSeconds((int) secs);
                }
                call.setCallResult("Completed via AI assistant (" + outcome.intent() + ")");
            } else if (call.getStatus() == Enums.CallStatus.INITIATED || call.getStatus() == Enums.CallStatus.RINGING) {
                call.setStatus(Enums.CallStatus.IN_PROGRESS);
                if (call.getStartedAt() == null) call.setStartedAt(LocalDateTime.now());
            }
            callRecordRepository.save(call);
        }
        if (conversation != null) {
            conversation.setLanguage(responseLang);
            if (outcome.requiresHumanTransfer()) conversation.setStatus(Enums.ConversationStatus.TRANSFERRED);
            else if (outcome.shouldEndCall()) conversation.setStatus(Enums.ConversationStatus.CLOSED);
            conversationRepository.save(conversation);
            saveMessage(conversation, Enums.MessageRole.ASSISTANT, responseLang, finalReply, outcome.intent(), outcome.confidence(), providerMode);
        }

        long processingTimeMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
        String verificationSource = classifyVerificationSource(outcome.intent(), providerMode);
        boolean containsSecret = request.message() != null && SENSITIVE_SECRET_PATTERN.matcher(request.message()).find();
        Map<String, Object> diagnostics = new LinkedHashMap<>();
        diagnostics.put("transcript", containsSecret ? "[REDACTED_SENSITIVE_INPUT]" : request.message());
        diagnostics.put("detectedLanguage", detected.language());
        diagnostics.put("responseLanguage", responseLang);
        diagnostics.put("languageSwitched", languageSwitched);
        diagnostics.put("businessDomain", businessType.name());
        diagnostics.put("intent", outcome.intent());
        diagnostics.put("conversationContext", new LinkedHashMap<>(ctx));
        diagnostics.put("databaseRecordsCount", outcome.structuredData() != null ? outcome.structuredData().size() : 0);
        diagnostics.put("databaseRecordsSummary", summarizeRecords(outcome.structuredData()));
        diagnostics.put("knowledgeCount", retrievedKb.size());
        diagnostics.put("retrievedKnowledgeTopics", retrievedKb.stream()
                .map(se -> se.entry().getTopicKey() + " (" + se.entry().getSourceLabel() + ")")
                .toList());
        diagnostics.put("requiresBranchConfirmation", retrievedKb.stream()
                .anyMatch(se -> Boolean.TRUE.equals(se.entry().getRequiresBranchConfirmation())));
        diagnostics.put("turnCount", turnCount);
        diagnostics.put("llmModel", "SARVAM_LLM".equals(providerMode) ? sarvamLlmClientService.getModel()
                : (providerMode.startsWith("OPENAI_") ? openAiClientService.getModel() : "MOCK_LOCAL_AI"));
        diagnostics.put("verificationSource", verificationSource);
        diagnostics.put("processingTimeMs", processingTimeMs);
        diagnostics.put("authVerified", authVerified);
        diagnostics.put("errorDetails", llmErrorDetail);

        return new AiChatResponse(
                call != null ? call.getId() : null,
                conversation != null ? conversation.getId() : null,
                finalReply,
                detected.language(),
                responseLang,
                outcome.intent(),
                outcome.confidence(),
                providerMode,
                outcome.requiresHumanTransfer(),
                outcome.transferTarget(),
                outcome.requiresAuth(),
                outcome.shouldEndCall(),
                languageSwitched,
                outcome.structuredData(),
                verificationSource,
                diagnostics
        );
    }

    private String classifyVerificationSource(String intent, String providerMode) {
        if (intent != null && intent.startsWith("KB_")) {
            return "KNOWLEDGE_BASE_VERIFIED";
        }
        return switch (intent) {
            case "BALANCE_ENQUIRY_VERIFIED", "TRANSACTION_HISTORY", "ACCOUNT_STATEMENT",
                 "ACCOUNT_STATUS_VERIFIED", "LOAN_INFORMATION", "HOME_LOAN_INFORMATION", "PERSONAL_LOAN_INFORMATION",
                 "COMPLAINT_REGISTERED", "COMPLAINT_STATUS", "FRAUD_REPORTING", "BRANCH_INFO",
                 "PROPERTY_SEARCH_RESULTS", "PROPERTY_AVAILABILITY", "PROPERTY_PRICE",
                 "PROPERTY_DETAILS", "SITE_VISIT_SCHEDULED", "APPOINTMENT_STATUS" -> "DATABASE_VERIFIED";
            case "BALANCE_AUTH_REQUIRED", "TRANSACTIONS_AUTH_REQUIRED", "ACCOUNT_STATUS_AUTH_REQUIRED",
                 "SECURITY_SECRET_BLOCKED", "EMI_CALCULATION", "LOAN_ELIGIBILITY_RESULT", "HUMAN_TRANSFER",
                 "SILENCE_ESCALATION", "OUT_OF_DOMAIN_REAL_ESTATE", "OUT_OF_DOMAIN_BANKING", "AUTH_CONFIRMED" -> "BUSINESS_RULE_VERIFIED";
            case "CREDIT_SCORE_INFO", "BALANCE_NOT_FOUND", "LOAN_STATUS_UNAVAILABLE", "PROPERTY_NO_MATCH",
                 "COMPLAINT_NOT_FOUND", "APPOINTMENT_NOT_FOUND" -> "INFORMATION_UNAVAILABLE";
            default -> "GENERAL_INFORMATIONAL";
        };
    }

    private String summarizeRecords(List<Map<String, Object>> records) {
        if (records == null || records.isEmpty()) return "None";
        return records.size() + " record(s): " + records.stream().limit(3)
                .map(r -> String.valueOf(r.getOrDefault("title",
                        r.getOrDefault("loanName",
                                r.getOrDefault("ticketNumber",
                                        r.getOrDefault("accountNumberMasked",
                                                r.getOrDefault("ref",
                                                        r.getOrDefault("appointmentId", "record"))))))))
                .reduce((a, b) -> a + ", " + b).orElse("record");
    }

    private TurnOutcome handleBankingTurn(Tenant tenant, CallRecord call, String phone, String raw, String lower,
                                          String lang, boolean authVerified, Map<String, Object> ctx, Conversation conv,
                                          List<BankingKnowledgeService.ScoredEntry> retrievedKb) {
        // Domain isolation check
        if (containsAny(lower, "flat", "apartment", "2bhk", "3bhk", "1bhk", "villa", "property", "site visit", "ఫ్లాట్", "అపార్ట్‌మెంట్", "फ्लैट", "प्रॉपर्टी")) {
            return new TurnOutcome(
                    tr(lang,
                            "I am the ABC Bank AI assistant and can only help with banking services. For property enquiries, please contact ABC Properties.",
                            "నేను ABC బ్యాంక్ AI అసిస్టెంట్‌ను, బ్యాంకింగ్ సేవలకు మాత్రమే సహాయం చేయగలను. ప్రాపర్టీ వివరాల కోసం దయచేసి ABC ప్రాపర్టీస్‌ను సంప్రదించండి.",
                            "मैं ABC बैंक का AI असिस्टेंट हूँ और केवल बैंकिंग सेवाओं में सहायता कर सकता हूँ। प्रॉपर्टी जानकारी के लिए कृपया ABC प्रॉपर्टीज़ से संपर्क करें।"),
                    "OUT_OF_DOMAIN_REAL_ESTATE", 0.92, false, null, false, false, false, null, List.of()
            );
        }

        // 1. URGENT SUSPECTED FRAUD MUST ALWAYS TAKE TOP PRIORITY (never blocked behind auth gate!)
        if (containsAny(lower, "fraud", "scam", "unauthorized", "hacked", "stolen money", "suspicious transaction", "cyber crime",
                "ఫ్రాడ్", "మోసం", "హ్యాక్", "అనధికార", "ధోखाधड़ी", "फ्रॉड", "स्कैम", "अनधिकृत", "ठगी")) {
            Complaint c = bankingService.registerComplaint(new ComplaintCreateRequest(
                    call != null && call.getCustomer() != null ? call.getCustomer().getId() : null,
                    call != null ? call.getId() : null,
                    Enums.BusinessType.BANKING,
                    "FRAUD_ALERT",
                    raw,
                    Enums.ComplaintPriority.HIGH
            ));
            auditService.log("FRAUD_ALERT_REGISTERED", "COMPLAINT", c.getTicketNumber(), "BANKING",
                    "Urgent suspected fraud alert registered with HIGH priority.");
            String msg = tr(lang,
                    "For urgent suspected fraud, I have logged high-priority ticket " + c.getTicketNumber() + ". Please immediately block your card or freeze access using the official ABC Bank app or 24x7 helpline, do NOT share any OTP/PIN/CVV, and report online financial fraud immediately to India's National Cyber Crime Helpline 1930 (cybercrime.gov.in). Prompt reporting protects you under RBI zero-liability rules. Would you like me to connect you to a bank officer now?",
                    "అత్యవసర ఫ్రాడ్ కోసం నేను హై-ప్రయారిటీ టికెట్ " + c.getTicketNumber() + " నమోదు చేశాను. దయచేసి వెంటనే అధికారిక ABC బ్యాంక్ యాప్ లేదా 24x7 హెల్ప్‌లైన్ ద్వారా కార్డ్/ఖాతాను బ్లాక్ చేయండి, OTP/PIN/CVV ఎప్పుడూ చెప్పకండి మరియు జాతీయ సైబర్ క్రైమ్ హెల్ప్‌లైన్ 1930 (cybercrime.gov.in) కు నివేదించండి. నేను మిమ్మల్ని వెంటనే బ్యాంక్ అధికారికి కనెక్ట్ చేయాలా?",
                    "तत्काल संदिग्ध धोखाधड़ी के लिए मैंने उच्च-प्राथमिकता टिकट " + c.getTicketNumber() + " दर्ज कर लिया है। कृपया तुरंत आधिकारिक ABC बैंक ऐप या 24x7 हेल्पलाइन से कार्ड/खाता ब्लॉक करें, OTP/PIN/CVV साझा न करें और राष्ट्रीय साइबर क्राइम हेल्पलाइन 1930 (cybercrime.gov.in) पर रिपोर्ट करें। क्या मैं आपको अभी बैंक अधिकारी से जोड़ दूँ?");
            return new TurnOutcome(msg, "FRAUD_REPORTING", 0.97, false, null, false, false, false, msg,
                    List.of(Map.of("ticketNumber", c.getTicketNumber(), "priority", "HIGH", "category", "FRAUD_ALERT", "cyberCrimeHelpline", "1930")));
        }

        // 2. Balance enquiry — exclude general zero-balance / minimum-balance policy questions!
        boolean isBalancePolicyQuestion = containsAny(lower, "zero balance", "minimum balance", "min balance", "bsbda",
                "జీరో బ్యాలెన్స్", "కనీస బ్యాలెన్స్", "మినిమమ్ బ్యాలెన్స్", "जीरो बैलेंस", "न्यूनतम बैलेंस", "मिनिमम बैलेंस");
        if (!isBalancePolicyQuestion
                && containsAny(lower, "balance", "account balance", "బ్యాలెన్స్", "ఖాతా నిల్వ", "ఎంత డబ్బు", "बैलेंस", "खाता शेष", "कितना बैलेंस")) {
            if (!authVerified) {
                try {
                    bankingService.getVerifiedAccountByCustomerPhone(tenant.getId(), phone, false);
                } catch (ForbiddenOperationException ignored) {
                    // Expected security gate
                }
                return new TurnOutcome(
                        tr(lang,
                                "I can help you check your balance. First, please complete secure customer authentication through the bank's approved authentication process. Do not share OTP, ATM PIN, CVV, or passwords.",
                                "మీ బ్యాలెన్స్ తనిఖీ చేయడంలో నేను సహాయం చేస్తాను. ముందుగా దయచేసి బ్యాంక్ ఆమోదించిన సురక్షిత ధృవీకరణ ప్రక్రియను పూర్తి చేయండి. OTP, ATM PIN, CVV లేదా పాస్‌వర్డ్ ఎప్పుడూ షేర్ చేయకండి.",
                                "मैं आपका बैलेंस जांचने में सहायता कर सकता हूँ। पहले कृपया बैंक की सुरक्षित प्रमाणीकरण प्रक्रिया पूरी करें। OTP, ATM PIN, CVV या पासवर्ड कभी साझा न करें।"),
                        "BALANCE_AUTH_REQUIRED", 0.95, false, null, true, false, false,
                        "authVerified=false. Instruct customer to authenticate first. Do not reveal balances.", List.of()
                );
            }
            Optional<BankAccountMock> acctOpt = bankingService.getVerifiedAccountByCustomerPhone(tenant.getId(), phone, true);
            if (acctOpt.isEmpty()) {
                return new TurnOutcome(
                        tr(lang,
                                "Your authentication is verified, but no demo bank account is linked to phone " + phone + ". Please try +919848000101 or contact a branch officer.",
                                "మీ ధృవీకరణ పూర్తయింది, కానీ " + phone + " నంబర్‌కు డెమో బ్యాంక్ ఖాతా లింక్ కాలేదు. దయచేసి బ్రాంచ్ అధికారిని సంప్రదించండి.",
                                "आपका सत्यापन पूरा हो गया है, लेकिन " + phone + " से कोई डेमो बैंक खाता जुड़ा नहीं है। कृपया शाखा अधिकारी से संपर्क करें।"),
                        "BALANCE_NOT_FOUND", 0.88, false, null, false, false, false, null, List.of()
                );
            }
            BankAccountMock acct = acctOpt.get();
            List<Map<String, Object>> data = List.of(Map.of(
                    "accountNumberMasked", acct.getAccountNumberMasked(),
                    "accountType", acct.getAccountType().name(),
                    "balanceInr", acct.getBalanceInr(),
                    "branch", acct.getBranchName(),
                    "mockMode", true
            ));
            String msg = tr(lang,
                    "Thank you for completing authentication. Your verified demo " + acct.getAccountType() + " account (" + acct.getAccountNumberMasked() + ") balance is INR " + acct.getBalanceInr() + ". (Mock banking API data)",
                    "ధృవీకరణ పూర్తి చేసినందుకు ధన్యవాదాలు. మీ ధృవీకరించబడిన డెమో " + acct.getAccountType() + " ఖాతా (" + acct.getAccountNumberMasked() + ") బ్యాలెన్స్ ₹" + acct.getBalanceInr() + ". (మాక్ బ్యాంకింగ్ API డేటా)",
                    "सत्यापन पूरा करने के लिए धन्यवाद। आपके सत्यापित डेमो " + acct.getAccountType() + " खाते (" + acct.getAccountNumberMasked() + ") का बैलेंस ₹" + acct.getBalanceInr() + " है। (मॉक बैंकिंग API डेटा)");
            return new TurnOutcome(msg, "BALANCE_ENQUIRY_VERIFIED", 0.97, false, null, false, false, false, msg, data);
        }

        // 3. Transaction history / account statement — do NOT hijack policy/failed/international transaction questions!
        boolean isTxnPolicyQuestion = containsAny(lower, "international transaction", "failed", "pending", "refund",
                "debit not credit", "money deducted", "auto reversal", "t+1", "utr",
                "ఇంటర్నేషనల్ లావాదేవీ", "ఫెయిల్డ్", "డబ్బు కట్", "అంతర్జాతీయ",
                "इंटरनेशनल ट्रांजैक्शन", "अंतरराष्ट्रीय", "फेल", "पैसे कट", "रिफंड");
        if (!isTxnPolicyQuestion
                && containsAny(lower, "transaction", "statement", "mini statement", "chupinchandi", "లావాదేవీ", "స్టేట్‌మెంట్", "लेन-देन", "लेनदेन", "ट्रांजैक्शन", "पिछले लेनदेन")) {
            if (!authVerified) {
                return new TurnOutcome(
                        tr(lang,
                                "To share your transaction history, please complete secure customer authentication first. Never share your OTP, ATM PIN, or password.",
                                "మీ లావాదేవీల చరిత్రను చూపించడానికి ముందుగా సురక్షిత ధృవీకరణ పూర్తి చేయండి. OTP, PIN లేదా పాస్‌వర్డ్ చెప్పకండి.",
                                "आपके लेन-देन का विवरण देखने के लिए पहले सुरक्षित सत्यापन पूरा करें। OTP, PIN या पासवर्ड कभी न बताएं।"),
                        "TRANSACTIONS_AUTH_REQUIRED", 0.94, false, null, true, false, false, null, List.of()
                );
            }
            Optional<BankAccountMock> acctOpt = bankingService.getVerifiedAccountByCustomerPhone(tenant.getId(), phone, true);
            if (acctOpt.isPresent()) {
                List<MockTransaction> txns = bankingService.getVerifiedTransactions(tenant.getId(), acctOpt.get().getId(), true);
                List<Map<String, Object>> data = txns.stream().limit(3).map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("ref", t.getTxnRef());
                    m.put("type", t.getTxnType().name());
                    m.put("amountInr", t.getAmountInr());
                    m.put("description", t.getDescription());
                    return m;
                }).toList();
                StringBuilder summary = new StringBuilder();
                for (MockTransaction t : txns.stream().limit(3).toList()) {
                    summary.append(t.getTxnType()).append(" INR ").append(t.getAmountInr()).append(" (").append(t.getDescription()).append("); ");
                }
                String msg = tr(lang,
                        "Here are your latest 3 demo transactions: " + summary,
                        "మీ తాజా 3 డెమో లావాదేవీలు: " + summary,
                        "आपके नवीनतम 3 डेमो लेन-देन: " + summary);
                return new TurnOutcome(msg, "TRANSACTION_HISTORY", 0.95, false, null, false, false, false, msg, data);
            }
        }

        // EMI calculation (deterministic Java formula using verified DB rates)
        if (containsAny(lower, "emi", "monthly installment", "ఇఎంఐ", "ईएमआई")) {
            BigDecimal principal = extractAmountInr(raw, ctx);
            if (principal == null) principal = new BigDecimal("4000000"); // default example clearly labelled
            List<LoanProduct> loans = bankingService.getLoanProducts(tenant.getId());
            LoanProduct targetLoan = loans.stream()
                    .filter(l -> l.getLoanType() == (containsAny(lower, "personal", "పర్సనల్", "पर्सनल") ? Enums.LoanType.PERSONAL : Enums.LoanType.HOME))
                    .findFirst().orElse(loans.isEmpty() ? null : loans.get(0));
            double annualRate = targetLoan != null ? targetLoan.getInterestRateMin().doubleValue() : 8.45;
            int tenureYears = (targetLoan != null && targetLoan.getLoanType() == Enums.LoanType.PERSONAL) ? 5 : 20;
            double monthlyRate = annualRate / 12.0 / 100.0;
            int months = tenureYears * 12;
            double p = principal.doubleValue();
            double emi = (p * monthlyRate * Math.pow(1 + monthlyRate, months)) / (Math.pow(1 + monthlyRate, months) - 1);
            long roundedEmi = Math.round(emi);
            String pDisplay = formatShortInr(principal);
            String msg = tr(lang,
                    "Estimated EMI for " + pDisplay + " at " + annualRate + "% p.a. over " + tenureYears + " years is approximately INR " + String.format("%,d", roundedEmi) + " per month. (Calculated using configured rate)",
                    pDisplay + " రుణానికి " + annualRate + "% వడ్డీ రేటుతో " + tenureYears + " ఏళ్ల కాలానికి అంచనా EMI నెలకు సుమారు ₹" + String.format("%,d", roundedEmi) + ".",
                    pDisplay + " ऋण पर " + annualRate + "% ब्याज दर से " + tenureYears + " वर्षों के लिए अनुमानित EMI लगभग ₹" + String.format("%,d", roundedEmi) + " प्रति माह है।");
            return new TurnOutcome(msg, "EMI_CALCULATION", 0.95, false, null, false, false, false, msg,
                    List.of(Map.of("principal", pDisplay, "annualRate", annualRate, "tenureYears", tenureYears, "estimatedEmiInr", roundedEmi)));
        }

        // Complaint status lookup (before registration so "status" doesn't create a new ticket!)
        if (containsAny(lower, "complaint status", "ticket status", "ఫిర్యాదు స్టేటస్", "టికెట్ స్టేటస్", "शिकायत स्थिति", "complaint update")
                || Pattern.compile("CMP-BANK-[A-Z0-9]+", Pattern.CASE_INSENSITIVE).matcher(raw).find()) {
            Matcher tm = Pattern.compile("CMP-BANK-[A-Z0-9]+", Pattern.CASE_INSENSITIVE).matcher(raw);
            List<Complaint> found = tm.find()
                    ? bankingService.findComplaintByTicket(tenant.getId(), tm.group()).map(List::of).orElse(List.of())
                    : bankingService.getComplaintsForCustomerPhone(tenant.getId(), phone);
            if (found.isEmpty()) {
                String msg = tr(lang,
                        "I could not find any registered complaint for your number or ticket ID. Would you like to register a new complaint?",
                        "మీ నంబర్ లేదా టికెట్ ID పై నమోదైన ఫిర్యాదు కనిపించలేదు. మీరు కొత్త ఫిర్యాదు నమోదు చేయాలనుకుంటున్నారా?",
                        "आपके नंबर या टिकट आईडी पर कोई दर्ज शिकायत नहीं मिली। क्या आप नई शिकायत दर्ज करना चाहते हैं?");
                return new TurnOutcome(msg, "COMPLAINT_NOT_FOUND", 0.91, false, null, false, false, false, msg, List.of());
            }
            Complaint c = found.get(0);
            String msg = tr(lang,
                    "Your complaint ticket " + c.getTicketNumber() + " (" + c.getCategory() + ") is currently " + c.getStatus() + ".",
                    "మీ ఫిర్యాదు టికెట్ " + c.getTicketNumber() + " (" + c.getCategory() + ") ప్రస్తుత స్థితి: " + c.getStatus() + ".",
                    "आपका शिकायत टिकट " + c.getTicketNumber() + " (" + c.getCategory() + ") की वर्तमान स्थिति: " + c.getStatus() + " है।");
            return new TurnOutcome(msg, "COMPLAINT_STATUS", 0.95, false, null, false, false, false, msg,
                    List.of(Map.of("ticketNumber", c.getTicketNumber(), "category", c.getCategory(), "status", c.getStatus().name())));
        }

        // Capture multi-turn loan amount & monthly income slots for eligibility checks
        BigDecimal capturedAmount = extractAmountInr(raw, null);
        if (capturedAmount != null && (containsAny(lower, "lakh", "lakhs", "lac", "cr", "crore", "లక్ష", "కోటి", "लाख", "करोड़") || ctx.containsKey("pendingLoanType"))) {
            if (containsAny(lower, "income", "salary", "month", "ఆదాయం", "జీతం", "आय", "सैलरी")
                    || (ctx.containsKey("loanAmountInr") && !ctx.containsKey("monthlyIncomeInr") && capturedAmount.compareTo(new BigDecimal("500000")) <= 0)) {
                ctx.put("monthlyIncomeInr", capturedAmount.toPlainString());
            } else {
                ctx.put("loanAmountInr", capturedAmount.toPlainString());
            }
        }
        Matcher rawIncomeMatcher = Pattern.compile("\\b(\\d{2,3},?\\d{3})\\b").matcher(raw);
        if (rawIncomeMatcher.find() && ctx.containsKey("pendingLoanType") && !ctx.containsKey("monthlyIncomeInr")) {
            ctx.put("monthlyIncomeInr", rawIncomeMatcher.group(1).replace(",", ""));
        }

        if (ctx.containsKey("pendingLoanType") && ctx.containsKey("loanAmountInr") && ctx.containsKey("monthlyIncomeInr")) {
            String lType = ctx.get("pendingLoanType").toString();
            BigDecimal reqAmt = new BigDecimal(ctx.get("loanAmountInr").toString());
            BigDecimal income = new BigDecimal(ctx.get("monthlyIncomeInr").toString());
            BigDecimal minIncome = "PERSONAL".equals(lType) ? new BigDecimal("25000") : new BigDecimal("35000");
            BigDecimal multiplier = "PERSONAL".equals(lType) ? new BigDecimal("20") : new BigDecimal("60");
            BigDecimal maxEligible = income.multiply(multiplier);
            boolean eligible = income.compareTo(minIncome) >= 0 && reqAmt.compareTo(maxEligible) <= 0;
            String msg = eligible
                    ? tr(lang,
                            "Based on ABC Bank's configured criteria, with INR " + formatShortInr(income) + "/month income you meet the preliminary eligibility for a " + formatShortInr(reqAmt) + " " + lType + " loan (indicative max: " + formatShortInr(maxEligible) + ", credit score " + ("PERSONAL".equals(lType) ? "680+" : "700+") + " required). Final approval requires branch verification.",
                            "ABC బ్యాంక్ నియమాల ప్రకారం నెలకు " + formatShortInr(income) + " ఆదాయంతో " + formatShortInr(reqAmt) + " " + lType + " లోన్‌కు మీరు ప్రాథమికంగా అర్హులు (సూచనాత్మక గరిష్ఠం: " + formatShortInr(maxEligible) + ").",
                            "ABC बैंक मानदंडों के अनुसार " + formatShortInr(income) + "/माह आय पर आप " + formatShortInr(reqAmt) + " " + lType + " लोन के लिए प्रारंभिक रूप से पात्र हैं (अनुमानित अधिकतम: " + formatShortInr(maxEligible) + ")।")
                    : tr(lang,
                            "Based on ABC Bank's configured rules, " + formatShortInr(reqAmt) + " exceeds the indicative limit of " + formatShortInr(maxEligible) + " for INR " + formatShortInr(income) + "/month income (min income required: " + formatShortInr(minIncome) + "). A bank officer can discuss co-applicant options.",
                            "ABC బ్యాంక్ నియమాల ప్రకారం నెలకు " + formatShortInr(income) + " ఆదాయానికి సూచనాత్మక గరిష్ఠ రుణం " + formatShortInr(maxEligible) + " మాత్రమే.",
                            "ABC बैंक नियमों के अनुसार " + formatShortInr(income) + "/माह आय पर अनुमानित अधिकतम लोन " + formatShortInr(maxEligible) + " है।");
            ctx.remove("pendingLoanType");
            return new TurnOutcome(msg, "LOAN_ELIGIBILITY_RESULT", 0.94, false, null, false, false, false, msg,
                    List.of(Map.of("loanType", lType, "requestedAmount", reqAmt, "monthlyIncome", income, "indicativeMax", maxEligible, "preliminaryEligible", eligible)));
        }

        // Customer-specific loan application status (check BEFORE generic loan info matcher!)
        if (containsAny(lower, "my loan status", "loan application status", "loan status", "నా లోన్ స్టేటస్", "లోన్ స్టేటస్", "मेरा लोन स्टेटस", "लोन स्टेटस")) {
            if (!authVerified) {
                String msg = tr(lang,
                        "To check personal loan details, please complete secure customer authentication first. Also note that live loan application tracking is not connected in this demo system — a bank officer can check your live status.",
                        "వ్యక్తిగత లోన్ వివరాల కోసం ముందుగా సురక్షిత ధృవీకరణ పూర్తి చేయండి. అలాగే లైవ్ లోన్ అప్లికేషన్ ట్రాకింగ్ ఈ డెమోలో కనెక్ట్ కాలేదు — బ్యాంక్ అధికారి మీకు సహాయం చేయగలరు.",
                        "व्यक्तिगत लोन विवरण के लिए पहले सुरक्षित सत्यापन पूरा करें। साथ ही लाइव लोन आवेदन ट्रैकिंग इस डेमो में जुड़ी नहीं है — बैंक अधिकारी सहायता कर सकते हैं।");
                return new TurnOutcome(msg, "ACCOUNT_STATUS_AUTH_REQUIRED", 0.93, false, null, true, false, false, msg, List.of());
            }
            String msg = tr(lang,
                    "Your identity is verified, however live loan application status tracking is not connected to this demo system. Please contact an ABC Bank officer or branch for your exact application status.",
                    "మీ గుర్తింపు ధృవీకరించబడింది, కానీ లైవ్ లోన్ అప్లికేషన్ స్టేటస్ ఈ డెమో సిస్టమ్‌లో కనెక్ట్ కాలేదు. ఖచ్చితమైన స్థితి కోసం దయచేసి ABC బ్యాంక్ అధికారిని సంప్రదించండి.",
                    "आपकी पहचान सत्यापित है, लेकिन लाइव लोन आवेदन स्थिति इस डेमो सिस्टम से जुड़ी नहीं है। सटीक स्थिति के लिए कृपया ABC बैंक अधिकारी से संपर्क करें।");
            return new TurnOutcome(msg, "LOAN_STATUS_UNAVAILABLE", 0.92, false, null, false, false, false, msg, List.of());
        }

        // Loan info & interest rates (word-boundary "rate" so "generate"/"corporate" never false-match!)
        boolean isLoanSubPolicy = containsAny(lower, "foreclosure", "prepayment", "document", "paperwork", "form 16",
                "eligible aa", "am i eligible", "check eligibility", "డాక్యుమెంట్", "పత్రాలు", "ఫోర్‌క్లోజర్", "ప్రీపేమెంట్",
                "फोरक्लोजर", "प्रीपेमेंट", "दस्तावेज", "कागजात");
        boolean hasRateWord = Pattern.compile("\\brate(s)?\\b|interest rate|వడ్డీ|ब्याज").matcher(lower).find();
        boolean isLoanQuery = !isLoanSubPolicy && (hasRateWord || containsAny(lower,
                "loan", "eligibility", "home loan", "personal loan", "రుణం", "లోన్", "लोन"));
        if (isLoanQuery) {
            List<LoanProduct> loans = bankingService.getLoanProducts(tenant.getId());
            List<LoanProduct> matched = loans;
            boolean specificUnseededLoan = false;
            if (lower.contains("home") || lower.contains("గృహ") || lower.contains("హోమ్") || lower.contains("होम")) {
                matched = loans.stream().filter(l -> l.getLoanType() == Enums.LoanType.HOME).toList();
                ctx.put("pendingLoanType", "HOME");
            } else if (lower.contains("personal") || lower.contains("వ్యక్తిగత") || lower.contains("పర్సనల్") || lower.contains("पर्सनल")) {
                matched = loans.stream().filter(l -> l.getLoanType() == Enums.LoanType.PERSONAL).toList();
                ctx.put("pendingLoanType", "PERSONAL");
            } else if (lower.contains("vehicle") || lower.contains("car") || lower.contains("auto")) {
                matched = loans.stream().filter(l -> l.getLoanType() == Enums.LoanType.VEHICLE).toList();
            } else if (lower.contains("education") || lower.contains("scholar")) {
                matched = loans.stream().filter(l -> l.getLoanType() == Enums.LoanType.EDUCATION).toList();
            } else if (lower.contains("gold") || lower.contains("jewel") || lower.contains("గోల్డ్") || lower.contains("బంగారం") || lower.contains("गोल्ड") || lower.contains("सोने")) {
                matched = loans.stream().filter(l -> l.getLoanType() == Enums.LoanType.GOLD).toList();
                specificUnseededLoan = matched.isEmpty();
            } else if (lower.contains("business") || lower.contains("msme") || lower.contains("బిజినెస్") || lower.contains("వ్యాపార") || lower.contains("बिजनेस") || lower.contains("व्यवसाय")) {
                matched = loans.stream().filter(l -> l.getLoanType() == Enums.LoanType.BUSINESS).toList();
                specificUnseededLoan = matched.isEmpty();
            }
            if (!specificUnseededLoan) {
                if (matched.isEmpty()) matched = loans;
                List<Map<String, Object>> data = matched.stream().map(l -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("loanName", l.getLoanName());
                    m.put("interestRate", l.getInterestRateMin() + "% - " + l.getInterestRateMax() + "%");
                    m.put("maxTenureYears", l.getMaxTenureYears());
                    m.put("eligibility", l.getEligibilityCriteria());
                    return m;
                }).toList();
                LoanProduct first = matched.get(0);
                String msg = tr(lang,
                        first.getLoanName() + " starts at " + first.getInterestRateMin() + "% to " + first.getInterestRateMax() + "% p.a. with tenure up to " + first.getMaxTenureYears() + " years. Eligibility: " + first.getEligibilityCriteria(),
                        first.getLoanName() + " వడ్డీ రేటు సంవత్సరానికి " + first.getInterestRateMin() + "% నుండి " + first.getInterestRateMax() + "% వరకు ఉంటుంది (గరిష్ఠంగా " + first.getMaxTenureYears() + " ఏళ్లు). అర్హత: " + first.getEligibilityCriteria(),
                        first.getLoanName() + " की ब्याज दर " + first.getInterestRateMin() + "% से " + first.getInterestRateMax() + "% प्रति वर्ष है (अधिकतम " + first.getMaxTenureYears() + " वर्ष)। पात्रता: " + first.getEligibilityCriteria());
                return new TurnOutcome(msg, "LOAN_INFORMATION", 0.93, false, null, false, false, false, "Verified loan products: " + data, data);
            }
        }

        // Branch info
        if (containsAny(lower, "branch", "address", "ifsc", "timings", "hours", "బ్రాంచ్", "సమయం", "शाखा", "ब्रांच")) {
            String msg = tr(lang,
                    "ABC Bank has branches in Kukatpally (IFSC: ABCB0001001), Hitech City (ABCB0001002), and Banjara Hills (ABCB0001003). Hours are Monday to Saturday, 9:30 AM to 4:30 PM IST.",
                    "ABC బ్యాంక్ బ్రాంచ్‌లు కూకట్‌పల్లి (IFSC: ABCB0001001), హైటెక్ సిటీ (ABCB0001002), మరియు బంజారా హిల్స్ (ABCB0001003) లో ఉన్నాయి. సమయాలు: సోమ-శని ఉదయం 9:30 నుండి సాయంత్రం 4:30 వరకు.",
                    "ABC बैंक की शाखाएँ कुकटपल्ली (IFSC: ABCB0001001), हाईटेक सिटी (ABCB0001002), और बंजारा हिल्स (ABCB0001003) में हैं। समय: सोमवार से शनिवार सुबह 9:30 से शाम 4:30 बजे तक।");
            return new TurnOutcome(msg, "BRANCH_INFO", 0.92, false, null, false, false, false, msg, List.of());
        }

        // Customer-specific account status check (strictly auth-gated)
        if (containsAny(lower, "my account status", "account status", "is my account active", "is my account frozen", "నా అకౌంట్ స్టేటస్", "ఖాతా స్థితి", "అకౌంట్ స్టేటస్", "अकाउंट स्टेटस", "खाता स्थिति")) {
            if (!authVerified) {
                String msg = tr(lang,
                        "To check your account status, please complete secure customer authentication first. Never share your OTP, ATM PIN, CVV, or password.",
                        "మీ ఖాతా స్థితి తనిఖీ చేయడానికి ముందుగా సురక్షిత ధృవీకరణ పూర్తి చేయండి. OTP, ATM PIN, CVV లేదా పాస్‌వర్డ్ ఎప్పుడూ చెప్పకండి.",
                        "अपने खाते की स्थिति देखने के लिए पहले सुरक्षित सत्यापन पूरा करें। OTP, ATM PIN, CVV या पासवर्ड कभी न बताएं।");
                return new TurnOutcome(msg, "ACCOUNT_STATUS_AUTH_REQUIRED", 0.94, false, null, true, false, false, msg, List.of());
            }
            Optional<BankAccountMock> acctOpt = bankingService.getVerifiedAccountByCustomerPhone(tenant.getId(), phone, true);
            if (acctOpt.isEmpty()) {
                String msg = tr(lang,
                        "Your authentication is verified, but no demo bank account is linked to phone " + phone + ".",
                        "మీ ధృవీకరణ పూర్తయింది, కానీ " + phone + " నంబర్‌కు డెమో ఖాతా లింక్ కాలేదు.",
                        "आपका सत्यापन पूरा हुआ, लेकिन " + phone + " से कोई डेमो खाता जुड़ा नहीं है।");
                return new TurnOutcome(msg, "BALANCE_NOT_FOUND", 0.89, false, null, false, false, false, msg, List.of());
            }
            BankAccountMock acct = acctOpt.get();
            String msg = tr(lang,
                    "Your verified demo " + acct.getAccountType() + " account (" + acct.getAccountNumberMasked() + ") at " + acct.getBranchName() + " is currently " + acct.getStatus() + ". (Mock banking API data)",
                    "మీ ధృవీకరించిన డెమో " + acct.getAccountType() + " ఖాతా (" + acct.getAccountNumberMasked() + ") ప్రస్తుత స్థితి: " + acct.getStatus() + ". (మాక్ బ్యాంకింగ్ API డేటా)",
                    "आपके सत्यापित डेमो " + acct.getAccountType() + " खाते (" + acct.getAccountNumberMasked() + ") की वर्तमान स्थिति: " + acct.getStatus() + " है। (मॉक बैंकिंग API डेटा)");
            return new TurnOutcome(msg, "ACCOUNT_STATUS_VERIFIED", 0.96, false, null, false, false, false, msg,
                    List.of(Map.of("accountNumberMasked", acct.getAccountNumberMasked(), "status", acct.getStatus().name(), "branch", acct.getBranchName())));
        }

        // Complaint registration — skip for escalation/ombudsman policy questions & app troubleshooting!
        boolean isPolicyOrAppTroubleshooting = containsAny(lower, "30 days", "ombudsman", "not resolved", "how to fix", "login issue",
                "30 రోజుల్లో", "పరిష్కారం కాకపోతే", "ఓంబుడ్స్", "लोकपाल", "30 दिनों");
        if (!isPolicyOrAppTroubleshooting
                && containsAny(lower, "complaint", "issue", "problem", "not working", "ఫిర్యాదు", "సమస్య", "शिकायत", "समस्या")) {
            Complaint c = bankingService.registerComplaint(new ComplaintCreateRequest(
                    call != null && call.getCustomer() != null ? call.getCustomer().getId() : null,
                    call != null ? call.getId() : null,
                    Enums.BusinessType.BANKING,
                    lower.contains("card") ? "CARD_SERVICE" : (containsAny(lower, "upi", "gpay", "phonepe", "యూపీఐ", "यूपीआई") ? "UPI_TRANSACTION" : "GENERAL_BANKING"),
                    raw,
                    Enums.ComplaintPriority.MEDIUM
            ));
            String msg = tr(lang,
                    "I have registered your complaint. Your ticket number is " + c.getTicketNumber() + ". Our support officer will follow up shortly.",
                    "మీ ఫిర్యాదు నమోదు చేయబడింది. మీ టికెట్ నంబర్ " + c.getTicketNumber() + ". మా సపోర్ట్ అధికారి త్వరలో మిమ్మల్ని సంప్రదిస్తారు.",
                    "आपकी शिकायत दर्ज कर ली गई है। आपका टिकट नंबर " + c.getTicketNumber() + " है। हमारे सहायता अधिकारी शीघ्र ही आपसे संपर्क करेंगे।");
            return new TurnOutcome(msg, "COMPLAINT_REGISTERED", 0.94, false, null, false, false, false, msg,
                    List.of(Map.of("ticketNumber", c.getTicketNumber(), "status", c.getStatus().name())));
        }

        // Auth confirmed acknowledgement
        if (authVerified && containsAny(lower, "authentication completed", "auth complete", "verified")) {
            String msg = tr(lang,
                    "Thank you, your customer authentication is completed. You can now ask for your verified account balance or recent transactions.",
                    "ధన్యవాదాలు, మీ ధృవీకరణ పూర్తయింది. ఇప్పుడు మీరు మీ ఖాతా బ్యాలెన్స్ లేదా తాజా లావాదేవీలను అడగవచ్చు.",
                    "धन्यवाद, आपका सत्यापन पूरा हो गया है। अब आप अपना बैलेंस या हालिया लेन-देन पूछ सकते हैं।");
            return new TurnOutcome(msg, "AUTH_CONFIRMED", 0.95, false, null, false, false, false, msg, List.of());
        }

        // Account services enquiry (distinct from generic greeting)
        if (containsAny(lower, "account service", "account detail", "my account", "ఖాతా సేవ", "ఖాతా వివరాలు", "నా ఖాతా", "खाता सेवा", "खाता विवरण", "मेरा खाता")) {
            String msg = tr(lang,
                    "Our account services include checking your verified balance, reviewing recent transactions, savings and current account support, and registering service complaints. For balance or transaction details, please complete secure customer authentication first. Never share your OTP, ATM PIN, CVV, or password.",
                    "మా ఖాతా సేవలలో ధృవీకరించిన బ్యాలెన్స్ తనిఖీ, తాజా లావాదేవీల వివరాలు, సేవింగ్స్ మరియు కరెంట్ ఖాతా సహాయం, మరియు ఫిర్యాదుల నమోదు ఉన్నాయి. బ్యాలెన్స్ లేదా లావాదేవీల కోసం ముందుగా సురక్షిత ధృవీకరణ పూర్తి చేయండి. OTP, ATM PIN, CVV లేదా పాస్‌వర్డ్ ఎప్పుడూ చెప్పకండి.",
                    "हमारी खाता सेवाओं में सत्यापित बैलेंस जांच, हालिया लेन-देन विवरण, बचत और चालू खाता सहायता, तथा शिकायत दर्ज करना शामिल है। बैलेंस या लेन-देन के लिए पहले सुरक्षित सत्यापन पूरा करें। OTP, ATM PIN, CVV या पासवर्ड कभी साझा न करें।");
            return new TurnOutcome(msg, "ACCOUNT_SERVICES_INFO", 0.91, false, null, false, false, false, msg, List.of());
        }

        // Credit score / CIBIL enquiry (do not invent a live score)
        if (containsAny(lower, "credit score", "cibil", "క్రెడిట్ స్కోర్", "సిబిల్", "क्रेडिट स्कोर", "सिबिल")
                && !containsAny(lower, "improve", "increase", "low", "bad", "report", "పెంచుకోవ", "తక్కువ", "बढ़ा", "कम", "रिपोर्ट")) {
            String msg = tr(lang,
                    "I cannot fetch a live credit or CIBIL score in this demo environment. However, for ABC Bank loan eligibility, Home Loans typically require a credit score of 700+ and Personal Loans require 680+. Would you like loan details or tips to improve your score?",
                    "ఈ డెమో ఎన్విరాన్‌మెంట్‌లో నేను లైవ్ క్రెడిట్ లేదా CIBIL స్కోర్‌ను తనిఖీ చేయలేను. కానీ ABC బ్యాంక్ లోన్ అర్హత కోసం సాధారణంగా హోమ్ లోన్‌కు 700+ మరియు పర్సనల్ లోన్‌కు 680+ క్రెడిట్ స్కోర్ అవసరం. మీకు లోన్ వివరాలు లేదా స్కోర్ పెంచుకునే చిట్కాలు కావాలా?",
                    "मैं इस डेमो वातावरण में लाइव क्रेडिट या CIBIL स्कोर नहीं निकाल सकता। हालाँकि, ABC बैंक लोन पात्रता के लिए सामान्यतः होम लोन के लिए 700+ और पर्सनल लोन के लिए 680+ स्कोर आवश्यक है। क्या आप लोन विवरण या स्कोर बढ़ाने के टिप्स चाहते हैं?");
            return new TurnOutcome(msg, "CREDIT_SCORE_INFO", 0.91, false, null, false, false, false, msg, List.of());
        }

        // Verified Banking Knowledge Base lookup (covers ALL 9 categories A-I in EN/TE/HI/code-mix!)
        if (retrievedKb != null && !retrievedKb.isEmpty()) {
            BankingKnowledgeEntry top = retrievedKb.get(0).entry();
            String kbText = bankingKnowledgeService.getLocalizedContent(top, lang);
            List<Map<String, Object>> data = List.of(Map.of(
                    "topicKey", top.getTopicKey(),
                    "category", top.getCategory(),
                    "title", top.getTitle(),
                    "sourceLabel", top.getSourceLabel(),
                    "requiresBranchConfirmation", Boolean.TRUE.equals(top.getRequiresBranchConfirmation())
            ));
            return new TurnOutcome(kbText, "KB_" + top.getTopicKey(), 0.89, false, null,
                    Boolean.TRUE.equals(top.getRequiresAuth()) && !authVerified, false, false,
                    "Verified KB match: [" + top.getTopicKey() + " | " + top.getSourceLabel() + "] " + top.getContentEn(), data);
        }

        // General banking overview (distinct from welcome greeting)
        if (containsAny(lower, "banking detail", "banking info", "about bank", "బ్యాంకింగ్ వివరాలు", "బ్యాంక్ వివరాలు", "బ్యాంకింగ్ సేవలు", "बैंकिंग जानकारी", "बैंक विवरण")) {
            String msg = tr(lang,
                    "ABC Bank offers Savings and Current accounts, Home Loans (8.45%–9.25% p.a.), Personal Loans (10.75%–14.50% p.a.), Vehicle Loans, Education Loans, 3 Hyderabad branches, and 24x7 AI support. Which service would you like details on?",
                    "ABC బ్యాంక్ సేవింగ్స్ మరియు కరెంట్ ఖాతాలు, హోమ్ లోన్ (8.45%–9.25%), పర్సనల్ లోన్ (10.75%–14.50%), వాహన మరియు విద్యా రుణాలు, హైదరాబాద్‌లో 3 బ్రాంచ్‌లు, మరియు 24x7 AI సపోర్ట్ అందిస్తుంది. మీకు ఏ సేవ గురించి వివరాలు కావాలి?",
                    "ABC बैंक बचत और चालू खाते, होम लोन (8.45%–9.25%), पर्सनल लोन (10.75%–14.50%), वाहन और शिक्षा ऋण, हैदराबाद में 3 शाखाएँ, और 24x7 AI सहायता प्रदान करता है। आप किस सेवा के बारे में जानना चाहेंगे?");
            return new TurnOutcome(msg, "BANKING_OVERVIEW", 0.90, false, null, false, false, false, msg, List.of());
        }

        // Honest open-ended fallback (never claims to be Sarvam LLM when local mode is active)
        String msg = tr(lang,
                "I want to give you an accurate banking answer on that topic, but my live AI engine is not currently connected and I don't have a specific local record for it. Please confirm exact policy details with an ABC Bank branch or ask about accounts, cards, UPI, NEFT/RTGS/IMPS, loans, FD/RD, CIBIL score, branches, or fraud support.",
                "ఈ అంశంపై మీకు ఖచ్చితమైన బ్యాంకింగ్ సమాధానం ఇవ్వాలనుకుంటున్నాను, కానీ ప్రస్తుతం లైవ్ AI ఇంజిన్ కనెక్ట్ కాలేదు మరియు దీనికి సంబంధించిన స్థానిక రికార్డు లేదు. దయచేసి ABC బ్యాంక్ బ్రాంచ్‌లో నిర్ధారించండి లేదా ఖాతాలు, కార్డులు, UPI, లోన్లు, FD/RD, CIBIL స్కోర్, బ్రాంచ్‌లు లేదా ఫ్రాడ్ సపోర్ట్ గురించి అడగండి.",
                "मैं इस विषय पर आपको सटीक बैंकिंग उत्तर देना चाहता हूँ, लेकिन अभी लाइव AI इंजन कनेक्ट नहीं है और इसका स्थानीय रिकॉर्ड उपलब्ध नहीं है। कृपया ABC बैंक शाखा से पुष्टि करें या खाते, कार्ड, UPI, लोन, FD/RD, CIBIL स्कोर, शाखाओं या धोखाधड़ी सहायता के बारे में पूछें।");
        return new TurnOutcome(msg, "GENERAL_BANKING_HELP", 0.72, false, null, false, false, false,
                "Open-ended banking question. Answer accurately using verified knowledge and general Indian banking/RBI guidance. Clearly mark any ABC Bank-specific fee/rate/policy not in context as needing branch confirmation. Never mention real estate.", List.of());
    }

    private TurnOutcome handleRealEstateTurn(Tenant tenant, CallRecord call, String phone, String raw, String lower,
                                             String lang, Map<String, Object> ctx, Conversation conv) {
        // Domain isolation check
        if (containsAny(lower, "bank balance", "atm pin", "ifsc", "savings account", "debit card", "credit card", "బ్యాంక్ బ్యాలెన్స్", "बैंक बैलेंस")) {
            return new TurnOutcome(
                    tr(lang,
                            "I am the ABC Properties AI assistant and can only help with real estate enquiries. For banking queries, please contact ABC Bank.",
                            "నేను ABC ప్రాపర్టీస్ AI అసిస్టెంట్‌ను, రియల్ ఎస్టేట్ వివరాలకు మాత్రమే సహాయం చేయగలను. బ్యాంకింగ్ కోసం దయచేసి ABC బ్యాంక్‌ను సంప్రదించండి.",
                            "मैं ABC प्रॉपर्टीज़ का AI असिस्टेंट हूँ और केवल रियल एस्टेट पूछताछ में सहायता कर सकता हूँ। बैंकिंग के लिए कृपया ABC बैंक से संपर्क करें।"),
                    "OUT_OF_DOMAIN_BANKING", 0.92, false, null, false, false, false, null, List.of()
            );
        }

        // Extract progressive slot context from customer message
        Matcher bhkMatcher = BHK_PATTERN.matcher(raw);
        if (bhkMatcher.find()) {
            String bhk = bhkMatcher.group(1) + "BHK";
            ctx.put("propertyType", bhk);
            ctx.put("bedrooms", Integer.parseInt(bhkMatcher.group(1)));
        } else if (containsAny(lower, "villa", "విల్లా", "विला")) {
            ctx.put("propertyType", "VILLA");
            ctx.put("bedrooms", 4);
        }

        for (String loc : KNOWN_LOCATIONS) {
            if (lower.contains(loc.toLowerCase(Locale.ROOT))) {
                ctx.put("location", loc);
                break;
            }
        }
        if (containsAny(lower, "కూకట్‌పల్లి", "కూకట్పల్లి", "कुकटपल्ली")) ctx.put("location", "Kukatpally");
        if (containsAny(lower, "గచ్చిబౌలి", "गच्चीबौली")) ctx.put("location", "Gachibowli");
        if (containsAny(lower, "మాదాపూర్", "माधापुर")) ctx.put("location", "Madhapur");
        if (containsAny(lower, "కొంపల్లి", "कोंपल्ली")) ctx.put("location", "Kompally");
        if (containsAny(lower, "మియాపూర్", "मियापुर")) ctx.put("location", "Miyapur");
        if (containsAny(lower, "కొండాపూర్", "कोंडापुर")) ctx.put("location", "Kondapur");
        if (containsAny(lower, "హైటెక్ సిటీ", "हाईटेक सिटी")) ctx.put("location", "Hitech City");
        if (containsAny(lower, "బంజారా హిల్స్", "बंजारा हिल्स")) ctx.put("location", "Banjara Hills");

        Matcher lakhMatcher = BUDGET_LAKH_PATTERN.matcher(raw);
        if (lakhMatcher.find()) {
            BigDecimal lakhs = new BigDecimal(lakhMatcher.group(1));
            ctx.put("budgetMaxInr", lakhs.multiply(new BigDecimal("100000")).toPlainString());
            ctx.put("budgetDisplay", lakhs + " Lakhs");
        }
        Matcher crMatcher = BUDGET_CR_PATTERN.matcher(raw);
        if (crMatcher.find()) {
            BigDecimal cr = new BigDecimal(crMatcher.group(1));
            ctx.put("budgetMaxInr", cr.multiply(new BigDecimal("10000000")).toPlainString());
            ctx.put("budgetDisplay", cr + " Crore");
        }

        String location = ctx.get("location") != null ? ctx.get("location").toString() : null;
        String propType = ctx.get("propertyType") != null ? ctx.get("propertyType").toString() : null;
        BigDecimal maxPrice = ctx.get("budgetMaxInr") != null ? new BigDecimal(ctx.get("budgetMaxInr").toString()) : null;
        Integer bedrooms = ctx.get("bedrooms") instanceof Number n ? n.intValue() : null;

        // Appointment status lookup (query real appointments table!)
        if (containsAny(lower, "appointment status", "visit status", "my appointment", "my site visit", "అపాయింట్‌మెంట్ స్టేటస్", "విజిట్ స్టేటస్", "अपॉइंटमेंट स्थिति")) {
            List<Appointment> appts = realEstateService.listAppointmentsByPhone(tenant.getId(), phone);
            if (appts.isEmpty()) {
                String msg = tr(lang,
                        "I could not find any scheduled site visit appointment for your phone number. Would you like to schedule one?",
                        "మీ నంబర్‌పై షెడ్యూల్ చేసిన సైట్ విజిట్ అపాయింట్‌మెంట్ ఏదీ లేదు. మీరు ఒకటి షెడ్యూల్ చేయాలనుకుంటున్నారా?",
                        "आपके नंबर पर कोई निर्धारित साइट विजिट नहीं मिली। क्या आप एक शेड्यूल करना चाहते हैं?");
                return new TurnOutcome(msg, "APPOINTMENT_NOT_FOUND", 0.91, false, null, false, false, false, msg, List.of());
            }
            Appointment a = appts.get(appts.size() - 1);
            String msg = tr(lang,
                    "Your site visit at " + a.getLocation() + " is " + a.getStatus() + " for " + a.getAppointmentDate() + " at " + a.getAppointmentTime() + ".",
                    a.getLocation() + " వద్ద మీ సైట్ విజిట్ " + a.getAppointmentDate() + " ఉదయం " + a.getAppointmentTime() + " కు (" + a.getStatus() + ") నమోదైంది.",
                    a.getLocation() + " पर आपकी साइट विजिट " + a.getAppointmentDate() + " को " + a.getAppointmentTime() + " बजे (" + a.getStatus() + ") निर्धारित है।");
            return new TurnOutcome(msg, "APPOINTMENT_STATUS", 0.95, false, null, false, false, false, msg,
                    List.of(Map.of("appointmentId", a.getId(), "date", a.getAppointmentDate().toString(), "time", a.getAppointmentTime(), "location", a.getLocation(), "status", a.getStatus().name())));
        }

        // Direct location availability answer (e.g., "కూకట్పల్లిలో ఇళ్లు ఉన్నాయా?" or "Show properties in Kukatpally")
        if (location != null && maxPrice == null && containsAny(lower, "show", "available", "availability", "unnaya", "unnavi", "ఉన్నాయా", "ఉన్నాయి", "చూపించండి", "properties", "homes", "houses", "ఇళ్లు", "ఇల్లు", "flats", "ఫ్లాట్స్", "फ्लैट", "घर")) {
            List<Property> locMatches = realEstateService.searchEntities(tenant.getId(), location, propType, null, null);
            if (!locMatches.isEmpty()) {
                List<Map<String, Object>> data = locMatches.stream().limit(3).map(p -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", p.getId());
                    m.put("title", p.getTitle());
                    m.put("type", p.getPropertyType());
                    m.put("location", p.getLocation());
                    m.put("priceDisplay", p.getPriceDisplay());
                    m.put("areaSqft", p.getAreaSqft());
                    m.put("unitsAvailable", p.getUnitsAvailable());
                    m.put("reraId", p.getReraId());
                    m.put("possessionDate", p.getPossessionDate());
                    return m;
                }).toList();
                Property first = locMatches.get(0);
                String msg = tr(lang,
                        "Yes! We have " + locMatches.size() + " listing(s) in " + location + ". For example: " + first.getTitle() + " (" + first.getPropertyType() + ") at INR " + first.getPriceDisplay() + " with " + first.getUnitsAvailable() + " units available. What is your approximate budget?",
                        "అవును! " + location + " లో మా వద్ద " + locMatches.size() + " ప్రాపర్టీలు అందుబాటులో ఉన్నాయి. ఉదాహరణ: " + first.getTitle() + " (" + first.getPropertyType() + "), ధర ₹" + first.getPriceDisplay() + ", " + first.getUnitsAvailable() + " యూనిట్లు ఉన్నాయి. మీ బడ్జెట్ ఎంత?",
                        "जी हाँ! " + location + " में हमारे पास " + locMatches.size() + " विकल्प उपलब्ध हैं। उदाहरण: " + first.getTitle() + " (" + first.getPropertyType() + "), कीमत ₹" + first.getPriceDisplay() + "। आपका बजट कितना है?");
                return new TurnOutcome(msg, "PROPERTY_AVAILABILITY", 0.94, false, null, false, false, false,
                        "DB properties in " + location + ": " + data, data);
            }
        }

        // Site visit scheduling (English, Telugu, Hindi & phonetic voice transcriptions like "టుడేస్" / "టుమారో")
        if (containsAny(lower, "site visit", "visit", "appointment", "tomorrow", "today", "weekend", "two days", "2 days",
                "సైట్ విజిట్", "చూడాలి", "రేపు", "ఈరోజు", "ఈ రోజు", "టుడేస్", "టుడే", "టుమారో", "రెండు రోజు", "వచ్చే వారం", "ప్లాన్ చేస్తా",
                "साइट विजिट", "मुलाकात", "कल", "आज")) {
            LocalDate visitDate;
            if (containsAny(lower, "tomorrow", "రేపు", "టుమారో", "कल")) {
                visitDate = LocalDate.now().plusDays(1);
            } else if (containsAny(lower, "today", "ఈరోజు", "ఈ రోజు", "టుడే") && !containsAny(lower, "టుడేస్", "two days", "2 days")) {
                visitDate = LocalDate.now();
            } else if (containsAny(lower, "weekend", "వచ్చే వారం")) {
                visitDate = LocalDate.now().plusDays(4);
            } else {
                // Covers "2 days", "two days", "టుడేస్ లో ప్లాన్ చేస్తాం", "రెండు రోజుల్లో"
                visitDate = LocalDate.now().plusDays(2);
            }
            String customerName = call != null && call.getCustomer() != null ? call.getCustomer().getFullName() : "Caller " + phone;
            Appointment appt = realEstateService.createAppointment(new AppointmentRequest(
                    null, null, call != null ? call.getId() : null,
                    Enums.BusinessType.REAL_ESTATE,
                    customerName, phone, visitDate, "11:00 AM",
                    location != null ? location + " Project Site" : "ABC Properties Sales Lounge",
                    "Requested via AI Voice Assistant: " + raw
            ));
            String msg = tr(lang,
                    "Great! I have scheduled your site visit request for " + appt.getAppointmentDate() + " at " + appt.getAppointmentTime() + " (" + appt.getLocation() + "). Our sales team will confirm shortly.",
                    "చాలా మంచిది! మీ సైట్ విజిట్ అభ్యర్థన " + appt.getAppointmentDate() + " ఉదయం " + appt.getAppointmentTime() + " కు (" + appt.getLocation() + ") షెడ్యూల్ చేయబడింది. మా సేల్స్ బృందం త్వరలో నిర్ధారిస్తుంది.",
                    "बढ़िया! आपकी साइट विजिट " + appt.getAppointmentDate() + " को " + appt.getAppointmentTime() + " बजे (" + appt.getLocation() + ") के लिए शेड्यूल की गई है। हमारी सेल्स टीम शीघ्र पुष्टि करेगी।");
            return new TurnOutcome(msg, "SITE_VISIT_SCHEDULED", 0.94, false, null, false, false, false, msg,
                    List.of(Map.of("appointmentId", appt.getId(), "date", appt.getAppointmentDate().toString(), "location", appt.getLocation())));
        }

        // Progressive slot collection
        if (location == null) {
            String msg = tr(lang,
                    "Certainly! Which location in Hyderabad are you looking at? We have listings in Kukatpally, Gachibowli, Madhapur, Miyapur, and Kompally.",
                    "తప్పకుండా! మీరు ఏ ప్రాంతంలో ఫ్లాట్ కోసం చూస్తున్నారు? మా వద్ద కూకట్‌పల్లి, గచ్చిబౌలి, మాదాపూర్, మియాపూర్ మరియు కొంపల్లిలో ప్రాపర్టీలు ఉన్నాయి.",
                    "बिल्कुल! आप किस क्षेत्र में प्रॉपर्टी देख रहे हैं? हमारे पास कुकटपल्ली, गच्चीबौली, माधापुर, मियापुर और कोंपल्ली में विकल्प उपलब्ध हैं।");
            return new TurnOutcome(msg, "ASK_LOCATION", 0.88, false, null, false, false, false, msg, List.of());
        }

        if (maxPrice == null) {
            String typeText = propType != null ? propType : "property";
            String msg = tr(lang,
                    "Great choice! What is your approximate budget for a " + typeText + " in " + location + "?",
                    "చాలా మంచి ఎంపిక! " + location + " లో " + typeText + " కోసం మీ సుమారు బడ్జెట్ ఎంత?",
                    "बहुत बढ़िया! " + location + " में " + typeText + " के लिए आपका अनुमानित बजट कितना है?");
            return new TurnOutcome(msg, "ASK_BUDGET", 0.90, false, null, false, false, false, msg, List.of());
        }

        // Search actual database before responding
        List<Property> matches = realEstateService.searchEntities(tenant.getId(), location, propType, null, maxPrice.multiply(new BigDecimal("1.10")));
        if (matches.isEmpty()) {
            matches = realEstateService.searchEntities(tenant.getId(), location, propType, null, null);
        }

        // Save lead automatically
        String custName = call != null && call.getCustomer() != null ? call.getCustomer().getFullName() : "Caller " + phone;
        realEstateService.createLead(new PropertyLeadRequest(
                call != null ? call.getId() : null,
                custName, phone, location, propType != null ? propType : "ANY",
                null, maxPrice, bedrooms, null, raw, Enums.LeadStatus.QUALIFIED
        ));

        if (matches.isEmpty()) {
            String msg = tr(lang,
                    "Thank you. I currently do not see an exact matching property in " + location + " inside our database. I have saved your requirements and our sales team can follow up with upcoming options.",
                    "ధన్యవాదాలు. ప్రస్తుతానికి మా డేటాబేస్‌లో " + location + " లో సరిపోయే ప్రాపర్టీ లేదు. నేను మీ అవసరాలను సేవ్ చేశాను, మా సేల్స్ బృందం త్వరలో సంప్రదిస్తుంది.",
                    "धन्यवाद। फिलहाल हमारे डेटाबेस में " + location + " में सटीक विकल्प उपलब्ध नहीं है। मैंने आपकी आवश्यकताएँ सेव कर ली हैं और हमारी सेल्स टीम आपसे संपर्क करेगी।");
            return new TurnOutcome(msg, "PROPERTY_NO_MATCH", 0.91, false, null, false, false, false, msg, List.of());
        }

        List<Map<String, Object>> data = matches.stream().limit(3).map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("title", p.getTitle());
            m.put("type", p.getPropertyType());
            m.put("location", p.getLocation());
            m.put("priceDisplay", p.getPriceDisplay());
            m.put("areaSqft", p.getAreaSqft());
            m.put("unitsAvailable", p.getUnitsAvailable());
            m.put("reraId", p.getReraId());
            m.put("possessionDate", p.getPossessionDate());
            return m;
        }).toList();

        Property top = matches.get(0);
        String msg = tr(lang,
                "I found " + matches.size() + " matching option(s) in " + location + ". Top match: " + top.getTitle() + " (" + top.getPropertyType() + ", " + top.getAreaSqft() + " sq.ft) priced at " + top.getPriceDisplay() + ", " + top.getUnitsAvailable() + " units available, possession: " + top.getPossessionDate() + ", RERA: " + top.getReraId() + ". Would you like to schedule a site visit?",
                location + " లో " + matches.size() + " ప్రాపర్టీలు లభించాయి. ఉత్తమ ఎంపిక: " + top.getTitle() + " (" + top.getAreaSqft() + " చ.అ.), ధర " + top.getPriceDisplay() + ", " + top.getUnitsAvailable() + " యూనిట్లు అందుబాటులో ఉన్నాయి, RERA: " + top.getReraId() + ". మీరు సైట్ విజిట్ షెడ్యూల్ చేయాలనుకుంటున్నారా?",
                location + " में " + matches.size() + " विकल्प मिले हैं। शीर्ष विकल्प: " + top.getTitle() + " (" + top.getAreaSqft() + " वर्ग फुट), कीमत " + top.getPriceDisplay() + ", " + top.getUnitsAvailable() + " यूनिट उपलब्ध, RERA: " + top.getReraId() + "। क्या आप साइट विजिट शेड्यूल करना चाहेंगे?");
        return new TurnOutcome(msg, "PROPERTY_SEARCH_RESULTS", 0.96, false, null, false, false, false,
                "DB matched properties ONLY (do not invent): " + data, data);
    }

    private TurnOutcome handleSensitiveSecretWarning(String lang) {
        return new TurnOutcome(
                tr(lang,
                        "For your security, please NEVER share your OTP, ATM PIN, CVV, password, or full card number during a call. I have not stored or repeated it.",
                        "మీ భద్రత కోసం దయచేసి కాల్‌లో మీ OTP, ATM PIN, CVV, పాస్‌వర్డ్ లేదా పూర్తి కార్డ్ నంబర్‌ను ఎప్పుడూ షేర్ చేయకండి. నేను దాన్ని సేవ్ చేయలేదు.",
                        "आपकी सुरक्षा के लिए कृपया कॉल पर कभी भी अपना OTP, ATM PIN, CVV, पासवर्ड या पूरा कार्ड नंबर साझा न करें। मैंने इसे सेव नहीं किया है।"),
                "SECURITY_SECRET_BLOCKED", 0.99, false, null, false, false, true, null, List.of()
        );
    }

    private TurnOutcome handleHumanTransfer(Enums.BusinessType biz, String lang, CallRecord call) {
        String target = biz == Enums.BusinessType.BANKING ? "+91-40-4000-1099 (Bank Officer)" : "+91-40-4000-2099 (Sales Advisor)";
        auditService.log("CALL_TRANSFER_REQUESTED", "CALL_RECORD", call != null ? call.getCallSid() : "DIRECT", biz.name(),
                "Escalating call to " + target);
        return new TurnOutcome(
                tr(lang,
                        "Sure, I am transferring your call to our human representative (" + target + "). Please stay on the line.",
                        "తప్పకుండా, నేను మీ కాల్‌ను మా ప్రతినిధికి (" + target + ") బదిలీ చేస్తున్నాను. దయచేసి లైన్‌లో ఉండండి.",
                        "बिल्कुल, मैं आपकी कॉल हमारे प्रतिनिधि (" + target + ") को ट्रांसफर कर रहा हूँ। कृपया लाइन पर बने रहें।"),
                "HUMAN_TRANSFER", 0.97, true, target, false, false, true, null, List.of()
        );
    }

    private TurnOutcome handleEndCall(Enums.BusinessType biz, String lang) {
        String brand = biz == Enums.BusinessType.BANKING ? "ABC Bank" : "ABC Properties";
        return new TurnOutcome(
                tr(lang,
                        "Thank you for contacting " + brand + ". Have a wonderful day! Goodbye.",
                        brand + " ను సంప్రదించినందుకు ధన్యవాదాలు. మీ రోజు శుభప్రదంగా ఉండాలి!",
                        brand + " से संपर्क करने के लिए धन्यवाद। आपका दिन शुभ हो! नमस्ते।"),
                "END_CALL", 0.96, false, null, false, true, true, null, List.of()
        );
    }

    private TurnOutcome handleUnclearSpeech(CallSession session, String lang) {
        int count = 1;
        if (session != null) {
            count = (session.getSilenceCount() != null ? session.getSilenceCount() : 0) + 1;
            session.setSilenceCount(count);
        }
        if (count >= 3) {
            return new TurnOutcome(
                    tr(lang,
                            "I am still unable to hear you clearly. I will transfer you to a human representative for better assistance.",
                            "నాకు మీ మాట స్పష్టంగా వినిపించడం లేదు. మంచి సహాయం కోసం నేను మిమ్మల్ని మా ప్రతినిధికి కలుపుతున్నాను.",
                            "मुझे आपकी आवाज़ स्पष्ट नहीं सुनाई दे रही है। बेहतर सहायता के लिए मैं आपको हमारे प्रतिनिधि से जोड़ रहा हूँ।"),
                    "SILENCE_ESCALATION", 0.90, true, "Human Support Desk", false, false, true, null, List.of()
            );
        }
        return new TurnOutcome(
                tr(lang,
                        "Sorry, I did not catch that clearly. Could you please repeat your request?",
                        "క్షమించండి, నాకు స్పష్టంగా వినిపించలేదు. దయచేసి మరోసారి చెప్పగలరా?",
                        "क्षमा करें, मैं स्पष्ट रूप से नहीं सुन पाया। क्या आप कृपया दोबारा कह सकते हैं?"),
                "UNCLEAR_SPEECH", 0.85, false, null, false, false, true, null, List.of()
        );
    }

    private boolean isNoSpeechOrUnclear(String lower) {
        return lower.isBlank() || lower.equals("[silence]") || lower.equals("[noise]") || lower.length() < 2;
    }

    private boolean isHumanTransferRequest(String lower) {
        return containsAny(lower, "human", "representative", "executive", "real person", "talk to agent", "transfer call", "manager",
                "వ్యక్తితో మాట్లాడాలి", "ఏజెంట్", "ప్రతినిధి", "इंसान", "एजेंट", "प्रतिनिधि");
    }

    private boolean isEndCallRequest(String lower) {
        return containsAny(lower, "bye", "goodbye", "end call", "hang up", "thank you bye", "వెళ్తున్నాను", "బై", "अलविदा", "बाय");
    }

    private boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    private String tr(String lang, String en, String te, String hi) {
        if ("te-IN".equals(lang)) return te;
        if ("hi-IN".equals(lang)) return hi;
        return en;
    }

    private void saveMessage(Conversation conv, Enums.MessageRole role, String lang, String content,
                             String intent, double confidence, String mode) {
        ConversationMessage m = new ConversationMessage();
        m.setConversation(conv);
        m.setRole(role);
        m.setLanguage(lang);
        m.setContent(content);
        m.setDetectedIntent(intent);
        m.setConfidence(BigDecimal.valueOf(confidence));
        m.setProviderMode(mode);
        messageRepository.save(m);
    }

    private BigDecimal extractAmountInr(String raw, Map<String, Object> ctx) {
        if (raw != null) {
            Matcher lm = BUDGET_LAKH_PATTERN.matcher(raw);
            if (lm.find()) return new BigDecimal(lm.group(1)).multiply(new BigDecimal("100000"));
            Matcher cm = BUDGET_CR_PATTERN.matcher(raw);
            if (cm.find()) return new BigDecimal(cm.group(1)).multiply(new BigDecimal("10000000"));
        }
        if (ctx != null && ctx.get("loanAmountInr") != null) {
            return new BigDecimal(ctx.get("loanAmountInr").toString());
        }
        return null;
    }

    private String formatShortInr(BigDecimal amount) {
        BigDecimal cr = new BigDecimal("10000000");
        BigDecimal lakh = new BigDecimal("100000");
        if (amount.compareTo(cr) >= 0) {
            return "INR " + amount.divide(cr, 2, java.math.RoundingMode.HALF_UP) + " Cr";
        }
        if (amount.compareTo(lakh) >= 0) {
            return "INR " + amount.divide(lakh, 1, java.math.RoundingMode.HALF_UP) + " Lakhs";
        }
        return "INR " + String.format("%,d", amount.longValue());
    }

    private String buildVerifiedLlmContext(Tenant tenant, Enums.BusinessType businessType, boolean authVerified,
                                           TurnOutcome outcome, Map<String, Object> ctx,
                                           List<BankingKnowledgeService.ScoredEntry> retrievedKb,
                                           int turnCount) {
        StringBuilder sb = new StringBuilder();
        LocalDate today = LocalDate.now();
        sb.append("currentDate=").append(today).append(" (").append(today.getDayOfWeek()).append(")\n");
        sb.append("turnCount=").append(turnCount).append("\n");
        sb.append("authVerified=").append(authVerified).append("\n");
        sb.append("detectedIntent=").append(outcome.intent()).append("\n");
        if (outcome.contextForLlm() != null && !outcome.contextForLlm().isBlank()) {
            sb.append("verifiedTurnResult=").append(outcome.contextForLlm()).append("\n");
        }
        if (businessType == Enums.BusinessType.BANKING) {
            sb.append("verifiedBranches=Kukatpally (ABCB0001001), Hitech City (ABCB0001002), Banjara Hills (ABCB0001003), Hours Mon-Sat 9:30 AM-4:30 PM IST (2nd/4th Saturdays & public holidays closed).\n");
            sb.append("liveCreditScoreAvailable=false (never invent a CIBIL/credit score; state demo limitation clearly).\n");
            sb.append("liveLoanApplicationTrackingAvailable=false (do not invent loan application status).\n");
            List<LoanProduct> loans = bankingService.getLoanProducts(tenant.getId());
            if (!loans.isEmpty()) {
                sb.append("verifiedLoanProducts=");
                for (LoanProduct l : loans) {
                    sb.append(l.getLoanName()).append(" (")
                            .append(l.getInterestRateMin()).append("%–").append(l.getInterestRateMax())
                            .append("%, max ").append(l.getMaxTenureYears()).append(" yrs, ")
                            .append(l.getEligibilityCriteria()).append("); ");
                }
                sb.append("\n");
            }
            if (retrievedKb != null && !retrievedKb.isEmpty()) {
                sb.append("retrievedBankingKnowledge:\n");
                for (BankingKnowledgeService.ScoredEntry se : retrievedKb) {
                    BankingKnowledgeEntry e = se.entry();
                    sb.append("- [").append(e.getCategory()).append(" / ").append(e.getTopicKey())
                            .append(" | source=").append(e.getSourceLabel())
                            .append(" | confirmAtBranch=").append(Boolean.TRUE.equals(e.getRequiresBranchConfirmation()))
                            .append("] ").append(e.getTitle()).append(": ").append(e.getContentEn()).append("\n");
                }
            }
        } else {
            sb.append("collectedSlots=").append(ctx).append("\n");
            if (outcome.structuredData() != null && !outcome.structuredData().isEmpty()) {
                sb.append("verifiedDbMatches=").append(outcome.structuredData()).append("\n");
            }
            // Always supply real DB property inventory so the LLM never claims data is missing when listings exist
            List<Property> allProps = realEstateService.searchEntities(tenant.getId(), null, null, null, null);
            if (!allProps.isEmpty()) {
                sb.append("allDatabaseProperties:\n");
                for (Property p : allProps) {
                    sb.append("- ").append(p.getTitle())
                            .append(" | ").append(p.getPropertyType())
                            .append(" | ").append(p.getLocation())
                            .append(" | ").append(p.getAreaSqft()).append(" sqft")
                            .append(" | INR ").append(p.getPriceDisplay())
                            .append(" | ").append(p.getUnitsAvailable()).append(" units (").append(p.getAvailabilityStatus()).append(")")
                            .append(" | Possession: ").append(p.getPossessionDate())
                            .append(" | RERA: ").append(p.getReraId())
                            .append("\n");
                }
            }
            sb.append("supportedLocations=").append(KNOWN_LOCATIONS).append("\n");
        }
        return sb.toString();
    }

    private Map<String, Object> readContext(CallSession session) {
        if (session == null || session.getContextJson() == null || session.getContextJson().isBlank()) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(session.getContextJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    private void writeContext(CallSession session, Map<String, Object> ctx) {
        try {
            session.setContextJson(objectMapper.writeValueAsString(ctx));
        } catch (Exception e) {
            log.warn("Could not serialize session context: {}", e.getMessage());
        }
    }

    private record TurnOutcome(
            String reply,
            String intent,
            double confidence,
            boolean requiresHumanTransfer,
            String transferTarget,
            boolean requiresAuth,
            boolean shouldEndCall,
            boolean skipLlm,
            String contextForLlm,
            List<Map<String, Object>> structuredData
    ) {}
}

