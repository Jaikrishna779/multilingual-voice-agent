package com.voiceagent.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "call_sessions")
public class CallSession extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "call_record_id", nullable = false, unique = true)
    private CallRecord callRecord;

    @Column(name = "session_token", nullable = false, unique = true, length = 120)
    private String sessionToken;

    @Column(name = "current_language", nullable = false, length = 10)
    private String currentLanguage = "en-IN";

    @Column(name = "auth_verified", nullable = false)
    private Boolean authVerified = false;

    @Column(name = "auth_verified_at")
    private LocalDateTime authVerifiedAt;

    @Column(name = "fallback_count", nullable = false)
    private Integer fallbackCount = 0;

    @Column(name = "silence_count", nullable = false)
    private Integer silenceCount = 0;

    @Column(name = "context_json", columnDefinition = "TEXT")
    private String contextJson = "{}";

    @Column(nullable = false)
    private Boolean active = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }
    public CallRecord getCallRecord() { return callRecord; }
    public void setCallRecord(CallRecord callRecord) { this.callRecord = callRecord; }
    public String getSessionToken() { return sessionToken; }
    public void setSessionToken(String sessionToken) { this.sessionToken = sessionToken; }
    public String getCurrentLanguage() { return currentLanguage; }
    public void setCurrentLanguage(String currentLanguage) { this.currentLanguage = currentLanguage; }
    public Boolean getAuthVerified() { return authVerified; }
    public void setAuthVerified(Boolean authVerified) { this.authVerified = authVerified; }
    public LocalDateTime getAuthVerifiedAt() { return authVerifiedAt; }
    public void setAuthVerifiedAt(LocalDateTime authVerifiedAt) { this.authVerifiedAt = authVerifiedAt; }
    public Integer getFallbackCount() { return fallbackCount; }
    public void setFallbackCount(Integer fallbackCount) { this.fallbackCount = fallbackCount; }
    public Integer getSilenceCount() { return silenceCount; }
    public void setSilenceCount(Integer silenceCount) { this.silenceCount = silenceCount; }
    public String getContextJson() { return contextJson; }
    public void setContextJson(String contextJson) { this.contextJson = contextJson; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}

