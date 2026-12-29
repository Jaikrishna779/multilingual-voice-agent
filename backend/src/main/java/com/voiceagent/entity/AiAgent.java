package com.voiceagent.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ai_agents")
public class AiAgent extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "business_profile_id", nullable = false)
    private BusinessProfile businessProfile;

    @Column(name = "agent_code", nullable = false, unique = true, length = 64)
    private String agentCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, length = 20)
    private Enums.BusinessType businessType;

    @Column(length = 500)
    private String description;

    @Column(name = "default_language", nullable = false, length = 10)
    private String defaultLanguage = "en-IN";

    @Column(name = "supported_languages", nullable = false, length = 100)
    private String supportedLanguages = "te-IN,en-IN,hi-IN";

    @Column(name = "voice_name", length = 60)
    private String voiceName = "alloy";

    @Column(name = "greeting_en", length = 500)
    private String greetingEn;

    @Column(name = "greeting_te", length = 500)
    private String greetingTe;

    @Column(name = "greeting_hi", length = 500)
    private String greetingHi;

    @Column(name = "system_prompt_override", columnDefinition = "TEXT")
    private String systemPromptOverride;

    @Column(precision = 3, scale = 2)
    private BigDecimal temperature = new BigDecimal("0.30");

    @Column(name = "max_tokens")
    private Integer maxTokens = 400;

    @Column(nullable = false)
    private Boolean enabled = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public BusinessProfile getBusinessProfile() { return businessProfile; }
    public void setBusinessProfile(BusinessProfile businessProfile) { this.businessProfile = businessProfile; }
    public String getAgentCode() { return agentCode; }
    public void setAgentCode(String agentCode) { this.agentCode = agentCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Enums.BusinessType getBusinessType() { return businessType; }
    public void setBusinessType(Enums.BusinessType businessType) { this.businessType = businessType; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getDefaultLanguage() { return defaultLanguage; }
    public void setDefaultLanguage(String defaultLanguage) { this.defaultLanguage = defaultLanguage; }
    public String getSupportedLanguages() { return supportedLanguages; }
    public void setSupportedLanguages(String supportedLanguages) { this.supportedLanguages = supportedLanguages; }
    public String getVoiceName() { return voiceName; }
    public void setVoiceName(String voiceName) { this.voiceName = voiceName; }
    public String getGreetingEn() { return greetingEn; }
    public void setGreetingEn(String greetingEn) { this.greetingEn = greetingEn; }
    public String getGreetingTe() { return greetingTe; }
    public void setGreetingTe(String greetingTe) { this.greetingTe = greetingTe; }
    public String getGreetingHi() { return greetingHi; }
    public void setGreetingHi(String greetingHi) { this.greetingHi = greetingHi; }
    public String getSystemPromptOverride() { return systemPromptOverride; }
    public void setSystemPromptOverride(String systemPromptOverride) { this.systemPromptOverride = systemPromptOverride; }
    public BigDecimal getTemperature() { return temperature; }
    public void setTemperature(BigDecimal temperature) { this.temperature = temperature; }
    public Integer getMaxTokens() { return maxTokens; }
    public void setMaxTokens(Integer maxTokens) { this.maxTokens = maxTokens; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
}

