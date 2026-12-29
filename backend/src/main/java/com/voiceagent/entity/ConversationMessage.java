package com.voiceagent.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "conversation_messages")
public class ConversationMessage extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Enums.MessageRole role;

    @Column(nullable = false, length = 10)
    private String language = "en-IN";

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "detected_intent", length = 100)
    private String detectedIntent;

    @Column(precision = 4, scale = 3)
    private BigDecimal confidence;

    @Column(name = "provider_mode", length = 40)
    private String providerMode = "MOCK";

    @Column(name = "metadata_json", columnDefinition = "TEXT")
    private String metadataJson;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Conversation getConversation() { return conversation; }
    public void setConversation(Conversation conversation) { this.conversation = conversation; }
    public Enums.MessageRole getRole() { return role; }
    public void setRole(Enums.MessageRole role) { this.role = role; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getDetectedIntent() { return detectedIntent; }
    public void setDetectedIntent(String detectedIntent) { this.detectedIntent = detectedIntent; }
    public BigDecimal getConfidence() { return confidence; }
    public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }
    public String getProviderMode() { return providerMode; }
    public void setProviderMode(String providerMode) { this.providerMode = providerMode; }
    public String getMetadataJson() { return metadataJson; }
    public void setMetadataJson(String metadataJson) { this.metadataJson = metadataJson; }
}

