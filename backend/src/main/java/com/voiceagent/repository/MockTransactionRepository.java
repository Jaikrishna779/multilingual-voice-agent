package com.voiceagent.repository;

import com.voiceagent.entity.MockTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MockTransactionRepository extends JpaRepository<MockTransaction, Long> {
    List<MockTransaction> findByTenantIdOrderByTxnDateDesc(Long tenantId);
    List<MockTransaction> findByAccountIdOrderByTxnDateDesc(Long accountId);
}

