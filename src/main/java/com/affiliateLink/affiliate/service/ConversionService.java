package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.dto.PostbackResponse;
import com.affiliateLink.affiliate.dto.PostbackResult;
import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Conversion;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.common.ConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class ConversionService {

    private static final Logger log = LoggerFactory.getLogger(ConversionService.class);

    private static final long ATTRIBUTION_WINDOW_DAYS = 30;

    private final ConversionRepository conversionRepository;
    private final ClickRepository clickRepository;
    private final AffiliateLinkRepository affiliateLinkRepository;
    private final ParticipationRepository participationRepository;
    private final ProfileApi profileApi;
    private final OfferApi offerApi;
    private final TransactionTemplate transactionTemplate;

    public ConversionService(ConversionRepository conversionRepository,
                             ClickRepository clickRepository,
                             AffiliateLinkRepository affiliateLinkRepository,
                             ParticipationRepository participationRepository,
                             ProfileApi profileApi,
                             OfferApi offerApi,
                             PlatformTransactionManager transactionManager) {
        this.conversionRepository = conversionRepository;
        this.clickRepository = clickRepository;
        this.affiliateLinkRepository = affiliateLinkRepository;
        this.participationRepository = participationRepository;
        this.profileApi = profileApi;
        this.offerApi = offerApi;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * US3 postback. Not @Transactional itself: the write runs in a TransactionTemplate so a
     * concurrent duplicate (unique constraint hit) can be answered with 200 after rollback.
     */
    @PreAuthorize("hasRole('ADVERTISER')")
    public PostbackResult declare(PostbackRequest request) {
        Long advertiserId = currentAdvertiserId();

        try {
            return transactionTemplate.execute(status -> process(advertiserId, request));
        } catch (DataIntegrityViolationException race) {
            // Two identical postbacks at the same time: the DB unique key kept only one.
            return findExisting(advertiserId, request)
                    .orElseThrow(() -> race);
        }
    }

    private PostbackResult process(Long advertiserId, PostbackRequest request) {

        // 1. Idempotency first: same advertiser + same order number -> 200, nothing created.
        Optional<PostbackResult> existing = findExisting(advertiserId, request);
        if (existing.isPresent()) {
            log.debug("Postback replay for advertiser {} order {}", advertiserId, request.orderId());
            return existing.get();
        }

        // 2. Unknown click -> 404.
        Click click = clickRepository.findById(request.clickId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Click not found with id: " + request.clickId()));

        CampaignInfo campaign = campaignOf(click);

        // 3. Campaign belongs to another advertiser -> 403.
        if (!advertiserId.equals(campaign.advertiserId())) {
            throw new AccessDeniedException("Click does not belong to one of your campaigns");
        }

        // 4. Attribution window (30 days) -> 409.
        if (click.getClickedAt().isBefore(LocalDateTime.now().minusDays(ATTRIBUTION_WINDOW_DAYS))) {
            throw new ConflictException("Attribution window of "
                    + ATTRIBUTION_WINDOW_DAYS + " days exceeded");
        }

        // 5. Only a billable click can be declared -> 409.
        if (!click.isBillable()) {
            throw new ConflictException("Only a billable click can be declared");
        }

        // 6. Type must match the campaign payout model -> 409.
        if (!isTypeAllowed(campaign.payoutModel(), request.type())) {
            throw new ConflictException("Conversion type " + request.type()
                    + " is not accepted by a " + campaign.payoutModel() + " campaign");
        }

        // 7. Create the conversion (single transaction, 201).
        Conversion conversion = conversionRepository.saveAndFlush(
                new Conversion(click.getId(), advertiserId, request.orderId(), request.type()));

        log.info("Conversion {} created: click={}, advertiser={}, order={}, type={}",
                conversion.getId(), click.getId(), advertiserId,
                request.orderId(), request.type());

        return new PostbackResult(PostbackResponse.from(conversion), true);
    }

    private Optional<PostbackResult> findExisting(Long advertiserId, PostbackRequest request) {
        return conversionRepository
                .findByAdvertiserIdAndExternalConversionId(advertiserId, request.orderId())
                .map(c -> new PostbackResult(PostbackResponse.from(c), false));
    }

    /** click -> affiliate link -> participation -> campaign (via OfferApi only). */
    private CampaignInfo campaignOf(Click click) {
        AffiliateLink link = affiliateLinkRepository.findById(click.getAffiliateLinkId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Affiliate link not found for click: " + click.getId()));

        Participation participation = participationRepository.findById(link.getParticipationId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Participation not found for click: " + click.getId()));

        return offerApi.getCampaign(participation.getCampaignId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found for click: " + click.getId()));
    }

    /** CPC: both types. CPL: signup only. CPA (fixed/percent): sale only. */
    private boolean isTypeAllowed(String payoutModel, ConversionType type) {
        return switch (payoutModel) {
            case "CPC" -> true;
            case "CPL" -> type == ConversionType.SIGNUP;
            case "CPA_FIXED", "CPA_PERCENT" -> type == ConversionType.SALE;
            default -> false;
        };
    }

    private Long currentAdvertiserId() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authenticated advertiser required");
        }

        return profileApi.findAdvertiserIdByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated advertiser not found"));
    }
}