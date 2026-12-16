package com.affiliateLink.offer.repository;

import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.enumeration.CampaignStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface CampaignRepository extends JpaRepository<Campaign, Long> {

    List<Campaign> findByStatus(CampaignStatus status);

    List<Campaign> findByOfferIdAndStatus(Long offerId, CampaignStatus status);

    @Query("select c from Campaign c join fetch c.offer o "
            + "where o.advertiserId = :advertiserId and c.status = :status")
    List<Campaign> findByAdvertiserIdAndStatus(@Param("advertiserId") Long advertiserId,
                                               @Param("status") CampaignStatus status);

    /**
     * Reserves the total budget for affiliates only if it was not reserved yet.
     * The "reserved_budget = 0" condition keeps this safe when several
     * publishers join the same campaign concurrently.
     */
    @Modifying
    @Query("update Campaign c set c.reservedBudget = :totalBudget "
            + "where c.id = :campaignId and c.reservedBudget = 0")
    int initializeReservedBudget(@Param("campaignId") Long campaignId,
                                 @Param("totalBudget") BigDecimal totalBudget);

    @Query(value = "select c from Campaign c join fetch c.offer o where o.advertiserId = :advertiserId",
            countQuery = "select count(c) from Campaign c join c.offer o where o.advertiserId = :advertiserId")
    Page<Campaign> findPageByAdvertiserId(@Param("advertiserId") Long advertiserId, Pageable pageable);
}