package com.affiliateLink.offer.service;

import com.affiliateLink.offer.BudgetUpdated;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
class BudgetUpdatedListener {

    private static final Logger log = LoggerFactory.getLogger(BudgetUpdatedListener.class);

    private final CampaignService campaignService;

    BudgetUpdatedListener(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @ApplicationModuleListener
    void onBudgetUpdated(BudgetUpdated event) {
        log.debug("Received BudgetUpdated for campaign {}: remaining={}",
                event.campaignId(), event.remainingBudget());

        //stop the campaign if budget < 0
        if (event.remainingBudget() != null
                && event.remainingBudget().compareTo(BigDecimal.ZERO) <= 0) {
            campaignService.pauseCampaignIfBudgetDepleted(event.campaignId());
        }
    }
}