package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Budget;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Budget b where b.campaignId = :campaignId")
    Optional<Budget> findByCampaignIdForUpdate(@Param("campaignId") Long campaignId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "INSERT INTO affiliate_budgets (campaign_id, total_budget, remaining_budget) "
            + "VALUES (:campaignId, :total, :total) ON CONFLICT (campaign_id) DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("campaignId") Long campaignId, @Param("total") BigDecimal total);
}
