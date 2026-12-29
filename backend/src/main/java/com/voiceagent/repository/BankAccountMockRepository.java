package com.voiceagent.repository;

import com.voiceagent.entity.BankAccountMock;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BankAccountMockRepository extends JpaRepository<BankAccountMock, Long> {
    List<BankAccountMock> findByTenantId(Long tenantId);
    List<BankAccountMock> findByTenantIdAndCustomerId(Long tenantId, Long customerId);
    Optional<BankAccountMock> findByAccountReferenceId(String accountReferenceId);
}

