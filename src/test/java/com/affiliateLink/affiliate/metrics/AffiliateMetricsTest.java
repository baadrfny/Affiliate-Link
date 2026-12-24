package com.affiliateLink.affiliate.metrics;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AffiliateMetricsTest {

    private SimpleMeterRegistry registry;
    private AffiliateMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new AffiliateMetrics(registry);
    }

    @Test
    void shouldRecordClickBillableFlag() {
        metrics.recordClick(true);

        double count = registry.get("affiliate.clics")
                .tag("billable", "true")
                .counter()
                .count();

        assertThat(count).isEqualTo(1.0);
    }

    @Test
    void shouldRecordPostbackTimerAndRateLimited() {
        Timer.Sample sample = metrics.startPostbackTimer();
        metrics.stopPostbackTimer(sample, PostbackOutcome.ACCEPTED, PostbackRejectReason.NONE);
        metrics.recordPostbackRateLimited();

        Timer timer = registry.get("affiliate.postbacks")
                .tag("outcome", "ACCEPTED")
                .tag("reason", "NONE")
                .timer();

        double limitedCount = registry.get("affiliate.postbacks.limites")
                .counter()
                .count();

        assertThat(timer.count()).isEqualTo(1);
        assertThat(limitedCount).isEqualTo(1.0);
    }

    @Test
    void shouldRecordCommissionDecisionAndCampaignPaused() {
        metrics.recordCommissionDecision("VALIDER");
        metrics.recordCampaignPaused();

        double decisionCount = registry.get("affiliate.commissions.decisions")
                .tag("decision", "VALIDER")
                .counter()
                .count();

        double pausedCount = registry.get("affiliate.campagnes.pauses")
                .counter()
                .count();

        assertThat(decisionCount).isEqualTo(1.0);
        assertThat(pausedCount).isEqualTo(1.0);
    }
}