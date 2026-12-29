package com.voiceagent.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "business_profiles", uniqueConstraints = {
        @UniqueConstraint(name = "uq_tenant_business", columnNames = {"tenant_id", "business_type"})
})
public class BusinessProfile extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, length = 20)
    private Enums.BusinessType businessType;

    @Column(name = "business_name", nullable = false, length = 150)
    private String businessName;

    @Column(length = 255)
    private String tagline;

    @Column(name = "support_phone", length = 30)
    private String supportPhone;

    @Column(name = "support_email", length = 150)
    private String supportEmail;

    @Column(name = "default_language", nullable = false, length = 10)
    private String defaultLanguage = "en-IN";

    @Column(name = "supported_languages", nullable = false, length = 100)
    private String supportedLanguages = "te-IN,en-IN,hi-IN";

    @Column(name = "business_hours", length = 150)
    private String businessHours;

    @Column(name = "transfer_phone", length = 30)
    private String transferPhone;

    @Column(name = "branch_info_json", columnDefinition = "TEXT")
    private String branchInfoJson;

    @Column(name = "faqs_json", columnDefinition = "TEXT")
    private String faqsJson;

    @Column(nullable = false)
    private Boolean active = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public Enums.BusinessType getBusinessType() { return businessType; }
    public void setBusinessType(Enums.BusinessType businessType) { this.businessType = businessType; }
    public String getBusinessName() { return businessName; }
    public void setBusinessName(String businessName) { this.businessName = businessName; }
    public String getTagline() { return tagline; }
    public void setTagline(String tagline) { this.tagline = tagline; }
    public String getSupportPhone() { return supportPhone; }
    public void setSupportPhone(String supportPhone) { this.supportPhone = supportPhone; }
    public String getSupportEmail() { return supportEmail; }
    public void setSupportEmail(String supportEmail) { this.supportEmail = supportEmail; }
    public String getDefaultLanguage() { return defaultLanguage; }
    public void setDefaultLanguage(String defaultLanguage) { this.defaultLanguage = defaultLanguage; }
    public String getSupportedLanguages() { return supportedLanguages; }
    public void setSupportedLanguages(String supportedLanguages) { this.supportedLanguages = supportedLanguages; }
    public String getBusinessHours() { return businessHours; }
    public void setBusinessHours(String businessHours) { this.businessHours = businessHours; }
    public String getTransferPhone() { return transferPhone; }
    public void setTransferPhone(String transferPhone) { this.transferPhone = transferPhone; }
    public String getBranchInfoJson() { return branchInfoJson; }
    public void setBranchInfoJson(String branchInfoJson) { this.branchInfoJson = branchInfoJson; }
    public String getFaqsJson() { return faqsJson; }
    public void setFaqsJson(String faqsJson) { this.faqsJson = faqsJson; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}

