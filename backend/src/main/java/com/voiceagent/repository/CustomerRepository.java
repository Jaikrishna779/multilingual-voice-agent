package com.voiceagent.repository;

import com.voiceagent.entity.Customer;
import com.voiceagent.entity.Enums;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    List<Customer> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<Customer> findByTenantIdAndBusinessCategoryOrderByCreatedAtDesc(Long tenantId, Enums.BusinessType businessCategory);
    Optional<Customer> findByTenantIdAndPhoneNumberAndBusinessCategory(Long tenantId, String phoneNumber, Enums.BusinessType businessCategory);
    long countByTenantId(Long tenantId);
    long countByTenantIdAndBusinessCategory(Long tenantId, Enums.BusinessType businessCategory);
}

