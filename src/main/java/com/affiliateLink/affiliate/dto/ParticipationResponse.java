package com.affiliateLink.affiliate.dto;

public record ParticipationResponse(
        Long participationId,
        Long campaignId,
        String trackingCode
) {
}
