package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;
import java.util.List;

/** One line of the advertiser dashboard = one campaign of the advertiser. */
public record AdvertiserDashboardItem(
        Long campaignId,
        String campaignName,
        String campaignStatus,
        String payoutModel,
        long billableClicks,
        long nonBillableClicks,
        long conversions,
        BigDecimal pendingEarnings,      // EN_ATTENTE
        BigDecimal validatedEarnings,    // VALIDEE
        BigDecimal totalEarnings,        // EN_ATTENTE + VALIDEE (REFUSEE excluded)
        BigDecimal totalBudget,          // e.g. 1000.00
        BigDecimal committedBudget,      // EN_ATTENTE + VALIDEE, e.g. 50.00
        BigDecimal remainingBudget,      // total - committed, e.g. 950.00
        List<RefusedCommissionItem> refusedCommissions
) {
}