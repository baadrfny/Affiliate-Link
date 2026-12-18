
package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.config.AffiliateProperties;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.dto.PostbackResponse;
import com.affiliateLink.affiliate.dto.PostbackResult;
import com.affiliateLink.affiliate.entity.AffiliateLink;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.Conversion;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.AffiliateLinkRepository;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.CommissionRepository;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class ConversionService {

    private static final Logger log =
            LoggerFactory.getLogger(ConversionService.class);

    private static final long ATTRIBUTION_WINDOW_DAYS = 30;

    private final ConversionRepository conversionRepository;
    private final ClickRepository clickRepository;
    private final AffiliateLinkRepository affiliateLinkRepository;
    private final ParticipationRepository participationRepository;
    private final CommissionRepository commissionRepository;

    private final ProfileApi profileApi;
    private final OfferApi offerApi;
    private final BudgetService budgetService;

    private final TransactionTemplate transactionTemplate;

    private final AffiliateProperties affiliateProperties;

    public ConversionService(
            ConversionRepository conversionRepository,
            ClickRepository clickRepository,
            AffiliateLinkRepository affiliateLinkRepository,
            ParticipationRepository participationRepository,
            CommissionRepository commissionRepository,
            ProfileApi profileApi,
            OfferApi offerApi,
            BudgetService budgetService,
            AffiliateProperties affiliateProperties,
            PlatformTransactionManager transactionManager
    ) {
        this.conversionRepository = conversionRepository;
        this.clickRepository = clickRepository;
        this.affiliateLinkRepository = affiliateLinkRepository;
        this.participationRepository = participationRepository;
        this.commissionRepository = commissionRepository;
        this.profileApi = profileApi;
        this.offerApi = offerApi;
        this.budgetService = budgetService;
        this.affiliateProperties = affiliateProperties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @PreAuthorize("hasRole('ADVERTISER')")
    public PostbackResult declare(PostbackRequest request) {

        Long advertiserId = currentAdvertiserId();

        try {
            return transactionTemplate.execute(
                    status -> process(advertiserId, request)
            );
        } catch (DataIntegrityViolationException race) {

            // A concurrent duplicate may have been inserted by another request.
            return findExisting(advertiserId, request)
                    .orElseThrow(() -> race);
        }
    }

    private PostbackResult process(
            Long advertiserId,
            PostbackRequest request
    ) {

        // 1. Idempotency check.
        Optional<PostbackResult> existing =
                findExisting(advertiserId, request);

        if (existing.isPresent()) {
            log.debug(
                    "Postback replay for advertiser {} order {}",
                    advertiserId,
                    request.orderId()
            );

            return existing.get();
        }

        // 2. Find click.
        Click click = clickRepository.findById(request.clickId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Click not found: " + request.clickId()
                        )
                );

        // 3. Find campaign and publisher.
        CampaignContext context = campaignOf(click);
        CampaignInfo campaign = context.campaign();

        // 4. Verify campaign ownership.
        if (!advertiserId.equals(campaign.advertiserId())) {
            throw new AccessDeniedException(
                    "Click does not belong to one of your campaigns"
            );
        }

        // 5. Verify attribution window.
        long windowDays = affiliateProperties.attribution().windowDays();
        LocalDateTime attributionLimit = LocalDateTime.now().minusDays(windowDays);

        if (click.getClickedAt().isBefore(attributionLimit)) {
            throw new ConflictException(
                    "Attribution window of "
                            + windowDays
                            + " days exceeded"
            );
        }



        // 6. Only billable clicks can generate conversions.
        if (!click.isBillable()) {
            throw new ConflictException(
                    "Only a billable click can be declared"
            );
        }

        // 7. Validate conversion type.
        if (!isTypeAllowed(campaign.payoutModel(), request.type())) {
            throw new ConflictException(
                    "Conversion type " + request.type()
                            + " is not accepted by "
                            + campaign.payoutModel()
                            + " campaign"
            );
        }

        // 8. Calculate commission amount.
        BigDecimal amount = campaign.payoutValue()
                .setScale(2, RoundingMode.HALF_UP);

        // 9. Reserve budget for CPA/CPL commissions.
        // CPC commissions are handled by the billable-click flow.
        if (!"CPC".equals(campaign.payoutModel())) {
            budgetService.reserve(campaign.id(), amount);
        }

        // 10. Save conversion.
        Conversion conversion = conversionRepository.saveAndFlush(
                new Conversion(
                        click.getId(),
                        advertiserId,
                        request.orderId(),
                        request.type()
                )
        );

        // 11. Create commission for CPA/CPL.
        if (!"CPC".equals(campaign.payoutModel())) {

            Commission commission = new Commission(
                    conversion.getId(),
                    campaign.id(),
                    context.publisherId(),
                    amount
            );

            commissionRepository.saveAndFlush(commission);
        }

        log.info(
                "Conversion {} created: click={}, advertiser={}, order={}, type={}",
                conversion.getId(),
                click.getId(),
                advertiserId,
                request.orderId(),
                request.type()
        );

        return new PostbackResult(
                PostbackResponse.from(conversion),
                true
        );
    }

    private Optional<PostbackResult> findExisting(
            Long advertiserId,
            PostbackRequest request
    ) {
        return conversionRepository
                .findByAdvertiserIdAndExternalConversionId(
                        advertiserId,
                        request.orderId()
                )
                .map(conversion ->
                        new PostbackResult(
                                PostbackResponse.from(conversion),
                                false
                        )
                );
    }

    /**
     * Click -> AffiliateLink -> Participation -> Campaign.
     */
    private CampaignContext campaignOf(Click click) {

        AffiliateLink link =
                affiliateLinkRepository.findById(
                        click.getAffiliateLinkId()
                ).orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Affiliate link not found for click: "
                                        + click.getId()
                        )
                );

        Participation participation =
                participationRepository.findById(
                        link.getParticipationId()
                ).orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Participation not found for click: "
                                        + click.getId()
                        )
                );

        CampaignInfo campaign =
                offerApi.getCampaign(participation.getCampaignId())
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Campaign not found for click: "
                                                + click.getId()
                                )
                        );

        return new CampaignContext(
                campaign,
                participation.getPublisherId()
        );
    }

    /**
     * CPC: both types.
     * CPL: SIGNUP only.
     * CPA_FIXED / CPA_PERCENT: SALE only.
     */
    private boolean isTypeAllowed(
            String payoutModel,
            ConversionType type
    ) {
        return switch (payoutModel) {
            case "CPC" -> true;
            case "CPL" -> type == ConversionType.SIGNUP;
            case "CPA_FIXED", "CPA_PERCENT" ->
                    type == ConversionType.SALE;
            default -> false;
        };
    }

    private Long currentAdvertiserId() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw new AccessDeniedException(
                    "Authenticated advertiser required"
            );
        }

        return profileApi.findAdvertiserIdByEmail(
                authentication.getName()
        ).orElseThrow(() ->
                new AccessDeniedException(
                        "Authenticated advertiser not found"
                )
        );
    }

    private record CampaignContext(
            CampaignInfo campaign,
            Long publisherId
    ) {
    }
}
