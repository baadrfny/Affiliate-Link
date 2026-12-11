package com.affiliateLink.affiliate.dto;

import com.affiliateLink.affiliate.entity.Conversion;
import com.affiliateLink.affiliate.entity.ConversionType;
import java.util.UUID;

public record PostbackResponse(
        Long conversionId,
        UUID clickId,
        String orderId,
        ConversionType type
) {
    public static PostbackResponse from(Conversion c) {
        return new PostbackResponse(c.getId(), c.getClickId(),
                c.getExternalConversionId(), c.getType());
    }
}