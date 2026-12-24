package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.AffiliateLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AffiliateLinkRepository extends JpaRepository<AffiliateLink, Long> {
    Optional<AffiliateLink> findByTrackingCode(String trackingCode);
    Optional<AffiliateLink> findByParticipationId(Long participationId);
}
