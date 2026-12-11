package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Click;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

public interface ClickRepository extends JpaRepository<Click, UUID> {

    Optional<Click> findFirstByAffiliateLinkIdAndIpHashAndBillableTrueAndClickedAtAfterOrderByClickedAtDesc(
            Long affiliateLinkId,
            String ipHash,
            LocalDateTime since
    );
}