package com.voiceagent.repository;

import com.voiceagent.entity.CallRecord;
import com.voiceagent.entity.Enums;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CallRecordRepository extends JpaRepository<CallRecord, Long> {
    Optional<CallRecord> findByCallSid(String callSid);
    List<CallRecord> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<CallRecord> findByTenantIdAndStatusInOrderByCreatedAtDesc(Long tenantId, List<Enums.CallStatus> statuses);
    long countByTenantId(Long tenantId);
    long countByTenantIdAndDirection(Long tenantId, Enums.CallDirection direction);
    long countByTenantIdAndStatus(Long tenantId, Enums.CallStatus status);
    long countByTenantIdAndStatusIn(Long tenantId, List<Enums.CallStatus> statuses);
    long countByTenantIdAndBusinessType(Long tenantId, Enums.BusinessType businessType);
    long countByTenantIdAndDirectionAndCreatedAtAfter(Long tenantId, Enums.CallDirection direction, LocalDateTime after);

    @Query("SELECT c FROM CallRecord c WHERE c.tenant.id = :tenantId " +
            "AND (:businessType IS NULL OR c.businessType = :businessType) " +
            "AND (:direction IS NULL OR c.direction = :direction) " +
            "AND (:language IS NULL OR c.language = :language) " +
            "AND (:status IS NULL OR c.status = :status) " +
            "ORDER BY c.createdAt DESC")
    List<CallRecord> filterCalls(@Param("tenantId") Long tenantId,
                                 @Param("businessType") Enums.BusinessType businessType,
                                 @Param("direction") Enums.CallDirection direction,
                                 @Param("language") String language,
                                 @Param("status") Enums.CallStatus status);
}

