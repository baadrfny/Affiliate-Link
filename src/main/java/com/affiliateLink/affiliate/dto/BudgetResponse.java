package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;

public record BudgetResponse(
        Long campaignId,
        BigDecimal totalBudget,
        BigDecimal remainingBudget,
        BigDecimal totalCommissions   // PENDING + VALIDATED, i.e. total - remaining
) {
}
