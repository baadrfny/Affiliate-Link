package com.affiliateLink.offer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Optional;

public interface OfferApi {

    Optional<CampaignInfo> getCampaign(Long campaignId);

    void initializeAffiliateBudget(Long campaignId, BigDecimal totalBudget);

    /** Campaigns owned by an advertiser, one page at a time (used by the advertiser dashboard). */
    Page<CampaignInfo> findCampaignsByAdvertiser(Long advertiserId, Pageable pageable);
}