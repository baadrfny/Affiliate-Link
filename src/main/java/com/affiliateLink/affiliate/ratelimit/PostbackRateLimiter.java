package com.affiliateLink.affiliate.ratelimit;

import com.affiliateLink.affiliate.config.AffiliateProperties;
import com.affiliateLink.affiliate.metrics.AffiliateMetrics;
import com.affiliateLink.common.RateLimitExceededException;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class PostbackRateLimiter {

    private final AffiliateProperties affiliateProperties;
    private final AffiliateMetrics affiliateMetrics;
    private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public void check(String advertiserKey) {
        Bucket bucket = buckets.computeIfAbsent(advertiserKey, key -> newBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (!probe.isConsumed()) {
            affiliateMetrics.recordPostbackRateLimited();
            long seconds = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1);
            throw new RateLimitExceededException(seconds);
        }
    }

    private Bucket newBucket() {
        int limit = affiliateProperties.postback().maxPerMinute();
        return Bucket.builder()
                .addLimit(l -> l.capacity(limit).refillGreedy(limit, Duration.ofMinutes(1)))
                .build();
    }
}