package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A refused commission shown with its reason. It is never counted in the earnings. */
public record RefusedCommissionItem(
        Long commissionId,
        BigDecimal amount,
        String reason,
        LocalDateTime createdAt
) {
}