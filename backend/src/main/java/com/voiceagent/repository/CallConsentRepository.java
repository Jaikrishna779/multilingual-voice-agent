package com.voiceagent.repository;

import com.voiceagent.entity.CallConsent;
import com.voiceagent.entity.Enums;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CallConsentRepository extends JpaRepository<CallConsent, Long> {
    List<CallConsent> findByTenantIdOrderByUpdatedAtDesc(Long tenantId);
    Optional<CallConsent> findByTenantIdAndPhoneNumberAndBusinessType(Long tenantId, String phoneNumber, Enums.BusinessType businessType);
}

