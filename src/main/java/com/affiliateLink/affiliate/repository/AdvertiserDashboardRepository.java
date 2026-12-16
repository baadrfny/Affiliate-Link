package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * Read-only aggregation queries for the advertiser dashboard (US6-2).
 * Everything is computed in the database (GROUP BY). Entities are linked by id
 * (theta joins): no association between entities.
 */
public interface AdvertiserDashboardRepository extends Repository<Commission, Long> {

    /** [campaignId, billable, count] */
    @Query("""
            select p.campaignId, c.billable, count(c)
            from Click c, AffiliateLink l, Participation p
            where c.affiliateLinkId = l.id
              and l.participationId = p.id
              and p.campaignId in :campaignIds
            group by p.campaignId, c.billable
            """)
    List<Object[]> countClicks(@Param("campaignIds") Collection<Long> campaignIds);

    /** [campaignId, count] */
    @Query("""
            select p.campaignId, count(cv)
            from Conversion cv, Click c, AffiliateLink l, Participation p
            where cv.clickId = c.id
              and c.affiliateLinkId = l.id
              and l.participationId = p.id
              and p.campaignId in :campaignIds
            group by p.campaignId
            """)
    List<Object[]> countConversions(@Param("campaignIds") Collection<Long> campaignIds);

    /** [campaignId, status, sumAmount] */
    @Query("""
            select cm.campaignId, cm.status, sum(cm.amount)
            from Commission cm
            where cm.campaignId in :campaignIds
            group by cm.campaignId, cm.status
            """)
    List<Object[]> sumCommissionsByStatus(@Param("campaignIds") Collection<Long> campaignIds);

    /** Commissions of these campaigns having this status (used for the refused ones, with reason). */
    @Query("""
            select cm
            from Commission cm
            where cm.campaignId in :campaignIds
              and cm.status = :status
            order by cm.createdAt desc
            """)
    List<Commission> findByStatus(@Param("campaignIds") Collection<Long> campaignIds,
                                  @Param("status") CommissionStatus status);
}