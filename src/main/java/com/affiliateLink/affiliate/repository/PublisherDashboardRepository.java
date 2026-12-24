package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import com.affiliateLink.affiliate.entity.Participation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * Read-only aggregation queries for the publisher dashboard (US6-1).
 * Everything is computed in the database (GROUP BY), nothing is counted in Java.
 * Entities are linked by id (theta joins): no association between entities.
 */
public interface PublisherDashboardRepository extends Repository<Participation, Long> {

    /** One page of the participations of a publisher (disabled ones included). */
    Page<Participation> findByPublisherId(Long publisherId, Pageable pageable);

    /** [participationId, trackingCode] */
    @Query("""
            select l.participationId, l.trackingCode
            from AffiliateLink l
            where l.participationId in :participationIds
            """)
    List<Object[]> findLinks(@Param("participationIds") Collection<Long> participationIds);

    /** [participationId, billable, count] */
    @Query("""
            select l.participationId, c.billable, count(c)
            from Click c, AffiliateLink l
            where c.affiliateLinkId = l.id
              and l.participationId in :participationIds
            group by l.participationId, c.billable
            """)
    List<Object[]> countClicks(@Param("participationIds") Collection<Long> participationIds);

    /** [participationId, count] */
    @Query("""
            select l.participationId, count(cv)
            from Conversion cv, Click c, AffiliateLink l
            where cv.clickId = c.id
              and c.affiliateLinkId = l.id
              and l.participationId in :participationIds
            group by l.participationId
            """)
    List<Object[]> countConversions(@Param("participationIds") Collection<Long> participationIds);

    /** [campaignId, status, count, sumAmount] for the commissions of this publisher */
    @Query("""
            select cm.campaignId, cm.status, count(cm), sum(cm.amount)
            from Commission cm
            where cm.publisherId = :publisherId
              and cm.campaignId in :campaignIds
            group by cm.campaignId, cm.status
            """)
    List<Object[]> sumCommissionsByStatus(@Param("publisherId") Long publisherId,
                                          @Param("campaignIds") Collection<Long> campaignIds);

    /** Refused commissions (with their reason) of this publisher on these campaigns. */
    @Query("""
            select cm
            from Commission cm
            where cm.publisherId = :publisherId
              and cm.campaignId in :campaignIds
              and cm.status = :status
            order by cm.createdAt desc
            """)
    List<Commission> findByStatus(@Param("publisherId") Long publisherId,
                                  @Param("campaignIds") Collection<Long> campaignIds,
                                  @Param("status") CommissionStatus status);
}