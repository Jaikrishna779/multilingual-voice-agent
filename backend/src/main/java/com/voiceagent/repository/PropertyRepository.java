package com.voiceagent.repository;

import com.voiceagent.entity.Property;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PropertyRepository extends JpaRepository<Property, Long> {
    List<Property> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<Property> findByPropertyCode(String propertyCode);

    @Query("SELECT p FROM Property p WHERE p.tenant.id = :tenantId " +
            "AND (:location IS NULL OR LOWER(p.location) LIKE LOWER(CONCAT('%', :location, '%'))) " +
            "AND (:propertyType IS NULL OR UPPER(p.propertyType) = UPPER(:propertyType)) " +
            "AND (:bedrooms IS NULL OR p.bedrooms = :bedrooms) " +
            "AND (:maxPrice IS NULL OR p.priceInr <= :maxPrice) " +
            "ORDER BY p.priceInr ASC")
    List<Property> searchProperties(@Param("tenantId") Long tenantId,
                                    @Param("location") String location,
                                    @Param("propertyType") String propertyType,
                                    @Param("bedrooms") Integer bedrooms,
                                    @Param("maxPrice") BigDecimal maxPrice);
}

