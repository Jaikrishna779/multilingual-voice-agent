package com.voiceagent.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

@Entity
@Table(name = "banking_knowledge_entries",
        uniqueConstraints = @UniqueConstraint(name = "uq_bke_tenant_topic", columnNames = {"tenant_id", "topic_key"}),
        indexes = {
                @Index(name = "idx_bke_tenant_cat", columnList = "tenant_id,category,enabled")
        })
public class BankingKnowledgeEntry extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Column(name = "category", nullable = false, length = 40)
    private String category;

    @Column(name = "topic_key", nullable = false, length = 80)
    private String topicKey;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "keywords", nullable = false, columnDefinition = "TEXT")
    private String keywords;

    @Column(name = "content_en", nullable = false, columnDefinition = "TEXT")
    private String contentEn;

    @Column(name = "content_te", nullable = false, columnDefinition = "TEXT")
    private String contentTe;

    @Column(name = "content_hi", nullable = false, columnDefinition = "TEXT")
    private String contentHi;

    @Column(name = "source_label", nullable = false, length = 50)
    private String sourceLabel = "STANDARD_BANKING_PROCEDURE";

    @Column(name = "requires_auth", nullable = false)
    private Boolean requiresAuth = false;

    @Column(name = "requires_branch_confirmation", nullable = false)
    private Boolean requiresBranchConfirmation = false;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Tenant getTenant() { return tenant; }
    public void setTenant(Tenant tenant) { this.tenant = tenant; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getTopicKey() { return topicKey; }
    public void setTopicKey(String topicKey) { this.topicKey = topicKey; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getKeywords() { return keywords; }
    public void setKeywords(String keywords) { this.keywords = keywords; }

    public String getContentEn() { return contentEn; }
    public void setContentEn(String contentEn) { this.contentEn = contentEn; }

    public String getContentTe() { return contentTe; }
    public void setContentTe(String contentTe) { this.contentTe = contentTe; }

    public String getContentHi() { return contentHi; }
    public void setContentHi(String contentHi) { this.contentHi = contentHi; }

    public String getSourceLabel() { return sourceLabel; }
    public void setSourceLabel(String sourceLabel) { this.sourceLabel = sourceLabel; }

    public Boolean getRequiresAuth() { return requiresAuth; }
    public void setRequiresAuth(Boolean requiresAuth) { this.requiresAuth = requiresAuth; }

    public Boolean getRequiresBranchConfirmation() { return requiresBranchConfirmation; }
    public void setRequiresBranchConfirmation(Boolean requiresBranchConfirmation) { this.requiresBranchConfirmation = requiresBranchConfirmation; }

    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
}

