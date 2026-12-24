package com.affiliateLink.affiliate.dto;

import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record CommissionResponse(
        Long id,
        Long conversionId,
        UUID clickId,
        Long campaignId,
        Long publisherId,
        BigDecimal amount,
        CommissionStatus status,
        String reason,
        LocalDateTime createdAt
) {
    public static CommissionResponse from(Commission commission) {
        return new CommissionResponse(
                commission.getId(),
                commission.getConversionId(),
                commission.getClickId(),
                commission.getCampaignId(),
                commission.getPublisherId(),
                commission.getAmount(),
                commission.getStatus(),
                commission.getReason(),
                commission.getCreatedAt()
        );
    }
}