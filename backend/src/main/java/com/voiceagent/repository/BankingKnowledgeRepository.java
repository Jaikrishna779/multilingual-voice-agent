package com.voiceagent.repository;

import com.voiceagent.entity.BankingKnowledgeEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BankingKnowledgeRepository extends JpaRepository<BankingKnowledgeEntry, Long> {
    List<BankingKnowledgeEntry> findByTenantIdOrderByCategoryAscTitleAsc(Long tenantId);
    List<BankingKnowledgeEntry> findByTenantIdAndEnabledTrueOrderByCategoryAscTitleAsc(Long tenantId);
    List<BankingKnowledgeEntry> findByTenantIdAndCategoryIgnoreCaseOrderByTitleAsc(Long tenantId, String category);
    Optional<BankingKnowledgeEntry> findByTenantIdAndTopicKey(Long tenantId, String topicKey);
}

