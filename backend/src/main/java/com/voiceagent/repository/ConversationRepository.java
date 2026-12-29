package com.voiceagent.repository;

import com.voiceagent.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    Optional<Conversation> findByCallRecordId(Long callRecordId);
    List<Conversation> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
}

