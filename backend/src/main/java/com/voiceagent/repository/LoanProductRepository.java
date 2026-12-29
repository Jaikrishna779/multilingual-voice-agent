package com.voiceagent.repository;

import com.voiceagent.entity.LoanProduct;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LoanProductRepository extends JpaRepository<LoanProduct, Long> {
    List<LoanProduct> findByTenantIdAndActiveTrue(Long tenantId);
    Optional<LoanProduct> findByProductCode(String productCode);
}

