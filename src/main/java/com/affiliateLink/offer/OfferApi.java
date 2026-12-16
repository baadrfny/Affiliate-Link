package com.affiliateLink.offer;

import java.math.BigDecimal;
import java.util.Optional;

public interface OfferApi {

    Optional<CampaignInfo> getCampaign(Long campaignId);

    void initializeAffiliateBudget(Long campaignId, BigDecimal totalBudget);
}