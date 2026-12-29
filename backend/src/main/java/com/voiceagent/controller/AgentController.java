package com.voiceagent.controller;

import com.voiceagent.dto.ApiDtos.AgentDto;
import com.voiceagent.dto.ApiDtos.AgentUpsertRequest;
import com.voiceagent.entity.AiAgent;
import com.voiceagent.entity.BusinessProfile;
import com.voiceagent.entity.Tenant;
import com.voiceagent.exception.ResourceNotFoundException;
import com.voiceagent.repository.AiAgentRepository;
import com.voiceagent.repository.BusinessProfileRepository;
import com.voiceagent.service.AuditService;
import com.voiceagent.util.TenantContextUtil;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/agents")
public class AgentController {

    private final AiAgentRepository aiAgentRepository;
    private final BusinessProfileRepository businessProfileRepository;
    private final TenantContextUtil tenantContextUtil;
    private final AuditService auditService;

    public AgentController(AiAgentRepository aiAgentRepository,
                           BusinessProfileRepository businessProfileRepository,
                           TenantContextUtil tenantContextUtil,
                           AuditService auditService) {
        this.aiAgentRepository = aiAgentRepository;
        this.businessProfileRepository = businessProfileRepository;
        this.tenantContextUtil = tenantContextUtil;
        this.auditService = auditService;
    }

    @GetMapping
    public List<AgentDto> listAgents() {
        return aiAgentRepository.findByTenantId(tenantContextUtil.getCurrentTenantId())
                .stream().map(this::toDto).toList();
    }

    @GetMapping("/{id}")
    public AgentDto getAgent(@PathVariable Long id) {
        AiAgent a = aiAgentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AI agent not found: " + id));
        return toDto(a);
    }

    @PostMapping
    public AgentDto createAgent(@Valid @RequestBody AgentUpsertRequest req) {
        Tenant tenant = tenantContextUtil.getCurrentTenant();
        BusinessProfile bp = businessProfileRepository.findByTenantIdAndBusinessType(tenant.getId(), req.businessType())
                .orElseThrow(() -> new ResourceNotFoundException("Business profile not found for " + req.businessType()));
        AiAgent a = new AiAgent();
        a.setTenant(tenant);
        a.setBusinessProfile(bp);
        a.setAgentCode(req.businessType().name() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        apply(a, req);
        a = aiAgentRepository.save(a);
        auditService.log("AGENT_CREATED", "AI_AGENT", a.getAgentCode(), a.getBusinessType().name(), "Created AI agent " + a.getName());
        return toDto(a);
    }

    @PutMapping("/{id}")
    public AgentDto updateAgent(@PathVariable Long id, @Valid @RequestBody AgentUpsertRequest req) {
        AiAgent a = aiAgentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AI agent not found: " + id));
        apply(a, req);
        a = aiAgentRepository.save(a);
        auditService.log("AGENT_UPDATED", "AI_AGENT", a.getAgentCode(), a.getBusinessType().name(),
                "Updated AI agent enabled=" + a.getEnabled() + ", lang=" + a.getDefaultLanguage());
        return toDto(a);
    }

    private void apply(AiAgent a, AgentUpsertRequest req) {
        a.setName(req.name());
        a.setBusinessType(req.businessType());
        if (req.description() != null) a.setDescription(req.description());
        if (req.defaultLanguage() != null) a.setDefaultLanguage(req.defaultLanguage());
        if (req.supportedLanguages() != null) a.setSupportedLanguages(req.supportedLanguages());
        if (req.voiceName() != null) a.setVoiceName(req.voiceName());
        if (req.greetingEn() != null) a.setGreetingEn(req.greetingEn());
        if (req.greetingTe() != null) a.setGreetingTe(req.greetingTe());
        if (req.greetingHi() != null) a.setGreetingHi(req.greetingHi());
        if (req.systemPromptOverride() != null) a.setSystemPromptOverride(req.systemPromptOverride());
        a.setTemperature(req.temperature() != null ? req.temperature() : new BigDecimal("0.30"));
        a.setMaxTokens(req.maxTokens() != null ? req.maxTokens() : 350);
        a.setEnabled(req.enabled() != null ? req.enabled() : true);
    }

    private AgentDto toDto(AiAgent a) {
        return new AgentDto(
                a.getId(), a.getAgentCode(), a.getName(), a.getBusinessType(),
                a.getBusinessProfile() != null ? a.getBusinessProfile().getBusinessName() : "",
                a.getDescription(), a.getDefaultLanguage(), a.getSupportedLanguages(),
                a.getVoiceName(), a.getGreetingEn(), a.getGreetingTe(), a.getGreetingHi(),
                a.getSystemPromptOverride(), a.getTemperature(), a.getMaxTokens(), a.getEnabled()
        );
    }
}

