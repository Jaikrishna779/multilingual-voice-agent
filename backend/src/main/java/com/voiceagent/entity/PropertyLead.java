package com.voiceagent.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "property_leads")
public class PropertyLead extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "call_record_id")
    private CallRecord callRecord;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "phone_number", nullable = false, length = 30)
    private String phoneNumber;

    @Column(name = "preferred_location", length = 150)
    private String preferredLocation;

    @Column(name = "property_type", length = 40)
    private String propertyType;

    @Column(name = "budget_min_inr", precision = 14, scale = 2)
    private BigDecimal budgetMinInr;

    @Column(name = "budget_max_inr", precision = 14, scale = 2)
    private BigDecimal budgetMaxInr;

    private Integer bedrooms;

    @Column(name = "preferred_site_visit_date")
    private LocalDate preferredSiteVisitDate;

    @Column(columnDefinition = "TEXT")
    private String requirements;

    @Enumerated(EnumType.STRING)
    @Column(name = "lead_status", nullable = false, length = 30)
    private Enums.LeadStatus leadStatus = Enums.LeadStatus.NEW;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public Customer getCustomer() { return customer; }
    public void setCustomer(Customer customer) { this.customer = customer; }
    public CallRecord getCallRecord() { return callRecord; }
    public void setCallRecord(CallRecord callRecord) { this.callRecord = callRecord; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getPreferredLocation() { return preferredLocation; }
    public void setPreferredLocation(String preferredLocation) { this.preferredLocation = preferredLocation; }
    public String getPropertyType() { return propertyType; }
    public void setPropertyType(String propertyType) { this.propertyType = propertyType; }
    public BigDecimal getBudgetMinInr() { return budgetMinInr; }
    public void setBudgetMinInr(BigDecimal budgetMinInr) { this.budgetMinInr = budgetMinInr; }
    public BigDecimal getBudgetMaxInr() { return budgetMaxInr; }
    public void setBudgetMaxInr(BigDecimal budgetMaxInr) { this.budgetMaxInr = budgetMaxInr; }
    public Integer getBedrooms() { return bedrooms; }
    public void setBedrooms(Integer bedrooms) { this.bedrooms = bedrooms; }
    public LocalDate getPreferredSiteVisitDate() { return preferredSiteVisitDate; }
    public void setPreferredSiteVisitDate(LocalDate preferredSiteVisitDate) { this.preferredSiteVisitDate = preferredSiteVisitDate; }
    public String getRequirements() { return requirements; }
    public void setRequirements(String requirements) { this.requirements = requirements; }
    public Enums.LeadStatus getLeadStatus() { return leadStatus; }
    public void setLeadStatus(Enums.LeadStatus leadStatus) { this.leadStatus = leadStatus; }
}
