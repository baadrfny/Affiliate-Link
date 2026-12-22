package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.CommissionDecisionRequest;
import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.metrics.AffiliateMetrics;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.common.BadRequestException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
@Service
public class CommissionService {

    private static final String DECISION_VALIDATE = "VALIDER";
    private static final String DECISION_REFUSE = "REFUSER";

    private final CommissionRepository commissionRepository;
    private final BudgetService budgetService;
    private final OfferApi offerApi;
    private final ProfileApi profileApi;

    private final AffiliateMetrics affiliateMetrics;

    private static final Logger log = LoggerFactory.getLogger(CommissionService.class);

    public CommissionService(
            CommissionRepository commissionRepository,
            BudgetService budgetService,
            OfferApi offerApi,
            ProfileApi profileApi,
            AffiliateMetrics affiliateMetrics
    ) {
        this.commissionRepository = commissionRepository;
        this.budgetService = budgetService;
        this.offerApi = offerApi;
        this.profileApi = profileApi;
        this.affiliateMetrics = affiliateMetrics;
    }

    @Transactional
    @PreAuthorize("hasRole('ADVERTISER')")
    public CommissionResponse decide(Long commissionId, CommissionDecisionRequest request) {
        if (request == null || request.decision() == null || request.decision().isBlank()) {
            throw new BadRequestException("Decision is required");
        }

        Long advertiserId = currentAdvertiserId();

        //lock if someone try two times in sm tm (take only one)
        Commission commission = commissionRepository.findByIdForUpdate(commissionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commission not found with id: " + commissionId
                ));

        CampaignInfo campaign = offerApi.getCampaign(commission.getCampaignId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found with id: " + commission.getCampaignId()
                ));
        //check campaign is it of the same advr id
        if (!advertiserId.equals(campaign.advertiserId())) {
            throw new AccessDeniedException("You are not the advertiser of this campaign");
        }

        switch (request.decision()) {
            case DECISION_VALIDATE -> commission.validate();

            case DECISION_REFUSE -> {
                commission.refuse(request.reason());
                //take back the budget when he refuse
                budgetService.release(commission.getCampaignId(), commission.getAmount());
            }

            default -> throw new BadRequestException("Decision must be VALIDER or REFUSER");
        }

        commissionRepository.save(commission);

        affiliateMetrics.recordCommissionDecision(request.decision());
        //reason why ? none
        String reason = DECISION_REFUSE.equals(request.decision()) ? request.reason() : "NONE";
        log.info("event=COMMISSION_DECISION commissionId={} campaignId={} decision={} reason={}",
                commission.getId(),
                commission.getCampaignId(),
                request.decision(),
                reason);
        return CommissionResponse.from(commission);
    }

    private Long currentAdvertiserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authenticated advertiser required");
        }

        return profileApi.findAdvertiserIdByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException(
                        "Authenticated advertiser not found"
                ));
    }
}
