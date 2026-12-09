package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import com.affiliateLink.profile.api.PublisherInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ParticipationService {

    private static final Logger log = LoggerFactory.getLogger(ParticipationService.class);

    private static final String ACTIVE = "ACTIVE";

    private final ParticipationRepository participationRepository;
    private final AffiliateLinkRepository affiliateLinkRepository;
    private final ProfileApi profileApi;
    private final OfferApi offerApi;

    public ParticipationService(ParticipationRepository participationRepository,
                                AffiliateLinkRepository affiliateLinkRepository,
                                ProfileApi profileApi,
                                OfferApi offerApi) {
        this.participationRepository = participationRepository;
        this.affiliateLinkRepository = affiliateLinkRepository;
        this.profileApi = profileApi;
        this.offerApi = offerApi;
    }

    @Transactional
    @PreAuthorize("hasRole('PUBLISHER')")
    public ParticipationResponse joinCampaign(Long campaignId) {
        PublisherInfo publisher = currentPublisher();

        if (!ACTIVE.equals(publisher.status())) {
            throw new ConflictException("Publisher account is not active");
        }

        // Read campaign status and total budget in a single public API call.
        CampaignInfo campaign = offerApi.getCampaign(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found with id: " + campaignId));

        if (!ACTIVE.equals(campaign.status())) {
            throw new ConflictException("Campaign is not active");
        }

        if (participationRepository.existsByCampaignIdAndPublisherId(campaignId, publisher.id())) {
            throw new ConflictException("Publisher already participates in this campaign");
        }

        // First publisher in this campaign reserves the campaign budget for affiliates.
        if (!participationRepository.existsByCampaignId(campaignId)) {
            offerApi.initializeAffiliateBudget(campaignId, campaign.budget());
        }

        Participation participation = new Participation(campaignId, publisher.id());
        try {
            participationRepository.saveAndFlush(participation);
        } catch (DataIntegrityViolationException exception) {
            // A concurrent request created the same participation first.
            throw new ConflictException("Publisher already participates in this campaign");
        }

        String trackingCode = generateTrackingCode();
        AffiliateLink link = new AffiliateLink(participation.getId(), trackingCode);
        affiliateLinkRepository.save(link);

        log.info("Publisher {} joined campaign {}: participation={}, trackingCode={}",
                publisher.id(), campaignId, participation.getId(), trackingCode);

        return new ParticipationResponse(participation.getId(), campaignId, trackingCode);
    }

    /**
     * Resolves the publisher from the authenticated account (JWT email).
     * The publisher id is never read from the request body.
     */
    private PublisherInfo currentPublisher() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authenticated publisher required");
        }

        return profileApi.getPublisherByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated publisher not found"));
    }

    private String generateTrackingCode() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
