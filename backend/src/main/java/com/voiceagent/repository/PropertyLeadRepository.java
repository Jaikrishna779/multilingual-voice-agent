package com.voiceagent.repository;

import com.voiceagent.entity.PropertyLead;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PropertyLeadRepository extends JpaRepository<PropertyLead, Long> {
    List<PropertyLead> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
}

