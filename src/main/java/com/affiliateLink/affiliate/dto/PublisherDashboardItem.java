package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;
import java.util.List;

/** One line of the publisher dashboard = one participation. */
public record PublisherDashboardItem(
        Long participationId,
        Long campaignId,
        String campaignName,
        String participationStatus,
        String trackingCode,
        long billableClicks,
        long nonBillableClicks,
        long conversions,
        BigDecimal pendingEarnings,      // EN_ATTENTE
        BigDecimal validatedEarnings,    // VALIDEE
        BigDecimal totalEarnings,        // EN_ATTENTE + VALIDEE (REFUSEE excluded)
        List<RefusedCommissionItem> refusedCommissions   // REFUSEE, with reason
) {
}