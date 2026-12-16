package com.affiliateLink.affiliate.ratelimit;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Binds app.postback.rate-limit.* from application.yml.
 */
@Validated
@ConfigurationProperties(prefix = "app.postback.rate-limit")
public record PostbackRateLimitProperties(
        @DefaultValue("60") @Min(1) int requestsPerMinute
) {
}
