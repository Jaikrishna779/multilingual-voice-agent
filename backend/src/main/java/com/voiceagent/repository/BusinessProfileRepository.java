package com.voiceagent.repository;

import com.voiceagent.entity.BusinessProfile;
import com.voiceagent.entity.Enums;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BusinessProfileRepository extends JpaRepository<BusinessProfile, Long> {
    List<BusinessProfile> findByTenantId(Long tenantId);
    Optional<BusinessProfile> findByTenantIdAndBusinessType(Long tenantId, Enums.BusinessType businessType);
}

