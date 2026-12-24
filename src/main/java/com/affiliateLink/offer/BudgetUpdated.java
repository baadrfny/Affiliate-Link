package com.affiliateLink.offer;

import java.math.BigDecimal;

/**
 * Public event of the offer module, published by affiliate each time the budget of a
 * campaign changes. remainingBudget is an absolute value (not a delta).
 * offer reacts to it in US8 (campaign -> PAUSED when remaining = 0).
 */
public record BudgetUpdated(Long campaignId, BigDecimal remainingBudget) {
}
