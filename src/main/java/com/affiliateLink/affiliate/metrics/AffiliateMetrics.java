package com.affiliateLink.affiliate.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class AffiliateMetrics {

    private final MeterRegistry registry;

    public AffiliateMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    // 1. affiliate.clics
    public void recordClick(boolean billable) {
        Counter.builder("affiliate.clics")
                .description("Nombre de clics enregistrés")
                .tag("billable", String.valueOf(billable))
                .register(registry)
                .increment();
    }

    // 2. affiliate.postbacks (Timer)
    public Timer.Sample startPostbackTimer() {
        return Timer.start(registry);
    }

    public void stopPostbackTimer(
            Timer.Sample sample,
            PostbackOutcome outcome,
            PostbackRejectReason reason
    ) {
        sample.stop(
                Timer.builder("affiliate.postbacks")
                        .description("Temps de traitement des postbacks")
                        .tag("outcome", outcome.name())
                        .tag("reason", reason.name())
                        .register(registry)
        );
    }

    // 3. affiliate.postbacks.limites
    public void recordPostbackRateLimited() {
        Counter.builder("affiliate.postbacks.limites")
                .description("Postbacks bloqués par le rate limiting")
                .register(registry)
                .increment();
    }

    // 4. affiliate.commissions
    public void recordCommissionCreated(String payoutModel) {
        Counter.builder("affiliate.commissions")
                .description("Commissions créées")
                .tag("model", payoutModel)
                .register(registry)
                .increment();
    }

    // 5. affiliate.commissions.decisions
    public void recordCommissionDecision(String decision) {
        Counter.builder("affiliate.commissions.decisions")
                .description("Décisions prises sur les commissions")
                .tag("decision", decision)
                .register(registry)
                .increment();
    }

    // 6. affiliate.campagnes.pauses
    public void recordCampaignPaused() {
        Counter.builder("affiliate.campagnes.pauses")
                .description("Campagnes mises en pause")
                .register(registry)
                .increment();
    }
}
