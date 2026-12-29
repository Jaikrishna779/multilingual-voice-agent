package com.voiceagent.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "call_records")
public class CallRecord extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "call_sid", nullable = false, unique = true, length = 100)
    private String callSid;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "agent_id")
    private AiAgent agent;

    @Column(name = "customer_phone", nullable = false, length = 30)
    private String customerPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_type", nullable = false, length = 20)
    private Enums.BusinessType businessType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.CallDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.TelephonyProviderType provider = Enums.TelephonyProviderType.SIMULATOR;

    @Column(name = "mode_label", nullable = false, length = 40)
    private String modeLabel = "MOCK_SIMULATOR";

    @Column(nullable = false, length = 10)
    private String language = "en-IN";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.CallStatus status = Enums.CallStatus.INITIATED;

    @Column(length = 255)
    private String purpose;

    @Column(name = "call_result", length = 255)
    private String callResult;

    @Column(name = "transfer_target", length = 100)
    private String transferTarget;

    @Column(name = "retry_count", nullable = false)
    private Integer retryCount = 0;

    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "duration_seconds", nullable = false)
    private Integer durationSeconds = 0;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public String getCallSid() { return callSid; }
    public void setCallSid(String callSid) { this.callSid = callSid; }
    public Customer getCustomer() { return customer; }
    public void setCustomer(Customer customer) { this.customer = customer; }
    public AiAgent getAgent() { return agent; }
    public void setAgent(AiAgent agent) { this.agent = agent; }
    public String getCustomerPhone() { return customerPhone; }
    public void setCustomerPhone(String customerPhone) { this.customerPhone = customerPhone; }
    public Enums.BusinessType getBusinessType() { return businessType; }
    public void setBusinessType(Enums.BusinessType businessType) { this.businessType = businessType; }
    public Enums.CallDirection getDirection() { return direction; }
    public void setDirection(Enums.CallDirection direction) { this.direction = direction; }
    public Enums.TelephonyProviderType getProvider() { return provider; }
    public void setProvider(Enums.TelephonyProviderType provider) { this.provider = provider; }
    public String getModeLabel() { return modeLabel; }
    public void setModeLabel(String modeLabel) { this.modeLabel = modeLabel; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public Enums.CallStatus getStatus() { return status; }
    public void setStatus(Enums.CallStatus status) { this.status = status; }
    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }
    public String getCallResult() { return callResult; }
    public void setCallResult(String callResult) { this.callResult = callResult; }
    public String getTransferTarget() { return transferTarget; }
    public void setTransferTarget(String transferTarget) { this.transferTarget = transferTarget; }
    public Integer getRetryCount() { return retryCount; }
    public void setRetryCount(Integer retryCount) { this.retryCount = retryCount; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
}

