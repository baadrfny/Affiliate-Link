package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.config.AffiliateProperties;
import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class ClickTrackingService {

    private static final Logger log = LoggerFactory.getLogger(ClickTrackingService.class);

    private static final String ACTIVE = "ACTIVE";
    private static final String CPC = "CPC";

    private final AffiliateLinkRepository affiliateLinkRepository;
    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final IpHashService ipHashService;
    private final OfferApi offerApi;
    private final CommissionRepository commissionRepository;
    private final BudgetService budgetService;
    private final AffiliateProperties affiliateProperties;
    private final AffiliateMetrics affiliateMetrics;

    public ClickTrackingService(AffiliateLinkRepository affiliateLinkRepository,
                                ParticipationRepository participationRepository,
                                ClickRepository clickRepository,
                                IpHashService ipHashService,
                                OfferApi offerApi,
                                CommissionRepository commissionRepository,
                                BudgetService budgetService,
                                AffiliateProperties affiliateProperties,
                                AffiliateMetrics affiliateMetrics) {

        this.affiliateLinkRepository = affiliateLinkRepository;
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.ipHashService = ipHashService;
        this.offerApi = offerApi;
        this.commissionRepository = commissionRepository;
        this.budgetService = budgetService;
        this.affiliateProperties = affiliateProperties;
        this.affiliateMetrics = affiliateMetrics;
    }

    @Transactional
    public ClickResult trackClick(String trackingCode, String ipAddress) {


        AffiliateLink link = affiliateLinkRepository.findByTrackingCode(trackingCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Affiliate link not found for tracking code: " + trackingCode));

        if (!link.isActive()) {
            throw new ResourceNotFoundException(
                    "Affiliate link is inactive for tracking code: " + trackingCode);
        }

        Participation participation = participationRepository.findById(link.getParticipationId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Participation not found for tracking code: " + trackingCode));

        if (!ACTIVE.equals(participation.getStatus())) {
            throw new ResourceNotFoundException(
                    "Participation is not active for tracking code: " + trackingCode);
        }

        CampaignInfo campaign = offerApi.getCampaign(participation.getCampaignId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found for tracking code: " + trackingCode));

        if (!ACTIVE.equals(campaign.status())) {
            throw new ResourceNotFoundException(
                    "Campaign is not active for tracking code: " + trackingCode);
        }

        String ipHash = ipHashService.hash(ipAddress);
        LocalDateTime since = LocalDateTime.now()
                .minusSeconds(affiliateProperties.click().minimumDelaySeconds());

        boolean billable = clickRepository
                .findFirstByAffiliateLinkIdAndIpHashAndBillableTrueAndClickedAtAfterOrderByClickedAtDesc(
                        link.getId(), ipHash, since)
                .isEmpty();

        Click click = new Click(link.getId(), ipHash, billable);
        clickRepository.saveAndFlush(click);   // flushed: the CPC commission references this click

        affiliateMetrics.recordClick(billable);

        log.info("event=CLICK_TRACKED clickId={} campaignId={} billable={}" , click.getId(), campaign.id(), billable);

        // US4-4: in CPC every billable click earns a commission (no advertiser postback needed).
        if (billable && CPC.equals(campaign.payoutModel())) {
            createCpcCommission(campaign, participation, click);
        }

        log.debug("Tracked click {} for link {} (billable={})",
                click.getId(), link.getId(), billable);

        return new ClickResult(click.getId(), campaign.landingUrl());
    }




    private void createCpcCommission(CampaignInfo campaign, Participation participation, Click click) {
        BigDecimal amount = campaign.payoutValue().setScale(2, RoundingMode.HALF_UP);

        if (!budgetService.tryReserve(campaign.id(), amount)) {
            log.info("event=COMMISSION_SKIPPED_BUDGET clickId={} campaignId={}",
                    click.getId(), campaign.id());
            return;
        }

        commissionRepository.save(new Commission(
                click.getId(), campaign.id(), participation.getPublisherId(), amount));
    }

    public record ClickResult(UUID clickId, String destinationUrl) {
    }
}
