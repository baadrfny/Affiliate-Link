package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Commission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface CommissionRepository
        extends JpaRepository<Commission, Long> {

    Optional<Commission> findByConversionId(Long conversionId);

    Optional<Commission> findByClickId(UUID clickId);


    //lock until insert first then unlock for second
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Commission c WHERE c.id = :id")
    Optional<Commission> findByIdForUpdate(@Param("id") Long id);
}