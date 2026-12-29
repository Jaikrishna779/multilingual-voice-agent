package com.voiceagent.repository;

import com.voiceagent.entity.AiAgent;
import com.voiceagent.entity.Enums;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AiAgentRepository extends JpaRepository<AiAgent, Long> {
    List<AiAgent> findByTenantId(Long tenantId);
    Optional<AiAgent> findByAgentCode(String agentCode);
    Optional<AiAgent> findFirstByTenantIdAndBusinessTypeAndEnabledTrue(Long tenantId, Enums.BusinessType businessType);
}

