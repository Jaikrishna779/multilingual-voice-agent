package com.voiceagent.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "customers", uniqueConstraints = {
        @UniqueConstraint(name = "uq_customer_tenant_phone_biz", columnNames = {"tenant_id", "phone_number", "business_category"})
})
public class Customer extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "phone_number", nullable = false, length = 30)
    private String phoneNumber;

    @Column(length = 150)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_category", nullable = false, length = 20)
    private Enums.BusinessType businessCategory;

    @Column(name = "preferred_language", nullable = false, length = 10)
    private String preferredLanguage = "en-IN";

    @Column(columnDefinition = "TEXT")
    private String requirements;

    @Enumerated(EnumType.STRING)
    @Column(name = "lead_status", nullable = false, length = 30)
    private Enums.LeadStatus leadStatus = Enums.LeadStatus.NEW;

    @Column(name = "verified_for_banking", nullable = false)
    private Boolean verifiedForBanking = false;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public Enums.BusinessType getBusinessCategory() { return businessCategory; }
    public void setBusinessCategory(Enums.BusinessType businessCategory) { this.businessCategory = businessCategory; }
    public String getPreferredLanguage() { return preferredLanguage; }
    public void setPreferredLanguage(String preferredLanguage) { this.preferredLanguage = preferredLanguage; }
    public String getRequirements() { return requirements; }
    public void setRequirements(String requirements) { this.requirements = requirements; }
    public Enums.LeadStatus getLeadStatus() { return leadStatus; }
    public void setLeadStatus(Enums.LeadStatus leadStatus) { this.leadStatus = leadStatus; }
    public Boolean getVerifiedForBanking() { return verifiedForBanking; }
    public void setVerifiedForBanking(Boolean verifiedForBanking) { this.verifiedForBanking = verifiedForBanking; }
}

