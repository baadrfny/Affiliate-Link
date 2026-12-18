package com.affiliateLink.affiliate.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "affiliate")
public record AffiliateProperties(
        Attribution attribution,
        Click click,
        Postback postback
) {
    public record Attribution(@Min(1) long windowDays) {
    }

    public record Click(@Min(1) long minimumDelaySeconds) {
    }

    public record Postback(@Min(1) int maxPerMinute) {
    }
}