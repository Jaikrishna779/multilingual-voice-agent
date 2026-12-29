package com.voiceagent.repository;

import com.voiceagent.entity.Complaint;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {
    List<Complaint> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
}

