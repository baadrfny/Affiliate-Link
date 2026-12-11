package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class ClickTrackingService {

    private static final Logger log = LoggerFactory.getLogger(ClickTrackingService.class);

    private static final int BILLABLE_WINDOW_MINUTES = 10;
    private static final String ACTIVE = "ACTIVE";

    private final AffiliateLinkRepository affiliateLinkRepository;
    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final IpHashService ipHashService;
    private final OfferApi offerApi;

    public ClickTrackingService(AffiliateLinkRepository affiliateLinkRepository,
                                ParticipationRepository participationRepository,
                                ClickRepository clickRepository,
                                IpHashService ipHashService,
                                OfferApi offerApi) {
        this.affiliateLinkRepository = affiliateLinkRepository;
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.ipHashService = ipHashService;
        this.offerApi = offerApi;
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
        LocalDateTime since = LocalDateTime.now().minusMinutes(BILLABLE_WINDOW_MINUTES);

        boolean billable = clickRepository
                .findFirstByAffiliateLinkIdAndIpHashAndBillableTrueAndClickedAtAfterOrderByClickedAtDesc(
                        link.getId(), ipHash, since)
                .isEmpty();

        Click click = new Click(link.getId(), ipHash, billable);
        clickRepository.save(click);

        log.debug("Tracked click {} for link {} (billable={})",
                click.getId(), link.getId(), billable);

        return new ClickResult(click.getId(), campaign.landingUrl());
    }

    public record ClickResult(UUID clickId, String destinationUrl) {
    }
}
